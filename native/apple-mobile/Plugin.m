#import "SurfaceApplePlugin.h"
#import <CoreLocation/CoreLocation.h>

@interface SurfaceLocation : NSObject <CLLocationManagerDelegate>
@property(nonatomic, strong) CLLocationManager *manager;
@property(nonatomic, copy) SurfaceCompletion pending;
@end

@implementation SurfaceLocation
- (void)finish:(id)value error:(NSString *)error {
    if (!self.pending) return;
    self.manager.delegate = nil;
    self.manager = nil;
    SurfaceCompletion callback = self.pending;
    self.pending = nil;
    callback(value, error);
}
- (void)locationManagerDidChangeAuthorization:(CLLocationManager *)manager {
    if (manager != self.manager) return;
    switch (manager.authorizationStatus) {
        case kCLAuthorizationStatusNotDetermined: [manager requestWhenInUseAuthorization]; break;
        case kCLAuthorizationStatusAuthorizedAlways:
        case kCLAuthorizationStatusAuthorizedWhenInUse: [manager requestLocation]; break;
        default: [self finish:@NO error:nil];
    }
}
- (void)locationManager:(CLLocationManager *)manager didUpdateLocations:(NSArray<CLLocation *> *)locations {
    if (manager != self.manager) return;
    CLLocation *fix = locations.lastObject;
    if (!fix || fix.horizontalAccuracy < 0) { [self finish:nil error:@"No location fix"]; return; }
    [self finish:@{@"latitude":@(fix.coordinate.latitude), @"longitude":@(fix.coordinate.longitude),
                   @"accuracy":@(fix.horizontalAccuracy), @"timestamp":@(llround(fix.timestamp.timeIntervalSince1970 * 1000))}
           error:nil];
}
- (void)locationManager:(CLLocationManager *)manager didFailWithError:(NSError *)error {
    if (manager == self.manager) [self finish:nil error:error.localizedDescription];
}
@end

SURFACE_APPLE_PLUGIN(location, ^(NSString *op, NSDictionary *args, SurfaceCompletion done) {
    static SurfaceLocation *service;
    if (![op isEqualToString:@"current"]) { done(nil, @"Unknown location operation"); return; }
    if (service.pending) { done(nil, @"Location request already active"); return; }
    if (![NSBundle.mainBundle objectForInfoDictionaryKey:@"NSLocationWhenInUseUsageDescription"]) {
        done(nil, @"Missing location usage description"); return;
    }
    if (!service) service = [SurfaceLocation new];
    service.pending = done;
    CLLocationManager *manager = [CLLocationManager new];
    service.manager = manager;
    manager.delegate = service;
    dispatch_after(dispatch_time(DISPATCH_TIME_NOW, 60 * NSEC_PER_SEC), dispatch_get_main_queue(), ^{
        if (manager == service.manager) [service finish:nil error:@"Location timed out"];
    });
})
