#import <XCTest/XCTest.h>
#import <react-native-purchasely/Purchasely_Hybrid.h>

@interface HybridHeaderCompatibilityTests : XCTestCase
@end

@implementation HybridHeaderCompatibilityTests

- (void)testPublishedHeadersExposeTheSwiftImplementedSelectors {
    XCTAssertTrue([PLYPlan instancesRespondToSelector:@selector(asDictionary)]);
    XCTAssertTrue([PLYPlan instancesRespondToSelector:NSSelectorFromString(@"isEligibleForIntroductoryOffer:")]);
    XCTAssertTrue([PLYProduct instancesRespondToSelector:@selector(asDictionary)]);
    XCTAssertTrue([PLYSubscription instancesRespondToSelector:@selector(asDictionary)]);
    XCTAssertTrue([PLYOfferSignature instancesRespondToSelector:@selector(asDictionary)]);
    XCTAssertTrue([PLYPresentationPlan instancesRespondToSelector:@selector(asDictionary)]);
    XCTAssertTrue([UIColor respondsToSelector:@selector(ply_fromHex:)]);
    XCTAssertNotNil([UIColor ply_fromHex:@"ff0000"]);
}

- (void)testPublishedPlanMapperSymbolsAreLinked {
    XCTAssertEqualObjects(PLYBillingPlanTypeToRNString(PLYBillingPlanTypeUpFront), @"upFront");
    XCTAssertEqualObjects(PLYBillingPlanTypeToRNString(PLYBillingPlanTypeMonthly), @"monthly");
    XCTAssertEqualObjects(PLYBillingPlanTypeToRNString(PLYBillingPlanTypeUnspecified), @"unspecified");
    XCTAssertEqual(PLYBillingPlanTypeFromRNString(@"upFront"), PLYBillingPlanTypeUpFront);
    XCTAssertEqual(PLYBillingPlanTypeFromRNString(@"monthly"), PLYBillingPlanTypeMonthly);
    XCTAssertEqual(PLYBillingPlanTypeFromRNString(@"not-a-plan"), PLYBillingPlanTypeUnspecified);
    XCTAssertEqual(PLYBillingPlanTypeFromRNString(nil), PLYBillingPlanTypeUnspecified);
}

@end
