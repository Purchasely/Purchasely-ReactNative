#import <XCTest/XCTest.h>
#import <react-native-purchasely/Purchasely_Hybrid.h>

@interface HybridHeaderCompatibilityTests : XCTestCase
@end

@implementation HybridHeaderCompatibilityTests

- (void)testPublishedHeadersExposeTheSwiftImplementedSelectors {
    XCTAssertTrue([PLYPlan instancesRespondToSelector:@selector(asDictionary)]);
    XCTAssertTrue([PLYProduct instancesRespondToSelector:@selector(asDictionary)]);
    XCTAssertTrue([PLYSubscription instancesRespondToSelector:@selector(asDictionary)]);
}

@end
