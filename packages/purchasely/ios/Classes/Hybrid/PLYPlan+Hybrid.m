#import "PLYPlan+Hybrid.h"

NSString *PLYBillingPlanTypeToRNString(enum PLYBillingPlanType type) {
    switch (type) {
        case PLYBillingPlanTypeUpFront: return @"upFront";
        case PLYBillingPlanTypeMonthly: return @"monthly";
        case PLYBillingPlanTypeUnspecified:
        default: return @"unspecified";
    }
}

enum PLYBillingPlanType PLYBillingPlanTypeFromRNString(NSString * _Nullable value) {
    if ([value isEqualToString:@"upFront"]) return PLYBillingPlanTypeUpFront;
    if ([value isEqualToString:@"monthly"]) return PLYBillingPlanTypeMonthly;
    return PLYBillingPlanTypeUnspecified;
}

@implementation PLYPlan (Hybrid)

- (void)isEligibleForIntroductoryOffer:(void (^)(BOOL))completion {
    [self isUserEligibleForIntroductoryOfferWithCompletion:completion];
}

@end
