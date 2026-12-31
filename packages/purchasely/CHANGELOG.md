# Changelog

All notable changes to `react-native-purchasely` are documented in this file.

## [6.4.2]

Native SDKs: iOS 6.4.1 and Android 6.4.1. Full changelog available at
https://docs.purchasely.com/changelog.

### Changed

- Android: `plan.type` is a `PlanType` number in products, subscriptions and
  redemption results, as in the `PLYPlan` type. Before, it was a string such as
  `"RENEWING_SUBSCRIPTION"`. If your app compares it with a string, compare it
  with `PlanType`. These plans also have `basePlanId`.
- iOS: the `close` and `closeAll` interceptors get `closeReason: 'button'`.
  Before, they got `'programmatic'`.
- iOS: an inline `PLYPresentationView` sends one `PRESENTATION_VIEWED`, not two,
  and one `PRESENTATION_CLOSED` when the user closes it. Before, it sent no
  `PRESENTATION_CLOSED`. While the user refuses the `ANALYTICS` purpose, your app
  gets no event for an inline view, as for the other screens.
- Android: a flow that the user closes with the system back key gives
  `closeReason: 'backSystem'`.
- Android: a tap beside a dismissible drawer closes it, as on iOS.
- Android: `IN_APP_PURCHASED` arrives only after the payment, not for a pending
  purchase.
- Android: `backgroundColor` and `progressColor` show the color that you pass. If
  your app passed another color to compensate, pass the real one.
- Android: the Google package uses the Google Play Billing Library 9.2.1.

### Fixed

- iOS: `progressColor` of a presentation is applied to the loading indicator.
  Before, it was ignored.
- iOS: `setUserAttributeWithNumberArray` keeps every number of an array that has
  decimals. Before, `[1.25, 3]` was read back as `[1.25]`.
- iOS: texts and buttons no longer disappear from a row of percent widths, and
  column headers no longer disappear from a comparison table.
- iOS: an infinite carousel opens on its first slide, and links and texts below a
  carousel stay visible.
- Android: purchases work again when Google Play comes back. Before, they failed
  until the app restarted.
- Android: after a restart, the SDK sends no stored event while the user refuses
  the `ANALYTICS` purpose. It applies the other refused purposes from the start.
- Android: buttons in a row of percent widths are no longer cut.
- Android: a refused font weight, a Lottie error or a failed haptic feedback no
  longer crashes a screen.

## [6.4.1]

Native SDKs: iOS 6.4.0 and Android 6.4.0 (no change).

### Fixed

- iOS: an app with React Native 0.89 compiles again. In 6.4.0, the build failed
  because the `constantsToExport()` override of the bridge returned an optional.
  The constants do not change.

## [6.4.0]

Native SDKs: iOS 6.4.0 and Android 6.4.0. Full changelog available at
https://docs.purchasely.com/changelog.

### Added

- Forms: `Purchasely.addFormListener(callback)` and `removeFormListener()`. The
  callback gets `{ formId, values, presentation }` when the user submits a form
  of a screen, or validates a quiz. A text field gives a `string`. A selected
  option gives its value: a `boolean` when the value is `true` or `false` (a
  switch or a radio button), else a `string`. A question with several answers
  gives a `string[]`. Text fields and forms need no other code.
- `Attributes.PIANO_VISITOR_ID`, for Piano Analytics, on iOS and Android.
- `component_name` in the properties of the `OPTIONS_VALIDATED` event.
- Custom Screens (BYOS): `Purchasely.setCustomScreenProvider({ componentName })`
  renders a React component registered with `AppRegistry` for the `CLIENT`
  steps of Purchasely flows and for a displayed `CLIENT` presentation. The
  component gets the presentation in its props, with its `connections`, and
  navigates with `usePurchaselyCustomScreen(props)` (`executeConnection`,
  `back`, `close`). Also `removeCustomScreenProvider()`, `executeConnection()`,
  `customScreenBack()` and `customScreenClose()`. `PLYPresentation` gets
  `connections` and `customScreenId`.

### Changed

- `userLogin` with another user while one is logged in now logs the first user
  out and clears their user attributes. Set the attributes of the new user
  after `userLogin`.
- The built-in attribute `ply_campaigns` replaces `ply_experiments`,
  `ply_number_of_campaigns_displayed`, `ply_campaigns_first_displayed_at`,
  `ply_campaigns_last_displayed_at` and
  `ply_campaigns_last_display_session_number`. `getBuiltInAttributes()` and
  `getBuiltInAttribute()` no longer return them.
- The SDK no longer saves the answers given in a screen as user attributes when
  the user refuses the `PERSONALIZATION` purpose.
- iOS: closing a flow sends one `PRESENTATION_CLOSED`, not one for each step.
- iOS: campaigns that SDK events trigger no longer depend on the `ANALYTICS`
  consent. To stop campaigns, revoke `CAMPAIGNS`.
- iOS: bridge serialization implementations moved to Swift. The published
  `asDictionary`, `isEligibleForIntroductoryOffer:`, and `ply_fromHex:`
  selectors remain available; undocumented Objective-C internals, including
  the global view-controller close category and internal transition factory,
  were removed.

### Deprecated

- `Attributes.AT_INTERNET_ID_CLIENT`: use `Attributes.PIANO_VISITOR_ID`.

### Fixed

- Android: `getBuiltInAttribute()` returns an attribute that is an object, for
  example `ply_holdout`. Before, the bridge could not convert it.
- Android: `getBuiltInAttributes()` no longer rejects when an attribute contains
  JSON values, for example the subscriptions of the user.
- iOS: `remove()` on a subscription, after the call that removes every listener of
  that event (for example `removeEventListener()`), no longer stops the events of
  the other listeners.

## [6.3.0] — 2026-11-20

Full changelog available at https://docs.purchasely.com/changelog/63-subscription-status-listener.

### Added

- `Purchasely.addUserSubscriptionStatusListener(callback)` and
  `removeUserSubscriptionStatusListener(subscription)`. The callback gets
  `{ isActive, reason, subscription }`: `reason` is `'PURCHASED'`,
  `'RESTORED'`, `'EXPIRED'`, `'WEB_REDEEMED'` or `null` (a status call), and
  `subscription` has the shape of `userSubscriptions()` or is `null`. Several
  listeners are allowed. A listener added later gets the last status once. The
  last removal unregisters the native listener.
- `presentation.exposed()` on a preloaded presentation: tells Purchasely the
  user reached the moment a `DEACTIVATED` presentation (a campaign NONE arm)
  would have shown. It sends `EXPERIMENT_EXPOSED`.
- `EXPERIMENT_ASSIGNED` and `EXPERIMENT_EXPOSED` events, with the
  `experiment_id` and `experiment_variant_id` properties.
- `PLYDataProcessingPurpose.SUPPORT_INVESTIGATION` (`'support-investigation'`)
  for `revokeDataProcessingConsent`. `ALL_NON_ESSENTIALS` includes it on iOS
  and Android.

### Changed

- Android: `restoreAllProducts` and `silentRestoreAllProducts` now reject with a `BillingUnavailable` error when Google Play billing is unavailable (no Google account, old Play services). 6.2.0 resolved `false`. This comes from the native Android 6.3.0 (#1938). Add a `try/catch` (or `.catch`) before you upgrade.
- `addPurchasedListener`, `removePurchasedListener`, `listenToPurchases` and
  `stopListeningToPurchases` are deprecated. Use
  `addUserSubscriptionStatusListener`. Their behavior does not change.
- `display()` on a `DEACTIVATED` or `CLIENT` presentation resolves once with an
  empty outcome and sends no `onPresented`. On iOS the bridge no longer
  invents `onPresented` for it.
- An inline view on a loaded `DEACTIVATED` presentation shows nothing and does
  not fetch another screen on iOS.
- Native SDKs: iOS 6.3.0 and Android 6.3.0. Bridge version 6.3.0.
- The iOS SDK comes from Swift Package Manager, not from the `Purchasely` pod
  of CocoaPods trunk. `pod install` adds the SDK to the `react-native-purchasely`
  pod. You change nothing in your Podfile or Xcode project.
- CocoaPods 1.13 or later is required. An older version stops `pod install`
  with an error that says so.
- `pod install` adds one build phase, `[react-native-purchasely] Embed
  Purchasely.framework`, to each app target of your Xcode project. It embeds
  the framework in the app.
- CocoaPods apps: if your Podfile has `pod 'Purchasely'`, or your project adds
  the `Purchasely-iOS` package, remove it.
- React Native 0.88 SwiftPM support (preview): `react-native-purchasely`
  declares a Swift package, and it adds the iOS SDK from the same release zip
  as for CocoaPods apps. Do not add the `Purchasely-iOS` package, and do not
  keep `pod 'Purchasely'`.
- The Purchasely iOS SDK is now linked by the bridge pod through SPM. If your
  own native app code imports `Purchasely`, it no longer gets the module from a
  `Purchasely` pod.
- Linkages: CI tests static libraries and `use_frameworks! :linkage => :static`.
  `use_frameworks!` with dynamic linkage builds and launches only when React
  Native builds from source (`RCT_USE_PREBUILT_RNCORE=0`), the same as before
  this release. With the React Native prebuilt core, every pod that links
  React-Core fails to link.
- Each `PLYPresentationRequest.preload()` call now assigns a new `requestId`.
  `display()` after `preload()` sends the same request id. `close()` and
  `back()` target the latest `preload()` or `display()`. A mounted
  `PLYPresentationView` keeps the `requestId` it was mounted with, including
  `null`: remount it (change its React `key`) to show a newer `preload()`.

### Fixed

- iOS: closing an inline `PLYPresentationView` mounted with a preloaded
  `presentation` or a `placementId` removes the paywall and delivers
  `onPresentationClosed` once.
- Android: an embedded `<PLYPresentationView>` that unmounts right after it
  mounts (for example, when its screen is popped or replaced) no longer
  crashes the app with
  `IllegalArgumentException: No view found for id … for fragment
  PurchaselyFragment`.
- Android: an embedded `<PLYPresentationView>` inside a React Native `<Modal>`,
  or on a screen that leaves the window before the paywall is created, no
  longer crashes with the same exception. The paywall is now a plain child view
  of the React Native view, with no Fragment.
- Android: a configuration change that the Activity handles (rotation, dark
  mode, split screen) no longer closes an embedded `<PLYPresentationView>` with
  `CANCELLED` while the paywall stays on screen. Its later outcome, for example
  a purchase, now reaches the app. The paywall keeps the theme and the layout
  of its first render until the next mount.
- Android: an inline `PLYPresentationView` no longer shows the app default
  screen (`ply_default`) after the same `request` is preloaded again. An old
  view unmount or an old dismiss can no longer delete the entry of a newer
  `preload()`. An inline view with no preloaded entry and no placement or
  screen now shows nothing.
- iOS: when the SDK requests the close of an embedded `<PLYPresentationView>`
  that shows a preloaded `request` or `presentation`, the bridge now removes the
  native paywall from the view, and the app still
  receives `onPresentationClosed`. The React Native view keeps its size until
  the app unmounts it: unmount it in `onPresentationClosed`. This also prepares
  the next iOS SDK, which sends the outcome only after the paywall leaves its
  parent.

## [6.0.0] — 2026-07-21

First stable release of Purchasely 6 for React Native. Native SDKs: iOS pod
`Purchasely` **6.0.0**, Android `io.purchasely:*` **6.0.1**.

### Changed (breaking)

- Public model types renamed to the `PLY*` prefix for cross-SDK parity with
  Flutter: `PurchaselyPlan`→`PLYPlan`, `PurchaselyProduct`→`PLYProduct`,
  `PurchaselyOffer`→`PLYPromoOffer`, `PurchaselySubscription`→`PLYSubscription`,
  `PurchaselySubscriptionOffer`→`PLYSubscriptionOffer`, `PurchaselyEvent*`→
  `PLYEvent*`, `PurchaselyEventsNames`→`PLYEventName`, `PurchaselyUserAttribute`
  →`PLYUserAttribute`, `PurchaselyPromotionalOfferSignature`→
  `PLYPromotionalOfferSignature`, `DynamicOffering`→`PLYDynamicOffering`. The
  `Purchasely` class and `PurchaselyBuilder` keep their names. The dead legacy
  `PurchaselyPresentation` type was removed (use the v6 `PLYPresentation`).
- `<PLYPresentationView>`'s `onPresentationClosed` now receives the full
  5-field `PLYPresentationOutcome` (`{ presentation, purchaseResult, plan,
  closeReason, error }`), routed per-view/per-request by event instead of a
  single global native promise. **`PLYPresentationViewResult`** (the previous
  `{ result, plan }` shape, typed since rc.2) **is removed**.

### Added

- `PLYPlan` offer-phase fields (`hasOfferPrice`, `offerPrice`, `offerAmount`,
  `offerDuration`, `offerPeriod`) and `basePlanId`, emitted under identical keys
  on iOS and Android.
- `PLYPromoOffer.publicId`.
- 8 analytics events on `PLYEventName` (`IN_APP_RENEWED`, `PLACEMENT_OPENED`,
  `PURCHASE_FROM_STORE_TAPPED`, `STORE_PRODUCT_FETCH_FAILED`, `WEB_CHECKOUT_*`).
- `userSubscriptionsHistory({ invalidateCache })` cache flag.
- Client-side `timeout` option on `restoreAllProducts` /
  `silentRestoreAllProducts`.
- `Purchasely.builder(...).automaticDeeplinkHandling(bool)` (Android-only).
- iOS `drawer` / `popin` transitions now honour `width` and pixel `height`
  (via a Swift `PLYDimension` shim); Android transitions now honour
  `backgroundColors` and map `inlinePaywall`.
- `getDynamicOfferings()` round-trips `billingPlanType`.

### Changed

- `setUserAttributeWithInt` / `setUserAttributeWithDouble` / `…WithIntArray` /
  `…WithDoubleArray` now call distinct native typed overloads on both
  platforms (previously aliases of the `WithNumber` / `WithNumberArray`
  setters).
- `Purchasely.removeDefaultPresentationDismissHandler()` now also unregisters
  the handler natively (previously only stopped the JS listener, leaving the
  native SDK still invoking it and emitting events with no JS listener left
  to filter them).

### Fixed

- `Purchasely.builder(...).start()`: `allowDeeplink` / `allowCampaigns` /
  `automaticDeeplinkHandling` are now applied atomically as part of the
  native `start()` call itself, closing a race window where an early
  campaign/deeplink could fire before the options were applied.
- iOS embedded `PLYPresentationView`: fixed a double-preload (and duplicate
  `PRESENTATION_VIEWED` event) that could occur depending on React Native's
  prop-application order.
- Embedded `PLYPresentationView`: unmounting a view without dismissing it now
  evicts the preloaded `request` it had consumed natively (iOS/Android
  parity); the same `request` must be re-preloaded before it is reused in a
  new mount.

## [6.0.0-rc.3] — 2026-07-10

### Changed

- Native SDKs bumped to **6.0.0-rc.3** (iOS pod `Purchasely`, Android
  `io.purchasely:*`). The rc.3 header ships the renamed iOS entry points
  (`clientPresentationDisplayed(with:)`, `setDefaultPresentationDismissHandler`),
  so the bridge now calls them directly — the runtime
  `respondsToSelector:` guards and rc.2 fallbacks were removed.
- Android packages and the example app now use Kotlin **2.3.21**, matching the
  metadata version used to publish the rc.3 native Android SDK.
- The iOS bridge now consumes rc.3's `screenId` and `PLYPurchaseResult` APIs
  while preserving the existing JavaScript result ordinals; the pod deployment
  target is **iOS 15.1**, matching React Native 0.86.

### Fixed

- `Purchasely.clientPresentationDisplayed(presentation)` /
  `Purchasely.clientPresentationClosed(presentation)` are **kept** (they had
  been wrongly removed by the v6 migration — the native SDKs keep this API).
  Same JS signature as v5: pass the presentation resolved by
  `request.preload()`. The bridges resolve the loaded native presentation from
  their per-request registry by `screenId` (fallback `placementId`); if none
  matches, a warning is logged and the call is a no-op. On iOS the underlying
  native call was renamed (`clientPresentationOpened` →
  `clientPresentationDisplayed`); Android is unchanged.

## [6.0.0-rc.2] — 2026-07-03

### Added — v6 cross-platform builder API (Flutter parity)

- `Purchasely.apiKey(apiKey)` — Flutter-compatible alias of `Purchasely.builder(apiKey)`.
- `Purchasely.allowDeeplink(allow)` / `Purchasely.allowCampaigns(allow)` — runtime
  toggles. `allowDeeplink` / `allowCampaigns` are also chain modifiers on
  `Purchasely.builder(...)` and, when present, are forwarded to the native
  SDK through a single `applyStartOptions(...)` call.
- `Purchasely.listenToEvents(cb)` / `Purchasely.stopListeningToEvents()` and
  `Purchasely.listenToPurchases(cb)` / `Purchasely.stopListeningToPurchases()` —
  Flutter-compatible aliases of the existing `addEventListener` /
  `removeEventListener` / `addPurchasedListener` / `removePurchasedListener`.
- `Purchasely.setUserAttributeListener(listener)` /
  `Purchasely.clearUserAttributeListener()` — bundle the per-attribute
  set/remove listener registration.
- `setUserAttributeWithInt / setUserAttributeWithDouble` and
  `setUserAttributeWithIntArray / setUserAttributeWithDoubleArray` — Flutter
  parity aliases that delegate to the existing number setters.
- The action interceptor now normalises `info.presentation` against the full
  v6 contract (audience, AB-test, campaign, flow, language, plans, metadata,
  height) so handlers can rely on the same shape as `presentation.preload()`.
- `<PLYPresentationView request={...} />`: the embedded view now accepts a
  preloaded `PLYPresentationRequest`. It reuses the presentation already loaded
  by `request.preload()` (resolved natively by the request's `requestId`)
  instead of loading a second time — aligned with the native iOS/Android and
  Flutter SDKs. `PLYPresentationRequest` exposes a public `requestId` getter for
  this, and `onPresentationClosed` is now typed with `PLYPresentationViewResult`.

### Removed — obsolete v5 surface (Flutter parity)

- `Purchasely.close()` (top-level) — use `request.close()` on a
  `PLYPresentationRequest`.
- `Purchasely.displaySubscriptionCancellationInstruction()` — removed on
  RN to match Flutter v6 (cancellation UX is owned by the OS/App Store).
- Public types: `FetchPresentationParameters`,
  `PresentPresentationParameters`, `PresentPresentationWithIdentifierParameters`,
  `PresentPresentationPlacementParameters`, `PresentProductParameters`,
  `PresentPlanParameters`, `PaywallActionInterceptorResult`, `PLYPaywallInfo`,
  `PresentPresentationResult`, `FetchPresentationResult`.
- iOS `PurchaselyRN` no longer exposes `presentationsLoaded` /
  `setPresentationsLoaded:` / `findPresentationLoadedFor:` — the v6 bridge
  tracks requests by `requestId` only.
- Android `PurchaselyModule` no longer registers a separate
  `presentationsLoaded` list; per-request `PLYPresentationBase.Prepared`
  handles are now tracked via `activeLoadedPresentations` /
  `activePresentationRequests`.

### Native bridges

- iOS / Android `toRNMap` / `presentationToMap` now forward `campaignId` and
  `flowId` so the cross-platform bridge matches Flutter v6.
- iOS `PurchaselyRN` `readyToOpenDeeplink:` is kept as a native alias of
  `allowDeeplink:` (legacy callers). JS v6 users should prefer
  `Purchasely.builder(...).allowDeeplink(true).start()`.

### Testing & CI

- E2E runner now covers T1–T20 (was T1–T13). T14–T20 are the Flutter v6
  parity tests: extended user attribute types, bulk attribute operations,
  increment / decrement, catalog lookup, dynamic offerings, `screen(id)`
  with modal / popin transitions, and the config-setter smoke test.
- `run_e2e.sh` / `run_e2e_ios.sh` and the matching GitHub workflows now
  accept / report T1–T20 (timeout raised to 10 min).
- `e2e-android.yml` and `e2e-ios.yml` now run on `pull_request` (in
  addition to schedule / push / workflow_dispatch), filtered to the files
  that affect each workflow.
- `ci.yml` runs the Purchasely Android native unit tests
  (`:react-native-purchasely:testDebugUnitTest`) after the Android example
  build so every PR validates the Kotlin bridge.
The v6 façade is a chainable, type-safe API that mirrors the v6 Android/iOS
SDKs. It is now the **only** paywall API — the legacy v5 paywall methods have
been removed (see Breaking changes below).

- **`PurchaselyBuilder`** chained start (`apiKey(...).runningMode(...).start()`)
  replacing the multi-argument `Purchasely.start({...})`.
- **`PresentationBuilder`** with `.placement(id)`, `.screen(id)`, `.default()`
  factory methods, callback chain (`onLoaded`, `onPresented`,
  `onCloseRequested`, `onDismissed`), and `.build()` returning a
  `PresentationRequest`.
- **`PresentationRequest`** with `.preload()`, `.display(transition?)`,
  `.close()`, `.back()`. The `display()` Promise resolves at **dismiss**
  (not at trigger) with a 5-field `PresentationOutcome`.
- **`PresentationOutcome`**: `{ presentation, purchaseResult, plan, closeReason,
  error }`. Exclusion rule: `error != null ⇒ closeReason == null`.
- **`interceptAction(kind, handler)`** with typed payloads per action kind
  (`navigate`, `purchase`, `close`, `closeAll`, `openPresentation`,
  `openPlacement`, `webCheckout`, `login`, `restore`, `promoCode`). Handler
  returns `'success' | 'failed' | 'notHandled'`.
- **`removeActionInterceptor(kind)`** / **`removeAllActionInterceptors()`**.
- **5 native presentation events**: `PURCHASELY_PRESENTATION_LOADED`,
  `PURCHASELY_PRESENTATION_PRESENTED`,
  `PURCHASELY_PRESENTATION_CLOSE_REQUESTED`,
  `PURCHASELY_PRESENTATION_DISMISSED`,
  `PURCHASELY_ACTION_INTERCEPTED`.

### Native bridges

- **Android**: v6 presentation and interceptor wiring lives directly in
  `PurchaselyModule.kt` and uses the native v6 builder (`PLYPresentationBase.builder()`).
- **iOS**: v6 presentation and interceptor wiring lives directly in
  `PurchaselyRN.m`. The bridge uses the native v6 builder/interceptor APIs where
  available and still synthesizes missing fields such as `closeReason` until the
  native iOS pipeline exposes them.

### Breaking changes — v5 paywall API removed (v6)

The legacy v5 **paywall** API has been **removed** (not deprecated). The removed
methods no longer exist on the `Purchasely` export and will fail to compile.
Migrate to the v6 builders — see [`MIGRATION-v6.md`](../../MIGRATION-v6.md) for
the full old→new mapping. The Purchasely AI plugin / skills can assist the
migration.

Removed → replacement:

- `Purchasely.start({...})` / `startWithAPIKey(...)` →
  `Purchasely.builder(apiKey).<...>.start()`.
- `fetchPresentation({...})` →
  `Purchasely.presentation.placement(id).build().preload()`.
- `presentPresentationForPlacement({...})` →
  `Purchasely.presentation.placement(id).build().display()`.
- `presentPresentationWithIdentifier({...})` →
  `Purchasely.presentation.screen(id).build().display()`.
- `presentProductWithIdentifier(...)` →
  `Purchasely.presentation.screen(id).contentId(c).build().display()`.
- `presentPlanWithIdentifier(...)` →
  `Purchasely.presentation.screen(id).build().display()`.
- `showPresentation` / `hidePresentation` / `closePresentation` →
  request lifecycle (`request.display()` / `request.close()`).
- `setPaywallActionInterceptorCallback(...)` + `onProcessAction(...)` →
  `Purchasely.interceptAction(kind, handler)` (handler returns
  `'success' | 'failed' | 'notHandled'`).
- `setDefaultPresentationResultCallback(...)` /
  `setDefaultPresentationResultHandler(...)` →
  `request.onDismissed(outcome => ...)`.
- `readyToOpenDeeplink(true)` →
  `Purchasely.builder(apiKey).allowDeeplink(true).start()`.
- `presentSubscriptions()` → **removed** on both iOS and Android; the native v6
  SDKs no longer ship a built-in subscription-list UI. Build your own from
  `userSubscriptions()`.

The default `runningMode` is now `'observer'` (v5 defaulted to full control of
the purchase flow). Pass `.runningMode('full')` to keep the previous behaviour.

**Unchanged**: all CORE methods (user, products, subscription data, attributes,
listeners) and the embedded `PLYPresentationView` component behave exactly as in 5.x.
Client/BYOS presentations keep `clientPresentationDisplayed` /
`clientPresentationClosed`; preload through the v6 `PLYPresentationRequest`
lifecycle, render your own UI, then notify with these two methods.

### iOS TODOs (tracked in the bridge code)

- Wire `closeReason` once the native iOS SDK exposes the dismissal reason.
- Map `screenId` directly when iOS adds a dedicated property (currently
  aliased to `presentation.id`).
- Drop the synthesized `onPresented` once the native callback ships.

## [5.7.3] and earlier

See [git history](https://github.com/Purchasely/Purchasely-ReactNative/commits/main)
for releases prior to v6.
