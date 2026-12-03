#define PLUGIN_ID "location"
#include "abi.h"

static NSDictionary *dispatch(NSString *operation, NSDictionary *payload) {
    if ([operation isEqualToString:@"current"])
        return failure(@"Location requires asynchronous host integration on macOS.");
    return failure(@"Unknown location operation.");
}
