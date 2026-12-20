#import <CoreLocation/CoreLocation.h>
#define PLUGIN_ID "location"
#include "abi.h"
#include "requests.h"

@interface SurfaceFix : NSObject <CLLocationManagerDelegate>
@property(strong) CLLocationManager *manager;
@property(copy) NSString *token;
@property BOOL started;
@end
static SurfaceFix *active;
@implementation SurfaceFix
- (void)finish:(NSDictionary *)result {
    if (active != self) return;
    self.manager.delegate = nil;
    [self.manager stopUpdatingLocation];
    finish_request(self.token, result);
    active = nil;
}
- (void)locationManagerDidChangeAuthorization:(CLLocationManager *)manager {
    if (manager != self.manager || active != self) return;
    switch (manager.authorizationStatus) {
        case kCLAuthorizationStatusNotDetermined: [manager requestWhenInUseAuthorization]; break;
        case kCLAuthorizationStatusAuthorizedAlways:
            if (!self.started) { self.started = YES; [manager requestLocation]; }
            break;
        default: [self finish:failure(@"Location permission denied")];
    }
}
- (void)locationManager:(CLLocationManager *)manager didUpdateLocations:(NSArray<CLLocation *> *)locations {
    CLLocation *fix = locations.lastObject;
    if (!fix || fix.horizontalAccuracy < 0) { [self finish:failure(@"No valid fix")]; return; }
    [self finish:success(@{@"latitude":@(fix.coordinate.latitude), @"longitude":@(fix.coordinate.longitude),
        @"accuracy":@(fix.horizontalAccuracy), @"timestamp":@((long long)(fix.timestamp.timeIntervalSince1970 * 1000))})];
}
- (void)locationManager:(CLLocationManager *)manager didFailWithError:(NSError *)error {
    [self finish:failure(@"Location unavailable")];
}
@end

static NSDictionary *dispatch(NSString *operation, NSDictionary *payload) {
    return submit(operation, payload, ^(NSString *token) {
        if (![operation isEqual:@"current"]) { finish_request(token, failure(@"Unknown location operation.")); return; }
        if (active) { finish_request(token, failure(@"busy")); return; }
        if (![NSBundle.mainBundle objectForInfoDictionaryKey:@"NSLocationUsageDescription"]) { finish_request(token, failure(@"Missing location purpose")); return; }
        SurfaceFix *fix = active = [SurfaceFix new];
        fix.token = token;
        fix.manager = [CLLocationManager new];
        fix.manager.delegate = fix;
        dispatch_after(dispatch_time(DISPATCH_TIME_NOW, 60*NSEC_PER_SEC), dispatch_get_main_queue(), ^{
            [fix finish:failure(@"Location timed out")];
        });
    });
}
