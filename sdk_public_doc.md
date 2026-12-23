# Purchasely React Native SDK Documentation

This document provides comprehensive documentation for integrating and using the Purchasely React Native SDK with JavaScript/TypeScript.

> **Upgrading from v5?** The v5 paywall API has been **removed** in v6 in favour
> of the chainable builder API documented here. See
> [`MIGRATION-v6.md`](./MIGRATION-v6.md) for the complete old→new mapping. The
> Purchasely AI plugin and skills (`purchasely-integrate`, `purchasely-review`,
> `purchasely-debug`) can apply the migration for you.

---

## Table of Contents

1. [Requirements](#requirements)
2. [Installation](#installation)
3. [SDK Initialization](#sdk-initialization)
4. [Displaying Paywalls](#displaying-paywalls)
5. [Processing Transactions](#processing-transactions)
6. [Action Interceptor](#action-interceptor)
7. [User Identification](#user-identification)
8. [Subscription Status & Entitlements](#subscription-status--entitlements)
9. [Custom User Attributes](#custom-user-attributes)
10. [Data Processing Consent](#data-processing-consent)
11. [Event Listeners](#event-listeners)
12. [Pre-fetching Screens](#pre-fetching-screens)
13. [Deeplinks Management](#deeplinks-management)
14. [Platform-Specific Features](#platform-specific-features)

---

## Requirements

| Requirement | iOS | Android |
|-------------|-----|---------|
| Minimum OS Version | 11.0 | 21 |
| compileSdkVersion | - | 33 |
| targetSdkVersion | - | 33 |

---

## Installation

### Main Dependency

Install the Purchasely React Native SDK via NPM:

```shell
npm install react-native-purchasely --save
```

### iOS Setup

Update your Podfile to set the minimum iOS version:

```yaml
// Podfile

...

platform :ios, '11.0'

...
```

Then run:

```shell
cd ios && pod install
```

The iOS SDK comes from Swift Package Manager. You do not add anything for it:

- Use CocoaPods 1.13 or later.
- Do not add `pod 'Purchasely'` or the `Purchasely-iOS` package yourself.
- React Native 0.88 SwiftPM (preview): after `npx react-native spm add --deintegrate`, the bridge package adds the iOS SDK. Do not add the `Purchasely-iOS` package.
- `pod install` adds the build phase `[react-native-purchasely] Embed Purchasely.framework` to each app target. The phase embeds `Purchasely.framework` in the app.
- Linkages: CI tests static libraries (the React Native default) and static frameworks (`use_frameworks! :linkage => :static`). Dynamic frameworks build only when React Native builds from source (`RCT_USE_PREBUILT_RNCORE=0`): with the prebuilt React Native core, every pod that links React-Core fails to link.
- If you remove the bridge, the phase stays and does nothing. A clean build removes the old framework copy.

### Android Setup

Update your `android/build.gradle` file:

```groovy
// Edit file android/build.gradle
buildscript {
    ext {
        minSdkVersion = 21 //min version must not be below 21
        compileSdkVersion = 33
        targetSdkVersion = 33
    }
}

allprojects {
    repositories {
        mavenCentral()
    }
}
```

### Android Dependencies

> ⚠️ **Important**: The main Purchasely SDK (`react-native-purchasely`) does **NOT** include store implementations by default. This modular architecture allows you to include only the stores you need and avoid dependency conflicts.

With Android, you can choose to use Google Play Store and/or Huawei AppGallery and/or Amazon Appstore. **You must install the corresponding dependency for each store you want to support.**

#### Google Play Billing (Required for Google Play Store)

If your app is distributed on the **Google Play Store**, you **must** install the Google Play Billing dependency:

```shell
npm install @purchasely/react-native-purchasely-google --save
```

**Why is this required?**
- The Purchasely core SDK does not include the Google Play Billing library
- When you specify `androidStores: ['Google']` in initialization, the SDK looks for this dependency at runtime
- Without this dependency, purchases will not work on Android devices using Google Play Store
- The app may crash or fail to initialize properly on Android

#### Video Player (Required for Video Paywalls)

If your paywalls contain videos, you **must** install the Android video player dependency:

```shell
npm install @purchasely/react-native-purchasely-android-player --save
```

**Why is this required?**
- The core SDK does not include a video player to avoid conflicts with other media libraries you may have (e.g., Media3/ExoPlayer)
- Without this dependency, videos in paywalls will not play on Android
- If you already have your own video player that supports HLS, you can provide your own player view instead

#### Version Matching (Critical)

> ⚠️ **All Purchasely packages must be at the exact same version.** Mismatched versions will cause runtime errors or unexpected behavior.

```json
// package.json
"dependencies": {
  "react-native-purchasely": "6.0.0",
  "@purchasely/react-native-purchasely-google": "6.0.0",
  "@purchasely/react-native-purchasely-android-player": "6.0.0"
}
```

#### Complete Android Installation Example

For a typical app distributed on Google Play Store with video paywalls:

```shell
# Install all required dependencies
npm install react-native-purchasely --save
npm install @purchasely/react-native-purchasely-google --save
npm install @purchasely/react-native-purchasely-android-player --save
```

Then initialize with the Google store:

```typescript
await Purchasely.builder('YOUR_API_KEY')
    .stores(['google']) // Requires @purchasely/react-native-purchasely-google
    .storekitVersion('storeKit2')
    .start();
```

---

## SDK Initialization

> **v6 — paywall API only.** Initialization, paywall display, and action
> interception use the chainable builder API below. The v5 paywall methods
> (`Purchasely.start({...})`, `startWithAPIKey`,
> `presentPresentationForPlacement`, `fetchPresentation`,
> `setPaywallActionInterceptorCallback`, `onProcessAction`,
> `setDefaultPresentationResultCallback`, `readyToOpenDeeplink`, …) have been
> **removed**. See [`MIGRATION-v6.md`](./MIGRATION-v6.md) for the complete
> old→new mapping. All **core** methods (user, products, subscriptions,
> attributes, listeners) are unchanged.

Initialize the Purchasely SDK as early as possible in your application lifecycle
using `Purchasely.builder(apiKey)`.

> **`allowDeeplink` / `allowCampaigns` / `automaticDeeplinkHandling` are
> applied atomically.** When set on the builder, these three options are
> passed into the native `start()` call itself and applied before/during SDK
> startup on both platforms — there is no window where an early campaign or
> deeplink could fire against the wrong (default) value.

### Full Mode (Recommended)

In `full` mode, Purchasely handles the entire purchase flow including transactions and receipts.

```typescript
import Purchasely from 'react-native-purchasely';

// Only the API key is required; every other option has a sensible default.
try {
    const configured = await Purchasely.builder('YOUR_API_KEY')
        .runningMode('full')           // 'observer' (default) | 'full'
        .logLevel('error')             // 'debug' in development to see logs
        .appUserId(null)               // set your user id here if you know it
        .stores(['google'])            // Android: 'google' | 'huawei' | 'amazon'
        .storekitVersion('storeKit2')  // iOS: 'storeKit2' (recommended) | 'storeKit1'
        .start();

    if (configured) {
        console.log('Purchasely SDK configured successfully');
    }
} catch (e) {
    console.log('Purchasely SDK not configured properly', e);
}
```

### Observer (PaywallObserver) Mode

Use `observer` mode if you have an existing in-app purchase infrastructure and want to use Purchasely only for paywall display and analytics. **This is the default in v6.**

```typescript
import Purchasely from 'react-native-purchasely';

try {
    const configured = await Purchasely.builder('YOUR_API_KEY')
        .runningMode('observer')
        .logLevel('error')
        .stores(['google'])
        .storekitVersion('storeKit2')
        .start();
} catch (e) {
    console.log('Purchasely SDK not configured properly');
}
```

### Anonymous user id (6.1.0)

Set the anonymous user id that the SDK reports for this device.

```typescript
await Purchasely.builder('YOUR_API_KEY')
    .anonymousUserId('3f2504e0-4f89-11d3-9a0c-0305e82c3301')
    .start();
```

`id` must be a canonical UUID string. JavaScript has no UUID type, so the
native bridge parses the string. The bridge logs an error and skips the option
when the string is not a canonical UUID. The SDK still starts.

The SDK stores the id in uppercase. The SDK applies the id only when the device
holds no anonymous id yet. Pass `true` as the second argument to replace an
existing id:

```typescript
.anonymousUserId('3f2504e0-4f89-11d3-9a0c-0305e82c3301', true)
```

**`override: true` splits the user history.** The backend keeps every event and
every purchase under the previous id. Use `true` only when your app owns the
anonymous identity, for example after a cross-device restore.

### API proxy (6.1.0)

Route Purchasely API traffic through a proxy instead of `api.purchasely.io`,
for a region where that host is unreachable, such as mainland China.

```typescript
await Purchasely.builder('YOUR_API_KEY')
    .proxy('https://svc.purchasely.io')
    .start();
```

Purchasely operates a proxy at `https://svc.purchasely.io`. You can also host
your own.

The SDK overrides the API host only. The paywall host and the tracking host
always stay on production. `api` must be an `https` base URL with a host, and
it must carry no query, no fragment and no credentials. The native SDK refuses
any other value with an error log and keeps the production host.

Pass `null` to clear the proxy and return to `api.purchasely.io`:

```typescript
await Purchasely.builder('YOUR_API_KEY')
    .proxy(null)
    .start();
```

The three states differ:

| Call | Effect |
|------|--------|
| `.proxy('https://...')` | Routes the API host through the proxy |
| `.proxy(null)` | Clears the proxy, back to `api.purchasely.io` |
| never called | Leaves the current setting untouched |

This is a start-time option on both platforms. Neither native SDK has a
runtime setter for it.

### Web2App redemption (6.1.0)

Listen to the outcome of a Web2App redemption
(`{scheme}://ply/redeem/{token}`).

Set the listener on the start chain, the same way the native SDKs do:

```typescript
import Purchasely from 'react-native-purchasely';

await Purchasely.builder('YOUR_API_KEY')
    .webRedemptionListener((result) => {
        if (result.isSuccess) {
            console.log('Redemption granted', result.context?.subscription);
            if (result.replay) {
                console.log('The server reports this token was redeemed before');
            }
        } else {
            console.log('Redemption failed', result.errorCode, result.errorMessage);
        }
    })
    .start();
```

The second argument is a shorthand for `appHandlesRedemptionAlert`:

```typescript
.webRedemptionListener(onRedemption, true) // the app shows the result screen
```

**Set the listener on the chain, not after `start()`.** A redemption can
settle during `start()`, from a cold start that the link itself triggered, or
from a token that a previous launch left pending. The chain form subscribes
the callback before `start()` runs, so that case cannot be missed.

`Purchasely.addWebRedemptionListener(cb)` and
`Purchasely.removeWebRedemptionListener()` remain available for an app that
must add or replace the listener while the SDK is already running. A
redemption that settles during `start()` is then missed.

The SDK calls the listener on the main thread, exactly once per settled
redemption, on success and on failure alike.

`appHandlesRedemptionAlert` decides *when* the SDK calls the listener:

| Value | The SDK shows | The SDK calls the listener |
|-------|---------------|----------------------------|
| `false` (default) | its own result popin | after the user acknowledges the popin |
| `true` | nothing | as soon as the redemption settles |

Use `true` when your app shows its own result screen.

The result has five fields:

| Field | Description |
|-------|-------------|
| `isSuccess` | `true` for a granted redemption, `false` for a failed one |
| `context` | What the redemption granted, or `null`. `context.subscription` is separately nullable |
| `replay` | `true` when the server reports the token was redeemed before |
| `errorCode` | `'EXPIRED_REDEMPTION_TOKEN'`, `'INVALID_REDEMPTION_TOKEN'`, or `null` |
| `errorMessage` | Human-readable reason, or `null` |

Three behaviours to know:

- `replay` is a verdict about the **token**, not an observation of the user.
  The SDK keeps no cache and calls the server on every attempt.
- A redemption deeplink is **not** subject to `allowDeeplink`. The native SDK
  intercepts `ply/redeem` out of band, so a redemption still completes with
  `allowDeeplink(false)`.
- **On both platforms**, `errorMessage` for an expired link can contain a
  masked email address, so you can tell the user where the fresh link went.
  That hint is personal data. Show it to the user. Do not send it to an
  analytics stack or to a crash reporter, and do not make that rule
  platform-specific. The `REDEMPTION_FAILED` event drops the hint on iOS and
  on Android alike.

The SDK also emits two analytics events for a redemption,
`REDEMPTION_CONSUMED` and `REDEMPTION_FAILED`. Read them with
`Purchasely.addEventListener`.

### API Key

You can find your API Key in the Purchasely Console under **App settings > Backend & SDK configuration**.

---

## Displaying Paywalls

Purchasely paywalls are displayed using **placements**. A placement is a specific location in your app where you want to display a paywall (e.g., onboarding, settings, premium feature).

### Display a Placement

`Purchasely.presentation.placement(id).build()` returns a `PresentationRequest`.
Calling `display()` shows the paywall and resolves at **dismiss** with a
`PLYPresentationOutcome`.

```typescript
import Purchasely from 'react-native-purchasely';

try {
    const outcome = await Purchasely.presentation
        .placement('ONBOARDING')
        .contentId('my_content_id') // optional: associate content with the purchase
        .build()
        .display();

    // outcome: { presentation, purchaseResult, plan, closeReason, error }
    if (outcome.error) {
        console.error(outcome.error.message);
    } else if (
        outcome.purchaseResult === 'purchased' ||
        outcome.purchaseResult === 'restored'
    ) {
        console.log('User purchased ' + outcome.plan?.name);
        // Update entitlements to unlock content
    } else {
        console.log('User dismissed: ' + outcome.closeReason);
    }
} catch (e) {
    console.error(e);
}
```

You can also target a specific screen, product, or plan:

```typescript
// Specific presentation by screen id
await Purchasely.presentation.screen('SCREEN_ID').build().display();

// Specific product (content) inside a screen
await Purchasely.presentation.screen('SCREEN_ID').contentId('CONTENT_ID').build().display();
```

### Display Results

`display()` resolves with a `PresentationOutcome`:

| Field | Description |
|-------|-------------|
| `presentation` | The displayed presentation (or `null`) |
| `purchaseResult` | `'purchased'` \| `'restored'` \| `'cancelled'` \| `null` |
| `plan` | The purchased plan (when `purchaseResult` is `'purchased'`/`'restored'`) |
| `closeReason` | `'button'` \| `'backSystem'` \| `'programmatic'` (when no purchase) |
| `error` | Error object, mutually exclusive with `closeReason` |

### Embedded Paywall (Nested View)

Instead of a full-screen paywall, embed `PLYPresentationView` directly inside
your own layout:

```tsx
import { PLYPresentationView } from 'react-native-purchasely';

<PLYPresentationView
    placementId="ACCOUNT"
    flex={1}
    onPresentationClosed={(outcome) => {
        // Same 5-field PLYPresentationOutcome as request.display():
        // { presentation, purchaseResult, plan, closeReason, error }
        console.log('Dismissed: ' + outcome.purchaseResult + ' / ' + outcome.closeReason);
    }}
/>
```

`onPresentationClosed` fires once, when the embedded presentation is
dismissed. You can also pass a preloaded `request` prop (from
`Purchasely.presentation....build().preload()`) instead of `placementId` to
reuse an already-loaded presentation without loading it twice. Note:
unmounting a `<PLYPresentationView request={...}>` without dismissing it
evicts the preloaded entry natively (iOS/Android parity) — remounting the
same `request` then shows a blank view until `request.preload()` is called
again. Each `request.preload()` call assigns a new `requestId`. A mounted view keeps
the `requestId` it was mounted with: remount it (change its React `key`) to
show a newer preload.

---

## Processing Transactions

### Full Mode

In `full` mode, the Purchasely SDK automatically launches the native in-app purchase flow when a user clicks on a purchase button and handles the transaction. You only need to update entitlements once you have confirmation that the purchase was processed.

```typescript
try {
    const outcome = await Purchasely.presentation
        .placement('onboarding')
        .build()
        .display();

    if (
        outcome.purchaseResult === 'purchased' ||
        outcome.purchaseResult === 'restored'
    ) {
        console.log('User purchased ' + outcome.plan?.name);
        // Update entitlements to unlock the access to the contents
    }
} catch (e) {
    console.error(e);
}
```

### Observer Mode with Action Interceptor

In `observer` mode, you handle purchases with your own infrastructure while using Purchasely for paywall display. Use `Purchasely.interceptAction(kind, handler)` — the handler returns `'success' | 'failed' | 'notHandled'` (there is no more `onProcessAction`).

```typescript
import { Platform } from 'react-native';

Purchasely.interceptAction('purchase', async (info, payload) => {
    if (payload?.kind !== 'purchase') {
        return 'notHandled';
    }
    try {
        // The store product id (sku) the user clicked on in the paywall
        const storeProductId = payload.plan.productId;

        if (Platform.OS === 'android') {
            // Only for Android you can retrieve other information
            const basePlanId = payload.subscriptionOffer?.basePlanId;
            const offerId = payload.subscriptionOffer?.offerId;
            const offerToken = payload.subscriptionOffer?.offerToken;
        }

        const success = await MyPurchaseSystem.purchase(storeProductId);
        if (success) {
            Purchasely.synchronize(); // Synchronize all purchases with Purchasely
            return 'success';
        }
        return 'failed';
    } catch (e) {
        console.log(e);
        return 'failed';
    }
});

Purchasely.interceptAction('restore', async () => {
    try {
        await MyPurchaseSystem.restorePurchases();
        Purchasely.synchronize();
        return 'success';
    } catch (e) {
        return 'failed';
    }
});
```

---

## Action Interceptor

The action interceptor lets you intercept and handle user actions on the paywall. Register **one handler per action kind** with `Purchasely.interceptAction(kind, handler)`. The handler returns a result string that tells the SDK how the action was handled:

- `'success'` — you handled the action successfully
- `'failed'` — you tried to handle it but it failed
- `'notHandled'` — let the SDK perform its default behaviour

### Available Action Kinds

| Kind | Description |
|------|-------------|
| `purchase` | User tapped a purchase button |
| `restore` | User tapped the restore button |
| `login` | User tapped the login button |
| `close` / `closeAll` | User tapped the close button |
| `navigate` | User wants to navigate to an external URL |
| `openPresentation` | User wants to open another presentation |
| `openPlacement` | User wants to open another placement |
| `promoCode` | User wants to enter a promo code |
| `webCheckout` | User wants to start a web checkout |

### Implementation

```typescript
import Purchasely from 'react-native-purchasely';
import { Linking } from 'react-native';

Purchasely.interceptAction('navigate', async (info, payload) => {
    if (payload?.kind === 'navigate') {
        console.log('User wants to navigate to ' + payload.url);
        Linking.openURL(payload.url);
        return 'success';
    }
    return 'notHandled';
});

Purchasely.interceptAction('login', async () => {
    console.log('User wants to login');
    // Present your own screen for the user to log in
    Purchasely.userLogin('MY_USER_ID');
    return 'success';
});

Purchasely.interceptAction('purchase', async (info, payload) => {
    if (payload?.kind === 'purchase') {
        // If you want to handle the purchase yourself
        return 'notHandled';
    }
    return 'notHandled';
});
```

### Removing interceptors

```typescript
Purchasely.removeActionInterceptor('navigate');
Purchasely.removeAllActionInterceptors();
```

---

## User Identification

### Anonymous Users

The Purchasely SDK automatically generates and assigns an `anonymous_user_id` to each user, maintaining consistency as long as the app remains installed on the device.

```typescript
// Get the anonymous user ID
const anonymousId = await Purchasely.getAnonymousUserId();
console.log('Anonymous User ID: ' + anonymousId);
```

### User Login

To authenticate users and associate purchases with their account:

```typescript
// Login with user ID
Purchasely.userLogin('123456789').then((refresh) => {
    if (refresh) {
        // You should call your backend to refresh user entitlements
        console.log('User logged in, refresh entitlements');
    }
});
```

### User Logout

To sign out a user:

```typescript
// Logout user (clears user ID and custom attributes)
Purchasely.userLogout();
```

### Login from Paywall

To handle the login button on the paywall, intercept the `login` action:

```typescript
Purchasely.interceptAction('login', async () => {
    console.log('User wants to login');
    // Present your own screen for the user to log in
    Purchasely.userLogin('MY_USER_ID');
    return 'success';
});
```

---

## Subscription Status & Entitlements

### Retrieve User Subscriptions

Purchasely offers a way to retrieve active subscriptions directly from your mobile app:

```typescript
try {
    const subscriptions = await Purchasely.userSubscriptions();
    console.log('==> Subscriptions');
    if (subscriptions[0] !== undefined) {
        console.log(subscriptions[0].plan);
        console.log(subscriptions[0].subscriptionSource);
        console.log(subscriptions[0].nextRenewalDate);
        console.log(subscriptions[0].cancelledDate);
    }
} catch (e) {
    console.log(e);
}
```

#### Nullable fields (6.1.0)

`purchaseToken`, `nextRenewalDate` and `cancelledDate` are optional **and**
nullable. Guard them before use:

```typescript
const token = subscriptions[0]?.purchaseToken ?? null;
```

The two platforms report an absent value differently. iOS omits the key, so you
read `undefined`. Android assigns the key from a nullable field, so you read an
explicit `null`. Never treat any of the three as an empty string.

`purchaseToken` is Android-only: the native iOS `PLYSubscription` has no
purchase token property, so the iOS bridge cannot report one.

#### `subscriptionSource` values

| Value | Meaning |
|-------|---------|
| `APPLE_APP_STORE` | Bought on the App Store |
| `GOOGLE_PLAY_STORE` | Bought on Google Play |
| `HUAWEI_APP_GALLERY` | Bought on Huawei AppGallery |
| `AMAZON_APPSTORE` | Bought on the Amazon Appstore |
| `WEB_CHECKOUT_STRIPE` | Bought through web checkout. **New in 6.1.0.** A subscription granted by a Web2App redemption reports this source |
| `NONE` | No source |

> **Note**: There is a **few seconds delay** for `Purchasely.userSubscriptions()` to be updated after a purchase or restoration. If you rely on this method to get the current subscription status right after a purchase, you should **wait for 3 seconds** before calling this method.

---

## Custom User Attributes

Custom User Attributes allow you to segment users and personalize their journey.

### Supported Types

- `String`
- `Int` (Number)
- `Float` (Number)
- `Bool` (Boolean)
- `Date`
- `Array of Strings`

### Setting Attributes

```typescript
// Set individual attributes
Purchasely.setUserAttributeWithString('gender', 'man');
Purchasely.setUserAttributeWithNumber('age', 21);
Purchasely.setUserAttributeWithNumber('weight', 78.2);
Purchasely.setUserAttributeWithBoolean('premium', true);
Purchasely.setUserAttributeWithDate('subscription_date', new Date());
```

`setUserAttributeWithNumber` infers `Int` vs `Double` from the JS value. To
call the underlying typed native setter explicitly, use the typed variants
instead:

```typescript
Purchasely.setUserAttributeWithInt('age', 21);
Purchasely.setUserAttributeWithDouble('weight', 78.2);
Purchasely.setUserAttributeWithIntArray('lucky_numbers', [3, 7, 42]);
Purchasely.setUserAttributeWithDoubleArray('scores', [9.5, 10, 7.25]);
```

> **iOS/Android precision divergence.** `setUserAttributeWithDouble` (and
> `…WithDoubleArray`) keep full `double` precision on iOS; the Android native
> SDK has no `Double` attribute overload, so the value is stored as a `Float`
> there. See [Documented Platform Divergences](#documented-platform-divergences).

### Retrieving Attributes

```typescript
// Get all attributes
const attributes = await Purchasely.userAttributes();
console.log(attributes); // Returns a PurchaselyUserAttribute object with key and value

// Retrieve a specific attribute
const dateAttribute = await Purchasely.userAttribute('subscription_date');
// For dates, parse the ISO 8601 string to retrieve the Date object
console.log(new Date(dateAttribute).getFullYear());
```

### Incrementing / Decrementing Counters

```typescript
// Increment a user attribute
Purchasely.incrementUserAttribute({ key: 'viewed_articles' });
// Increment by a specific number
Purchasely.incrementUserAttribute({ key: 'viewed_articles', value: 3 });

// Decrement a user attribute
Purchasely.decrementUserAttribute({ key: 'viewed_articles' });
// Decrement by a specific number
Purchasely.decrementUserAttribute({ key: 'viewed_articles', value: 7 });
```

### Clearing Attributes

```typescript
// Remove one attribute
Purchasely.clearUserAttribute('size');

// Remove all attributes
Purchasely.clearUserAttributes();
```

> **Note**: `Purchasely.userLogout()` will automatically clear all custom user attributes unless you call `Purchasely.userLogout(false)`.

---

## Data Processing Consent

Let users opt out of non-essential data processing by revoking consent per purpose with `revokeDataProcessingConsent`.

### Purposes

| `PLYDataProcessingPurpose` | Wire value | Availability |
|---|---|---|
| `ANALYTICS` | `analytics` | iOS, Android |
| `IDENTIFIED_ANALYTICS` | `identified-analytics` | iOS, Android |
| `CAMPAIGNS` | `campaigns` | iOS, Android |
| `PERSONALIZATION` | `personalization` | iOS, Android |
| `THIRD_PARTY_INTEGRATION` | `third-party-integration` | iOS, Android |
| `SUPPORT_INVESTIGATION` | `support-investigation` | iOS, Android 6.3.0+ |
| `REFUND_HANDLING` | `refund-handling` | iOS 6.2.0+ (ignored on Android) |
| `ALL_NON_ESSENTIALS` | `all-non-essentials` | iOS, Android |

`ALL_NON_ESSENTIALS` expands to `ANALYTICS`, `IDENTIFIED_ANALYTICS`, `CAMPAIGNS`, `PERSONALIZATION`, `THIRD_PARTY_INTEGRATION` and `SUPPORT_INVESTIGATION` on iOS and Android 6.3.0. On iOS, add `REFUND_HANDLING` explicitly to revoke it. Android ignores `REFUND_HANDLING`, so `[REFUND_HANDLING]` alone is the same as `[]`.

The bridge keeps every purpose of the list when `ALL_NON_ESSENTIALS` is one of them.

`REFUND_HANDLING` states that the user refuses processing of the consumption data attached to a refund request. The SDK only carries this flag to Purchasely; it does not change any local behavior.

### Set Semantics

Each call **replaces** the stored set of revoked purposes; nothing is merged with previous calls. Always pass the complete list of purposes the user currently refuses.

```typescript
import Purchasely, { PLYDataProcessingPurpose } from 'react-native-purchasely';

// Revoke everything non-essential plus refund handling
Purchasely.revokeDataProcessingConsent([
  PLYDataProcessingPurpose.ALL_NON_ESSENTIALS,
  PLYDataProcessingPurpose.REFUND_HANDLING,
]);

// Later: the user accepts analytics again but still refuses refund handling.
// Pass the full remaining set, not just the change.
Purchasely.revokeDataProcessingConsent([
  PLYDataProcessingPurpose.CAMPAIGNS,
  PLYDataProcessingPurpose.PERSONALIZATION,
  PLYDataProcessingPurpose.THIRD_PARTY_INTEGRATION,
  PLYDataProcessingPurpose.REFUND_HANDLING,
]);

// Grant all purposes back
Purchasely.revokeDataProcessingConsent([]);
```

Call it before `Purchasely.start()` or as soon as the user's choice changes. Unknown values are ignored by the native SDKs. A list with only unknown values has the same effect as an empty list.

---

## Event Listeners

### UI / SDK Events Listener

When users interact with Purchasely Screens, the SDK triggers events. Implement an event listener to forward these events to analytics platforms.

```typescript
Purchasely.addEventListener((event) => {
    console.log('Event received: ' + event.name);
    console.log('Event properties: ' + JSON.stringify(event.properties));

    // Forward to your analytics platform
    // Analytics.track(event.name, event.properties);
});
```

### User Subscription Status Listener (6.3.0)

`addUserSubscriptionStatusListener` replaces `addPurchasedListener`
(deprecated, same behavior). The callback gets one status call (`reason` is
`null`) when the SDK knows the status, then each change. Several listeners are
allowed.

```typescript
const subscription = Purchasely.addUserSubscriptionStatusListener((status) => {
    // status: { isActive, reason, subscription }
    // reason: 'PURCHASED' | 'RESTORED' | 'EXPIRED' | 'WEB_REDEEMED' | null
    // subscription: same shape as userSubscriptions(), or null
    console.log(status.isActive, status.reason, status.subscription);
});

// Later:
Purchasely.removeUserSubscriptionStatusListener(subscription);
```

`subscription` is `null` only in a status call for a user who has no
subscription (`isActive` is then `false`). The first listener makes the bridge
register one native listener. A listener added later gets the last status that
the bridge received, once, after `addUserSubscriptionStatusListener` returns.
The last `remove()` unregisters the native listener.

### Custom User Attributes Listener

When a user submits answers to a survey, custom user attributes can be set automatically by the SDK:

```typescript
Purchasely.setUserAttributeListener((attribute) => {
    console.log('Attribute key: ' + attribute.key);
    console.log('Attribute value: ' + attribute.value);
    console.log('Attribute type: ' + attribute.type);
    console.log('Attribute source: ' + attribute.source);

    // Ignore if source is CLIENT (set by your app)
    if (attribute.source === PLYUserAttributeSource.PURCHASELY) {
        // Process attribute set by Purchasely (e.g., from surveys)
    }
});
```

### Forms Listener (6.4.0)

A screen can contain text fields and forms. The SDK shows the form, checks the
answers and gives them to your app when the user submits it:

```typescript
const subscription = Purchasely.addFormListener(({ formId, values, presentation }) => {
    const email = values.email as string | undefined;
    const newsletter = values.newsletter as boolean | undefined;
});

// Later
subscription.remove();
```

- A text field gives a `string`. A selected option gives its value: a `boolean` when the value is `true` or `false` (a switch or a radio button), else a `string`. So a switch with custom values gives a `string`. A question with several answers gives a `string[]`.
- A field that is empty, hidden by its condition or has no selection has no key.
- A quiz that the user validates also calls the listener.
- Several screens can use the same `formId`. Use `presentation?.screenId` to know the screen.
- The next actions of the button, for example close, do not wait for your callback.
- `Purchasely.removeFormListener()` removes all the listeners.

### Custom Events (6.2.0)

Send an event that you declared in the Console with `emit`:

```typescript
Purchasely.emit('recipe_viewed', { recipe_id: 42, vegan: true });
```

- The name must match the Console declaration exactly. An undeclared name is dropped.
- The SDK does not check the property types. The backend casts each value against the declared `data_type`.
- Pass dates as ISO strings.
- The event does not reach `addEventListener`.

---

## Pre-fetching Screens

Pre-fetch paywalls from the network before displaying them for a better user experience.

### Benefits

- Display the Screen only after it has been loaded
- Handle network errors gracefully
- Show a custom loading screen
- Pre-load during app navigation

### Implementation

Build a `PresentationRequest`, `preload()` it to fetch the screen from the
network, then `display()` the same request when you are ready to show it.

```typescript
import Purchasely, { PLYPresentationType } from 'react-native-purchasely';

try {
    const request = Purchasely.presentation.placement('ONBOARDING').build();

    // Preload resolves once the screen is loaded
    const presentation = await request.preload();

    if (presentation.type == PLYPresentationType.DEACTIVATED) {
        // No paywall to display
        return;
    }

    if (presentation.type == PLYPresentationType.CLIENT) {
        // Display your own paywall (BYOS)
        const planIds = presentation.plans;
        return;
    }

    // Display the preloaded Purchasely paywall; resolves at dismiss
    const outcome = await request.display();

    if (
        outcome.purchaseResult === 'purchased' ||
        outcome.purchaseResult === 'restored'
    ) {
        console.log('User purchased ' + outcome.plan?.name);
    } else {
        console.log('Dismissed: ' + outcome.closeReason);
    }
} catch (e) {
    console.error(e);
}
```

### Presentation Types

| Type | Description |
|------|-------------|
| `NORMAL` | Default Purchasely paywall |
| `FALLBACK` | Fallback paywall (requested one not found) |
| `DEACTIVATED` | No paywall for this placement |
| `CLIENT` | Your own paywall (BYOS) |

#### No screen: `DEACTIVATED` and `CLIENT` (6.3.0)

A campaign experiment can serve a "no screen" arm: the presentation `type` is
`DEACTIVATED`. `display()` on it shows nothing. It resolves once with an outcome
that holds the presentation, no error and no purchase result, and the SDK counts
the exposure (`EXPERIMENT_EXPOSED`). The same holds for a `CLIENT` presentation
when the app registered no Custom Screen provider (see below).

If your app does not call `display()` (an inline placement, for example), call
`exposed()` on the preloaded presentation at the moment the user would have seen
the screen. It sends `EXPERIMENT_EXPOSED` at each
call, and does nothing for a presentation that serves no experiment. It rejects
when the presentation did not come from `preload()`.

```typescript
const presentation = await Purchasely.presentation.placement('inline').build().preload();
if (presentation.type === PLYPresentationType.DEACTIVATED) {
    await presentation.exposed();
}
```

`EXPERIMENT_ASSIGNED` and `EXPERIMENT_EXPOSED` events carry
`properties.experiment_id` and `properties.experiment_variant_id`.

### Custom Screens (6.4.0)

A Custom Screen is a `CLIENT` screen rendered by your app: a step of a
Purchasely flow, or a `CLIENT` presentation you `display()`. The SDK keeps the
flow (transitions, navigation) and renders a React component of your app, on
the app's React instance.

Register the component, then its name after `start()`:

```tsx
// index.js
AppRegistry.registerComponent('PurchaselyCustomScreen', () => PurchaselyCustomScreen);

// after Purchasely.builder(...).start()
await Purchasely.setCustomScreenProvider({ componentName: 'PurchaselyCustomScreen' });
```

The component gets the presentation of the step in its props. Navigate with it:

```tsx
import { type PLYCustomScreenProps, usePurchaselyCustomScreen } from 'react-native-purchasely';

export default function PurchaselyCustomScreen(props: PLYCustomScreenProps) {
    const { presentation, executeConnection, back, close } = usePurchaselyCustomScreen(props);
    return (
        <View>
            {presentation.connections?.map((connection) => (
                <Button key={connection.id} title={connection.id ?? ''}
                    onPress={() => executeConnection(connection.id ?? undefined)} />
            ))}
            <Button title="Continue" onPress={() => executeConnection()} />
            <Button title="Back" onPress={back} />
            <Button title="Close" onPress={close} />
        </View>
    );
}
```

`executeConnection()` without an id runs the default connection of the step.
The same calls exist outside the hook: `Purchasely.executeConnection(presentation, id?)`,
`Purchasely.customScreenBack(presentation)` and `Purchasely.customScreenClose(presentation)`.
They act only on the presentation a Custom Screen received. `removeCustomScreenProvider()`
removes the provider.

- iOS finds the React root view factory on the app delegate: an `RCTAppDelegate`
  subclass, or a `reactNativeFactory` property (React Native 0.79+ and Expo
  templates). Without one, the step does not show and a warning is logged.
- A Custom Screen is not shown inside a `PLYPresentationView`.
- iOS: `back()` closes the whole flow. To go back one step, use a connection
  that goes back.
- A `CLIENT` presentation displayed outside a flow: on Android, `close()` does
  not close it (use `back()`); on iOS, `display()` does not resolve after
  `close()`. Prefer a flow.

---

## Deeplinks Management

To enable Purchasely to display screens via deeplinks, you need to:

1. Pass the deeplink to the Purchasely SDK
2. Allow the display when your app is ready
3. Set a default presentation handler

### Passing the Deeplink

```typescript
Purchasely.handleDeeplink('app://ply/presentations/')
    .then((value) => console.log('Deeplink handled by Purchasely? ' + value));
```

### Allowing the Display

Deeplink display is now allowed via the start builder (replaces
`readyToOpenDeeplink(true)`):

```typescript
await Purchasely.builder('YOUR_API_KEY')
    .allowDeeplink(true)
    .start();
```

### Setting the Default Presentation Handler

Paywalls the **SDK opens itself** — a campaign, a deeplink, or a Promoted
In-App Purchase — have no `PresentationRequest` in your code to attach an
`onDismissed` callback to. Register the **global default dismiss handler**
instead (replaces `setDefaultPresentationResultCallback` /
`setDefaultPresentationResultHandler`):

```typescript
const subscription = Purchasely.setDefaultPresentationDismissHandler((outcome) => {
    // outcome: { presentation, purchaseResult, plan, closeReason, error }
    console.log('SDK-opened presentation dismissed: ' + outcome.purchaseResult);

    if (outcome.plan != null) {
        console.log('Plan Vendor ID: ' + outcome.plan.vendorId);
        console.log('Plan Name: ' + outcome.plan.name);
    }
});

// Only one handler is active at a time — calling again replaces it.
// Remove it (e.g. on unmount) with either:
subscription.remove();
// …or:
Purchasely.removeDefaultPresentationDismissHandler();
```

> For a paywall **your own code** displays
> (`Purchasely.presentation....build().display()`), read the outcome from
> that call directly, or attach `.onDismissed(...)` on the builder — the
> default handler above is only for presentations the SDK triggers on its own.

### Displaying the Default Placement

`Purchasely.presentation.default()` targets the SDK's configured default
placement. Use it like any other placement when **you** want to display it
yourself:

```typescript
await Purchasely.presentation.default().build().display();
```

---

## Platform-Specific Features

### StoreKit Selection (iOS)

Choose between StoreKit 1 and StoreKit 2 for iOS:

```typescript
await Purchasely.builder('YOUR_API_KEY')
    .storekitVersion('storeKit2') // 'storeKit2' = StoreKit 2, 'storeKit1' = StoreKit 1
    .start();
```

> **Recommendation**: Use StoreKit 2 (`storekitVersion('storeKit2')`) for new integrations.

### Promotional Offer Signing (iOS)

`signPromotionalOffer` is deprecated. It signs over the anonymous user id. Use `signPromotionalOfferWithToken` (6.2.0):

```typescript
const signature = await Purchasely.signPromotionalOfferWithToken({
    storeProductId: 'com.example.plus.yearly',
    storeOfferId: 'com.example.plus.yearly.winback',
    // purchaseContextToken: '<your UUID>', // optional
});
// signature.purchaseContextToken is the lowercase UUID that the signature covers.
```

- Put `signature.purchaseContextToken` in the account field of the purchase that redeems the offer.
- In Observer mode, set StoreKit 1 `applicationUsername` to the returned `purchaseContextToken` exactly. With StoreKit 2, pass its UUID as the purchase `appAccountToken`. Do not use the anonymous user id or generate another token: Apple rejects the offer when the purchase carries a different value from the one used to sign it.
- When you give no token, native creates one. A token that is not a canonical UUID string rejects the promise.
- Android has no equivalent. The method resolves `null`.

### Android Stores

Purchasely supports multiple Android stores:

```typescript
await Purchasely.builder('YOUR_API_KEY')
    .stores(['google']) // Options: 'google', 'huawei', 'amazon'
    .start();
```

To use multiple stores:

```typescript
.stores(['google', 'huawei'])
```

> **Note**: Install the corresponding dependencies for each store you want to support.

### Android-Specific Purchase Parameters

When intercepting purchases on Android, you can access additional parameters from the typed `purchase` payload:

```typescript
Purchasely.interceptAction('purchase', async (info, payload) => {
    if (payload?.kind === 'purchase' && Platform.OS === 'android') {
        const basePlanId = payload.subscriptionOffer?.basePlanId;
        const offerId = payload.subscriptionOffer?.offerId;
        const offerToken = payload.subscriptionOffer?.offerToken;
    }
    return 'notHandled';
});
```

### Documented Platform Divergences

A few behaviors intentionally differ between iOS and Android because the
underlying native SDKs don't expose the same primitives. These are current
native SDK limitations, not bridge bugs — the React Native bridge forwards
exactly what each platform's SDK reports.

| Behavior | iOS | Android |
|----------|-----|---------|
| `interceptAction('close' \| 'closeAll', ...)` payload `closeReason` | Always `'button'` — the native iOS SDK does not report the real close reason to the interceptor | The actual close reason (`'button'` \| `'backSystem'` \| `'programmatic'`) |
| `PLYPresentation.contentId` (on `outcome.presentation`, `preload()`, and the interceptor's `info.presentation`) | Always `null` — not exposed by the native iOS SDK 6.0.0 presentation object | Populated when the presentation has a content id |
| `setUserAttributeWithDouble` / `…WithDoubleArray` | Full `double` precision | Stored as `Float` — the native Android SDK has no `Double` attribute overload |

---

## Troubleshooting

### Common Issues

1. **SDK not configured**: Ensure you call `Purchasely.builder(apiKey)....start()` before any other SDK methods.

2. **Purchases not working**: Verify that you've added the correct store dependencies and they're all at the same version.

3. **Paywall not displaying**: Check that:
   - The placement exists in your Purchasely Console
   - The SDK is properly initialized
   - You have an active internet connection

4. **StoreKit issues on iOS**: Ensure your iOS deployment target is set to at least 11.0.

### Debug Mode

Enable debug logging during development:

```typescript
await Purchasely.builder('YOUR_API_KEY')
    .logLevel('debug') // Use 'error' in production
    .start();
```

---

## Additional Resources

- [Purchasely Console](https://console.purchasely.io)
- [NPM Package](https://www.npmjs.com/package/react-native-purchasely)
- [Purchasely Documentation](https://docs.purchasely.com)
