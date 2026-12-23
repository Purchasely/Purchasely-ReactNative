import { NativeModules } from 'react-native';
import type { Constants } from './interfaces';

const constants = NativeModules.Purchasely.getConstants() as Constants;

export enum ProductResult {
  PRODUCT_RESULT_CANCELLED = constants.productResultCancelled,
  PRODUCT_RESULT_PURCHASED = constants.productResultPurchased,
  PRODUCT_RESULT_RESTORED = constants.productResultRestored,
}

export enum LogLevels {
  DEBUG = constants.logLevelDebug,
  INFO = constants.logLevelInfo,
  WARNING = constants.logLevelWarn,
  ERROR = constants.logLevelError,
}

export enum SubscriptionSource {
  APPLE_APP_STORE = constants.sourceAppStore,
  GOOGLE_PLAY_STORE = constants.sourcePlayStore,
  HUAWEI_APP_GALLERY = constants.sourceHuaweiAppGallery,
  AMAZON_APPSTORE = constants.sourceAmazonAppstore,
  /**
   * A subscription bought through web checkout. Web2App redemption grants
   * subscriptions from this source, so a redeemed subscription reports it.
   */
  WEB_CHECKOUT_STRIPE = constants.sourceStripe,
  NONE = constants.sourceNone,
}

export enum Attributes {
  FIREBASE_APP_INSTANCE_ID = constants.firebaseAppInstanceId,
  AIRSHIP_CHANNEL_ID = constants.airshipChannelId,
  AIRSHIP_USER_ID = constants.airshipUserId,
  BATCH_INSTALLATION_ID = constants.batchInstallationId,
  ADJUST_ID = constants.adjustId,
  APPSFLYER_ID = constants.appsflyerId,
  // [ENM-04 / REC-11] ONESIGNAL_PLAYER_ID removed — no Android equivalent,
  // and slated for removal from the native iOS SDK too. Replaced by the two
  // OneSignal attributes both natives actually support.
  ONESIGNAL_EXTERNAL_ID = constants.oneSignalExternalId,
  ONESIGNAL_USER_ID = constants.oneSignalUserId,
  MIXPANEL_DISTINCT_ID = constants.mixpanelDistinctId,
  CLEVER_TAP_ID = constants.clevertapId,
  SENDINBLUE_USER_EMAIL = constants.sendinblueUserEmail,
  ITERABLE_USER_ID = constants.iterableUserId,
  ITERABLE_USER_EMAIL = constants.iterableUserEmail,
  /** @deprecated Use {@link Attributes.PIANO_VISITOR_ID}. AT Internet is now Piano Analytics. */
  AT_INTERNET_ID_CLIENT = constants.atInternetIdClient,
  AMPLITUDE_USER_ID = constants.amplitudeUserId,
  AMPLITUDE_DEVICE_ID = constants.amplitudeDeviceId,
  MPARTICLE_USER_ID = constants.mparticleUserId,
  CUSTOMER_IO_USER_ID = constants.customerIoUserId,
  CUSTOMER_IO_USER_EMAIL = constants.customerIoUserEmail,
  BRANCH_DEVELOPER_IDENTITY = constants.branchUserDeveloperIdentity,
  MOENGAGE_UNIQUE_ID = constants.moEngageUniqueId,
  BATCH_CUSTOM_USER_ID = constants.batchCustomUserId,
  /** The Piano Analytics visitor id. New in 6.4.0. */
  PIANO_VISITOR_ID = constants.pianoVisitorId,
}

export enum PlanType {
  PLAN_TYPE_CONSUMABLE = constants.consumable,
  PLAN_TYPE_NON_CONSUMABLE = constants.nonConsumable,
  PLAN_TYPE_AUTO_RENEWING_SUBSCRIPTION = constants.autoRenewingSubscription,
  PLAN_TYPE_NON_RENEWING_SUBSCRIPTION = constants.nonRenewingSubscription,
  PLAN_TYPE_UNKNOWN = constants.unknown,
}

/**
 * SDK running mode. The v6 native SDKs (and the Flutter SDK) expose only two
 * modes; the legacy v5 `TRANSACTION_ONLY` / `PAYWALL_OBSERVER` modes were
 * removed.
 *
 * - `OBSERVER` — the host app owns the purchase flow; Purchasely only observes.
 * - `FULL` — Purchasely owns the purchase flow.
 */
export enum RunningMode {
  OBSERVER = constants.runningModeObserver,
  FULL = constants.runningModeFull,
}

export enum PLYThemeMode {
  LIGHT = constants.themeLight,
  DARK = constants.themeDark,
  SYSTEM = constants.themeSystem,
}

export enum PLYDataProcessingLegalBasis {
  ESSENTIAL = 'ESSENTIAL',
  OPTIONAL = 'OPTIONAL'
}

export enum PLYDataProcessingPurpose {
  ANALYTICS = 'analytics',
  IDENTIFIED_ANALYTICS = 'identified-analytics',
  CAMPAIGNS = 'campaigns',
  PERSONALIZATION = 'personalization',
  THIRD_PARTY_INTEGRATION = 'third-party-integration',
  /**
   * iOS 6.2.0+. The user refuses processing of the consumption data attached
   * to a refund request. Carried as a flag only; not part of ALL_NON_ESSENTIALS.
   * Ignored by the Android bridge.
   */
  REFUND_HANDLING = 'refund-handling',
  /** 6.3.0+. The user refuses processing of data for support investigation. Part of ALL_NON_ESSENTIALS. */
  SUPPORT_INVESTIGATION = 'support-investigation',
  ALL_NON_ESSENTIALS = 'all-non-essentials'
}

export enum PLYPresentationType {
  NORMAL = constants.presentationTypeNormal,
  FALLBACK = constants.presentationTypeFallback,
  DEACTIVATED = constants.presentationTypeDeactivated,
  CLIENT = constants.presentationTypeClient,
}

export enum PLYUserAttributeSource {
  PURCHASELY = constants.userAttributeSourcePurchasely,
  CLIENT = constants.userAttributeSourceClient,
}

export enum PLYUserAttributeType {
  STRING = constants.userAttributeString,
  BOOLEAN = constants.userAttributeBoolean,
  INT = constants.userAttributeInt,
  FLOAT = constants.userAttributeFloat,
  DATE = constants.userAttributeDate,
  STRING_ARRAY = constants.userAttributeStringArray,
  INT_ARRAY = constants.userAttributeIntArray,
  FLOAT_ARRAY = constants.userAttributeFloatArray,
  BOOLEAN_ARRAY = constants.userAttributeBooleanArray,
}

export enum PLYWebCheckoutProvider {
  STRIPE = 'stripe',
  OTHER = 'other'
}
