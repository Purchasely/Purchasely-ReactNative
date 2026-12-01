#import <Foundation/Foundation.h>
#import <Purchasely/Purchasely-Swift.h>

NS_ASSUME_NONNULL_BEGIN

/// Wire value for `PLYBillingPlanType` shared with JS.
FOUNDATION_EXPORT NSString *PLYBillingPlanTypeToRNString(enum PLYBillingPlanType type);
/// Unknown and nil input maps to `PLYBillingPlanTypeUnspecified`.
FOUNDATION_EXPORT enum PLYBillingPlanType PLYBillingPlanTypeFromRNString(NSString * _Nullable value);

@interface PLYPlan (Hybrid)
- (NSDictionary *)asDictionary;
- (void)isEligibleForIntroductoryOffer:(void (^)(BOOL))completion;
@end

NS_ASSUME_NONNULL_END
