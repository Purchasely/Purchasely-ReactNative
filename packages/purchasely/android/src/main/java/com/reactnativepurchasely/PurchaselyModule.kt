package com.reactnativepurchasely

import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import com.facebook.react.bridge.*
import com.facebook.react.modules.core.DeviceEventManagerModule.RCTDeviceEventEmitter
import io.purchasely.billing.Store
import io.purchasely.ext.*
import io.purchasely.ext.EventListener
import io.purchasely.ext.presentation.PLYPresentation
import io.purchasely.ext.presentation.PLYPresentationType
import io.purchasely.models.PLYPlan
import io.purchasely.models.PLYProduct
import io.purchasely.models.PLYPresentationPlan
import io.purchasely.models.PLYSubscriptionData
import io.purchasely.models.PLYWebRedemptionResult
import io.purchasely.storage.userData.PLYUserAttributeSource
import io.purchasely.storage.userData.PLYUserAttributeType
import io.purchasely.views.presentation.PLYThemeMode
import io.purchasely.ext.PLYDataProcessingLegalBasis
import io.purchasely.ext.PLYDataProcessingPurpose
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*
import kotlin.collections.ArrayList
import kotlin.collections.HashMap
// cross-platform bridge (merged into this single module)
import android.app.Activity
import io.purchasely.ext.presentation.PLYCloseReason
import io.purchasely.ext.presentation.PLYPresentationAction
import io.purchasely.ext.presentation.PLYPresentationBase
import io.purchasely.ext.presentation.PLYPresentationOutcome
import io.purchasely.ext.presentation.PLYPurchaseResult
import io.purchasely.ext.presentation.display
import io.purchasely.ext.presentation.preload
import io.purchasely.models.PLYError
import io.purchasely.views.presentation.models.PLYTransition
import io.purchasely.views.presentation.models.PLYTransitionType
import io.purchasely.views.presentation.models.PLYTransitionDimension
import io.purchasely.views.presentation.models.PLYDimensionType
import io.purchasely.internal.presentation.models.Colors
import java.util.concurrent.ConcurrentHashMap

class PurchaselyModule internal constructor(context: ReactApplicationContext) : ReactContextBaseJavaModule(context) {

  private val eventListener: EventListener = object: EventListener {
    override fun onEvent(event: PLYEvent) {
      val map = mapOf(
        Pair("name", event.name),
        Pair("properties", event.properties.toMap())
      )
      sendEvent(reactApplicationContext, "PURCHASELY_EVENTS", Arguments.makeNativeMap(map))
    }
  }

  private val purchaseListener: PurchaseListener = object: PurchaseListener {
    override fun onPurchaseStateChanged(state: State) {
      if(state is State.PurchaseComplete || state is State.RestorationComplete) {
        sendEvent(reactApplicationContext, "PURCHASE_LISTENER", null)
      }
    }
  }

  private val userAttributeListener: UserAttributeListener = object: UserAttributeListener {
    override fun onUserAttributeSet(key: String, type: PLYUserAttributeType, value: Any, source: PLYUserAttributeSource) {
      val params = Arguments.makeNativeMap(mapOf(
        Pair("key", key),
        Pair("type", type.ordinal),
        Pair("value", getUserAttributeValueForRN(value)),
        Pair("source", source.ordinal),
      ))
      sendEvent(reactApplicationContext, "USER_ATTRIBUTE_SET_LISTENER", params)
    }

    override fun onUserAttributeRemoved(key: String, source: PLYUserAttributeSource) {
      val params = Arguments.makeNativeMap(mapOf(
        Pair("key", key),
        Pair("source", source.ordinal)
      ))
      sendEvent(reactApplicationContext, "USER_ATTRIBUTE_REMOVED_LISTENER", params)
    }
  }

  internal val formListener: FormListener = object: FormListener {
    override fun onFormSubmitted(formId: String, values: Map<String, Any>, presentation: PLYPresentation?) {
      val params = Arguments.createMap()
      params.putString("formId", formId)
      params.putMap("values", Arguments.makeNativeMap(values.mapValues { getUserAttributeValueForRN(it.value) }))
      presentation?.let { params.putMap("presentation", it.toRNMap()) }
      sendEvent(reactApplicationContext, "FORM_LISTENER", params)
    }
  }

  /** The first JS listener starts it: the SDK reports a set listener as used. Idempotent. */
  @ReactMethod
  fun startFormListener() {
    Purchasely.formListener = formListener
  }

  /** The last JS listener stops it. */
  @ReactMethod
  fun stopFormListener() {
    if (Purchasely.formListener === formListener) Purchasely.formListener = null
  }

  /** A reload drops the JS listeners without a call to [stopFormListener]. */
  override fun invalidate() {
    stopFormListener()
    super.invalidate()
  }

  /**
   * Bridges [PLYWebRedemptionListener] to the `WEB_REDEMPTION_LISTENER` event.
   *
   * The native SDK calls this on the main thread, once per settled redemption.
   * The sealed result is flattened to the same 5-field shape the iOS bridge
   * emits, so one JS listener drives both platforms. A `Failure` still reports
   * `replay = false` and `context = null`, which keeps the JS shape stable.
   */
  private val bridgeWebRedemptionListener = PLYWebRedemptionListener { result ->
    val params = webRedemptionResultToMap(result)
    sendEvent(reactApplicationContext, "WEB_REDEMPTION_LISTENER", Arguments.makeNativeMap(params))
  }

  /**
   * The one native user subscription status listener. Not the single-slot
   * [Purchasely.purchaseListener]: the SDK keeps a list, and adding this same
   * instance twice has no effect.
   */
  private val userSubscriptionStatusListener = UserSubscriptionStatusListener { status ->
    sendEvent(
      reactApplicationContext,
      "USER_SUBSCRIPTION_STATUS_LISTENER",
      Arguments.makeNativeMap(userSubscriptionStatusToMap(status))
    )
  }

  /** The first JS listener starts it. Idempotent. */
  @ReactMethod
  fun startUserSubscriptionStatusListener() {
    Purchasely.addUserSubscriptionStatusListener(userSubscriptionStatusListener)
  }

  /** The last JS listener stops it. The next start adds it again. */
  @ReactMethod
  fun stopUserSubscriptionStatusListener() {
    Purchasely.removeUserSubscriptionStatusListener(userSubscriptionStatusListener)
  }

  override fun getName(): String {
    return "Purchasely"
  }

  override fun getConstants(): Map<String, Int> {
    val constants: MutableMap<String, Int> = HashMap()
    constants["logLevelDebug"] = LogLevel.DEBUG.ordinal
    constants["logLevelWarn"] = LogLevel.WARN.ordinal
    constants["logLevelInfo"] = LogLevel.INFO.ordinal
    constants["logLevelError"] = LogLevel.ERROR.ordinal
    @Suppress("DEPRECATION")
    constants["productResultPurchased"] = PLYProductViewResult.PURCHASED.ordinal
    @Suppress("DEPRECATION")
    constants["productResultCancelled"] = PLYProductViewResult.CANCELLED.ordinal
    @Suppress("DEPRECATION")
    constants["productResultRestored"] = PLYProductViewResult.RESTORED.ordinal
    constants["firebaseAppInstanceId"] = Attribute.FIREBASE_APP_INSTANCE_ID.ordinal
    constants["airshipChannelId"] = Attribute.AIRSHIP_CHANNEL_ID.ordinal
    constants["airshipUserId"] = Attribute.AIRSHIP_USER_ID.ordinal
    constants["batchInstallationId"] = Attribute.BATCH_INSTALLATION_ID.ordinal
    constants["adjustId"] = Attribute.ADJUST_ID.ordinal
    constants["appsflyerId"] = Attribute.APPSFLYER_ID.ordinal
    // [ENM-04 / REC-11] oneSignalPlayerId has no Android equivalent (iOS-only,
    // and slated for removal there too) — never added here. externalId/userId
    // exist on both natives and were simply never bridged.
    constants["oneSignalExternalId"] = Attribute.ONESIGNAL_EXTERNAL_ID.ordinal
    constants["oneSignalUserId"] = Attribute.ONESIGNAL_USER_ID.ordinal
    constants["mixpanelDistinctId"] = Attribute.MIXPANEL_DISTINCT_ID.ordinal
    constants["clevertapId"] = Attribute.CLEVER_TAP_ID.ordinal
    constants["sendinblueUserEmail"] = Attribute.SENDINBLUE_USER_EMAIL.ordinal
    constants["iterableUserId"] = Attribute.ITERABLE_USER_ID.ordinal
    constants["iterableUserEmail"] = Attribute.ITERABLE_USER_EMAIL.ordinal
    constants["atInternetIdClient"] = Attribute.AT_INTERNET_ID_CLIENT.ordinal
    constants["amplitudeUserId"] = Attribute.AMPLITUDE_USER_ID.ordinal
    constants["amplitudeDeviceId"] = Attribute.AMPLITUDE_DEVICE_ID.ordinal
    constants["mparticleUserId"] = Attribute.MPARTICLE_USER_ID.ordinal
    constants["customerIoUserId"] = Attribute.CUSTOMERIO_USER_ID.ordinal
    constants["customerIoUserEmail"] = Attribute.CUSTOMERIO_USER_EMAIL.ordinal
    constants["branchUserDeveloperIdentity"] = Attribute.BRANCH_USER_DEVELOPER_IDENTITY.ordinal
    constants["moEngageUniqueId"] = Attribute.MOENGAGE_UNIQUE_ID.ordinal
    constants["batchCustomUserId"] = Attribute.BATCH_CUSTOM_USER_ID.ordinal
    constants["pianoVisitorId"] = Attribute.PIANO_VISITOR_ID.ordinal
    constants["sourceAppStore"] = StoreType.APPLE_APP_STORE.ordinal
    constants["sourcePlayStore"] = StoreType.GOOGLE_PLAY_STORE.ordinal
    constants["sourceHuaweiAppGallery"] = StoreType.HUAWEI_APP_GALLERY.ordinal
    constants["sourceAmazonAppstore"] = StoreType.AMAZON_APP_STORE.ordinal
    constants["sourceStripe"] = StoreType.STRIPE.ordinal
    constants["sourceNone"] = StoreType.NONE.ordinal
    constants["consumable"] = DistributionType.CONSUMABLE.ordinal
    constants["nonConsumable"] = DistributionType.NON_CONSUMABLE.ordinal
    constants["autoRenewingSubscription"] = DistributionType.RENEWING_SUBSCRIPTION.ordinal
    constants["nonRenewingSubscription"] = DistributionType.NON_RENEWING_SUBSCRIPTION.ordinal
    constants["unknown"] = DistributionType.UNKNOWN.ordinal
    constants["runningModeObserver"] = runningModeObserver
    constants["runningModeFull"] = runningModeFull
    constants["presentationTypeNormal"] = PLYPresentationType.NORMAL.ordinal
    constants["presentationTypeFallback"] = PLYPresentationType.FALLBACK.ordinal
    constants["presentationTypeDeactivated"] = PLYPresentationType.DEACTIVATED.ordinal
    constants["presentationTypeClient"] = PLYPresentationType.CLIENT.ordinal
    constants["themeLight"] = PLYThemeMode.LIGHT.ordinal
    constants["themeDark"] = PLYThemeMode.DARK.ordinal
    constants["themeSystem"] = PLYThemeMode.SYSTEM.ordinal
    constants["userAttributeSourcePurchasely"] = PLYUserAttributeSource.PURCHASELY.ordinal
    constants["userAttributeSourceClient"] = PLYUserAttributeSource.CLIENT.ordinal
    constants["userAttributeString"] = PLYUserAttributeType.STRING.ordinal
    constants["userAttributeBoolean"] = PLYUserAttributeType.BOOLEAN.ordinal
    constants["userAttributeInt"] = PLYUserAttributeType.INT.ordinal
    constants["userAttributeFloat"] = PLYUserAttributeType.FLOAT.ordinal
    constants["userAttributeDate"] = PLYUserAttributeType.DATE.ordinal
    constants["userAttributeStringArray"] = PLYUserAttributeType.STRING_ARRAY.ordinal
    constants["userAttributeIntArray"] = PLYUserAttributeType.INT_ARRAY.ordinal
    constants["userAttributeFloatArray"] = PLYUserAttributeType.FLOAT_ARRAY.ordinal
    constants["userAttributeBooleanArray"] = PLYUserAttributeType.BOOLEAN_ARRAY.ordinal
    return constants
  }

  private fun getStoresInstances(stores: List<Any>): List<Store> {
    val result = ArrayList<Store>()
    if (stores.contains("Google")
      && Package.getPackage("io.purchasely.google") != null) {
      try {
        result.add(Class.forName("io.purchasely.google.GoogleStore").newInstance() as Store)
      } catch (e: Exception) {
        Log.e("Purchasely", "Google Store not found :" + e.message, e)
      }
    }
    if (stores.contains("Huawei")
      && Package.getPackage("io.purchasely.huawei") != null) {
      try {
        result.add(Class.forName("io.purchasely.huawei.HuaweiStore").newInstance() as Store)
      } catch (e: Exception) {
        Log.e("Purchasely", e.message, e)
      }
    }
    if (stores.contains("Amazon")
      && Package.getPackage("io.purchasely.amazon") != null) {
      try {
        result.add(Class.forName("io.purchasely.amazon.AmazonStore").newInstance() as Store)
      } catch (e: Exception) {
        Log.e("Purchasely", e.message, e)
      }
    }
    return result.toList()
  }

  @ReactMethod
  fun start(apiKey: String,
            stores: ReadableArray,
            storeKit1: Boolean,
            userId: String?,
            logLevel: Int,
            runningMode: Int,
            bridgeVersion: String,
            startOptions: ReadableMap,
            promise: Promise) {
    val allowDeeplink = if (startOptions.hasKey("allowDeeplink") && !startOptions.isNull("allowDeeplink")) {
      startOptions.getBoolean("allowDeeplink")
    } else null
    val allowCampaigns = if (startOptions.hasKey("allowCampaigns") && !startOptions.isNull("allowCampaigns")) {
      startOptions.getBoolean("allowCampaigns")
    } else null
    val automaticDeeplinkHandling = if (
      startOptions.hasKey("automaticDeeplinkHandling") && !startOptions.isNull("automaticDeeplinkHandling")
    ) {
      startOptions.getBoolean("automaticDeeplinkHandling")
    } else null
    // Three states, and they are not interchangeable:
    //   key absent -> leave the SDK's current setting alone
    //   null       -> clear the proxy, back to api.purchasely.io
    //   string     -> set it
    val proxySpecified = startOptions.hasKey("proxy")
    val proxyApi = if (proxySpecified && !startOptions.isNull("proxy")) {
      startOptions.getString("proxy")
    } else null
    val handlesRedemptionAlert = if (
      startOptions.hasKey("appHandlesRedemptionAlert") && !startOptions.isNull("appHandlesRedemptionAlert")
    ) {
      startOptions.getBoolean("appHandlesRedemptionAlert")
    } else false

    // JS has no UUID type, so the id crosses the bridge as a string and is
    // parsed here. The native builder takes a `UUID?`, which is where the
    // guarantee used to live; a string-typed bridge is the only place left to
    // catch a bad value. Reject it loudly and skip the modifier. The SDK
    // still starts, matching how native treats an unusable proxy url.
    val anonymousUserIdString = if (
      startOptions.hasKey("anonymousUserId") && !startOptions.isNull("anonymousUserId")
    ) {
      startOptions.getString("anonymousUserId")
    } else null
    val parsedAnonymousUserId = parseCanonicalUuid(anonymousUserIdString)
    if (anonymousUserIdString != null && parsedAnonymousUserId == null) {
      Log.e("Purchasely", "`anonymousUserId` must be a canonical UUID string, for example " +
        "\"3f2504e0-4f89-11d3-9a0c-0305e82c3301\". Received \"$anonymousUserIdString\". " +
        "The anonymous user id is not applied.")
    }
    val anonymousUserIdOverride = if (
      startOptions.hasKey("anonymousUserIdOverride") && !startOptions.isNull("anonymousUserIdOverride")
    ) {
      startOptions.getBoolean("anonymousUserIdOverride")
    } else false

    Purchasely.Builder(reactApplicationContext.applicationContext)
      .apiKey(apiKey)
      .stores(getStoresInstances(stores.toArrayList().filterNotNull()))
      .userId(userId)
      .logLevel(LogLevel.values()[logLevel])
      .runningMode(when(runningMode) {
        runningModeFull -> PLYRunningMode.Full
        runningModeObserver -> PLYRunningMode.Observer
        // [RN-W-05] Any unknown/unset value falls back to Observer — aligned
        // with iOS's runningModeFromOrdinal (and the v6/Flutter default).
        // Only an explicit `full` opts into Purchasely owning the flow.
        else -> PLYRunningMode.Observer
      })
      .apply {
        // Applied on the builder chain — before `.build()`/`Purchasely.start()` —
        // so these take effect atomically with configuration, closing the race
        // window a separate post-start call would leave open for an early
        // campaign/deeplink to fire against the wrong default.
        allowDeeplink?.let { this.allowDeeplink(it) }
        allowCampaigns?.let { this.allowCampaigns(it) }
        automaticDeeplinkHandling?.let { this.automaticDeeplinkHandling(it) }
        if (proxySpecified) this.proxy(proxyApi)
        parsedAnonymousUserId?.let { this.anonymousUserId(it, anonymousUserIdOverride) }
        // Registered unconditionally: the native SDK has no runtime setter on
        // purpose, because a redemption can settle during `start()` (a cold
        // start that the link itself triggered, or a token left pending by a
        // previous launch). The bridge emits `WEB_REDEMPTION_LISTENER`, which
        // reaches no one when JS added no listener, so this is
        // behaviour-neutral by default.
        this.webRedemptionListener(handlesRedemptionAlert, bridgeWebRedemptionListener)
      }
      .build()

    Purchasely.eventListener = eventListener

    Purchasely.sdkBridgeVersion = bridgeVersion

    Purchasely.appTechnology = PLYAppTechnology.REACT_NATIVE

    Purchasely.start { error ->
      if(error == null) promise.resolve(true)
      else promise.reject(error)
    }

    Purchasely.purchaseListener = purchaseListener

    Purchasely.userAttributeListener = userAttributeListener

  }

  @ReactMethod
  fun signPromotionalOffer(storeProductId: String, storeOfferId: String, promise: Promise) {
    // iOS-only native capability (StoreKit promotional offer signing) — Android has no
    // equivalent native API. Per product decision (RN-W-01), this resolves as a no-op
    // success instead of permanently rejecting; `null` makes the absent iOS signature
    // explicit to cross-platform callers.
    promise.resolve(null)
  }

  @ReactMethod
  fun signPromotionalOfferWithToken(
    storeProductId: String,
    storeOfferId: String,
    purchaseContextToken: String?,
    promise: Promise
  ) {
    // iOS-only, like signPromotionalOffer: resolves as a no-op success.
    promise.resolve(null)
  }

  @ReactMethod
  fun getAnonymousUserId(promise: Promise) {
    promise.resolve(Purchasely.anonymousUserId)
  }

  @ReactMethod
  fun userLogin(userId: String, promise: Promise) {
    Purchasely.userLogin(userId) { refresh ->
        promise.resolve(refresh)
    }
  }

  // [PAR-30] clearUserAttributes is always sent explicitly by the JS wrapper
  // (which defaults it to true), so no native-side default is needed here.
  @ReactMethod
  fun userLogout(clearUserAttributes: Boolean) {
    Purchasely.userLogout(clearUserAttributes)
  }

  @ReactMethod
  fun setLogLevel(logLevel: Int) {
    Purchasely.logLevel = LogLevel.values()[logLevel]
  }

  @ReactMethod
  fun setLanguage(language: String) {
    Purchasely.language = try {
      Locale(language)
    } catch (e: Exception) {
      Locale.getDefault()
    }
  }

  @ReactMethod
  fun readyToOpenDeeplink(ready: Boolean) {
    allowDeeplink(ready)
  }

  @ReactMethod
  fun allowDeeplink(allow: Boolean) {
    Purchasely.allowDeeplink = allow
  }

  @ReactMethod
  fun allowCampaigns(allow: Boolean) {
    Purchasely.allowCampaigns = allow
  }

  @ReactMethod
  fun setAttribute(attribute: Int, value: String?) {
    if(value == null) return
    Purchasely.setAttribute(Attribute.values()[attribute], value)
  }

  @ReactMethod
  fun setThemeMode(themeMode: Int) {
    Purchasely.setThemeMode(PLYThemeMode.values()[themeMode])
  }

  @ReactMethod
  fun setDefaultPresentationDismissHandler() {
    // Global handler for presentations the app did NOT instantiate itself
    // (campaigns, deeplinks, Promoted In-App Purchases). v6 renamed the native
    // `setDefaultPresentationResultHandler` to `setDefaultPresentationDismissHandler`
    // and now delivers a single rich `PLYPresentationOutcome`. The outcome is
    // forwarded to JS through the dedicated DEFAULT_PRESENTATION_DISMISSED event.
    Purchasely.setDefaultPresentationDismissHandler { outcome ->
      emitDefaultPresentationDismissed(outcome)
    }
  }

  @ReactMethod
  fun removeDefaultPresentationDismissHandler() {
    // The native SDK exposes no unregister API for the global dismiss handler,
    // only `setDefaultPresentationDismissHandler` (which replaces whatever is
    // currently registered) — overwrite it with a no-op so the native listener
    // genuinely stops doing anything, mirroring the Flutter Android plugin.
    Purchasely.setDefaultPresentationDismissHandler { }
  }

  @ReactMethod
  fun synchronize(promise: Promise) {
    // v6 native SDK exposes onSuccess/onError callbacks. Bridge them to the JS
    // promise so callers can `await Purchasely.synchronize()` and catch failures.
    // Fire-and-forget callers (no await) stay source-compatible.
    Purchasely.synchronize(
      onSuccess = { promise.resolve(true) },
      onError = { error ->
        if (error == null) promise.reject("synchronize_error", "Synchronization failed")
        else promise.reject(error)
      }
    )
  }

  @ReactMethod
  fun productWithIdentifier(vendorId: String, promise: Promise) {
    GlobalScope.launch {
      try {
        val product = Purchasely.product(vendorId)
        promise.resolve(Arguments.makeNativeMap(product?.let { transformProductToMap(it) } ?: emptyMap()))
      } catch (e: Exception) {
        promise.reject(e)
      }
    }
  }

  @ReactMethod
  fun planWithIdentifier(vendorId: String, promise: Promise) {
    GlobalScope.launch {
      try {
        val plan = Purchasely.plan(vendorId)
        promise.resolve(Arguments.makeNativeMap(transformPlanToMap(plan)))
      } catch (e: Exception) {
        promise.reject(e)
      }
    }
  }

  @ReactMethod
  fun allProducts(promise: Promise) {
    GlobalScope.launch {
      try {
        val products = Purchasely.allProducts()
        val result = ArrayList<ReadableMap?>()
        for (product in products) {
          result.add(Arguments.makeNativeMap(transformProductToMap(product)))
        }
        promise.resolve(Arguments.makeNativeArray(result))
      } catch (e: Exception) {
        promise.reject(e)
      }
    }
  }

  @ReactMethod
  fun purchaseWithPlanVendorId(planVendorId: String, offerId: String?, contentId: String?, promise: Promise) {
    GlobalScope.launch {
      try {
        val plan = Purchasely.plan(planVendorId)
        val offer = plan?.promoOffers?.firstOrNull { it.vendorId == offerId }
        if(plan != null) {
          Purchasely.purchase(
            activity = reactApplicationContext.currentActivity!!,
            plan = plan,
            offer = offer,
            contentId = contentId,
            onSuccess = {
              promise.resolve(Arguments.makeNativeMap(transformPlanToMap(it)))
            },
            onError = {
              promise.reject(it ?: IllegalStateException("Purchase failed"))
            }
          )
        } else {
          promise.reject(IllegalStateException("plan $planVendorId not found"))
        }
      } catch (e: Exception) {
        promise.reject(e)
      }
    }
  }

  @ReactMethod
  fun restoreAllProducts(promise: Promise) {
    Purchasely.restoreAllProducts(
      onSuccess = {
        promise.resolve(true)
      },
      onError = {
        promise.reject(it ?: IllegalStateException("Restore failed"))
      }
    )
  }

  @ReactMethod
  fun silentRestoreAllProducts(promise: Promise) {
    Purchasely.silentRestoreAllProducts(
      onSuccess = {
        promise.resolve(true)
      },
      onError = {
        promise.reject(it ?: IllegalStateException("Silent Restore failed"))
      }
    )
  }

  private fun legalBasisFromString(basis: String?): PLYDataProcessingLegalBasis {
  return when (basis?.uppercase(Locale.ROOT)) {
    "ESSENTIAL" -> PLYDataProcessingLegalBasis.ESSENTIAL
    else -> PLYDataProcessingLegalBasis.OPTIONAL
  }
}

@ReactMethod
fun emit(name: String, properties: ReadableMap?) {
  Purchasely.emit(name, properties?.toHashMap() ?: emptyMap())
}

@ReactMethod
fun setUserAttributeWithString(key: String, value: String, legalBasis: String?) {
  Purchasely.setUserAttribute(key, value, legalBasisFromString(legalBasis))
}

@ReactMethod
fun setUserAttributeWithNumber(key: String, value: Double, legalBasis: String?) {
  // RN passes every JS number as a Double, but Purchasely.setUserAttribute has no
  // Double overload — only (String, int, …) and (String, float, …). Kotlin does not
  // implicitly narrow Double, so convert to Float explicitly to select the float
  // overload (both overloads return Deferred; they are not suspend functions).
  Purchasely.setUserAttribute(key, value.toFloat(), legalBasisFromString(legalBasis))
}

@ReactMethod
fun setUserAttributeWithInt(key: String, value: Double, legalBasis: String?) {
  Purchasely.setUserAttribute(key, value.toInt(), legalBasisFromString(legalBasis))
}

@ReactMethod
fun setUserAttributeWithDouble(key: String, value: Double, legalBasis: String?) {
  Purchasely.setUserAttribute(key, value.toFloat(), legalBasisFromString(legalBasis))
}

@ReactMethod
fun setUserAttributeWithBoolean(key: String, value: Boolean, legalBasis: String?) {
  Purchasely.setUserAttribute(key, value, legalBasisFromString(legalBasis))
}

@ReactMethod
fun setUserAttributeWithDate(key: String, value: String, legalBasis: String?) {
  val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSX", Locale.getDefault())
  } else {
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.getDefault())
  }
  format.timeZone = TimeZone.getTimeZone("GMT")
  val calendar = Calendar.getInstance()
  try {
    format.parse(value)?.let { calendar.time = it }
    Purchasely.setUserAttribute(key, calendar.time, legalBasisFromString(legalBasis))
  } catch (e: Exception) {
    Log.e("Purchasely", "Cannot save date attribute $key", e)
  }
}

@ReactMethod
fun setUserAttributeWithStringArray(key: String, value: ReadableArray, legalBasis: String?) {
  // v6's Purchasely.setUserAttribute expects java.lang.String[] for string arrays.
  // Keep the conversion client-side (ReadableArray → Array<String>) and pass the
  // result through the suspend bridge via a typed `Array<String>` so the
  // coroutine continuation can resolve the String[] overload correctly.
  val array: Array<String> = value.toArrayList()
    .mapNotNull { it?.toString() }
    .toTypedArray()
  Purchasely.setUserAttribute(key, array, legalBasisFromString(legalBasis))
}

@ReactMethod
fun setUserAttributeWithNumberArray(key: String, value: ReadableArray, legalBasis: String?) {
  // v6's Purchasely.setUserAttribute expects java.lang.Float[] for number arrays.
  val array: Array<Float> = value.toArrayList()
    .mapNotNull { it?.toString()?.toFloatOrNull() }
    .toTypedArray()
  Purchasely.setUserAttribute(key, array, legalBasisFromString(legalBasis))
}

@ReactMethod
fun setUserAttributeWithIntArray(key: String, value: ReadableArray, legalBasis: String?) {
  val array: Array<Int> = value.toArrayList()
    .mapNotNull { it?.toString()?.toDoubleOrNull()?.toInt() }
    .toTypedArray()
  Purchasely.setUserAttribute(key, array, legalBasisFromString(legalBasis))
}

@ReactMethod
fun setUserAttributeWithDoubleArray(key: String, value: ReadableArray, legalBasis: String?) {
  val array: Array<Float> = value.toArrayList()
    .mapNotNull { it?.toString()?.toFloatOrNull() }
    .toTypedArray()
  Purchasely.setUserAttribute(key, array, legalBasisFromString(legalBasis))
}

@ReactMethod
fun setUserAttributeWithBooleanArray(key: String, value: ReadableArray, legalBasis: String?) {
  // v6's Purchasely.setUserAttribute expects java.lang.Boolean[] for boolean arrays.
  val array: Array<Boolean> = value.toArrayList()
    .mapNotNull {
      when (it) {
        is Boolean -> it
        is String -> it.equals("true", ignoreCase = true) || it == "1"
        is Number -> it.toInt() != 0
        else -> null
      }
    }
    .toTypedArray()
  Purchasely.setUserAttribute(key, array, legalBasisFromString(legalBasis))
}

@ReactMethod
fun incrementUserAttribute(key: String, value: Double, legalBasis: String?) {
  Purchasely.incrementUserAttribute(key, value.toInt(), legalBasisFromString(legalBasis))
}

@ReactMethod
fun decrementUserAttribute(key: String, value: Double, legalBasis: String?) {
  Purchasely.decrementUserAttribute(key, value.toInt(), legalBasisFromString(legalBasis))
}

  @ReactMethod
  fun userAttribute(key: String, promise: Promise) {
    val result = getUserAttributeValueForRN(Purchasely.userAttribute(key))
    promise.resolve(result)
  }

  @ReactMethod
  fun userAttributes(promise: Promise) {
    val map = Purchasely.userAttributes()
    promise.resolve(Arguments.makeNativeMap(
      map.mapValues {
        getUserAttributeValueForRN(it.value)
      }
    ))
  }

  private fun getUserAttributeValueForRN(value: Any?): Any? {
    return when (value) {
      is Date -> {
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
          SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSX", Locale.getDefault())
        } else {
          SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.getDefault())
        }
        format.timeZone = TimeZone.getTimeZone("GMT")
        try {
          format.format(value)
        } catch (e: Exception) {
          ""
        }
      }
      // Leaves of the attributes that the SDK gives as JSON, which React Native cannot convert.
      is JsonNull -> null
      is JsonPrimitive -> if (value.isString) value.content else value.booleanOrNull ?: value.doubleOrNull
      is Int -> value.toDouble()
      //awful but to keep same precision so 1.2f = 1.2 double and not 1.20000056
      is Float -> value.toString().toDouble()
      // Array/List attributes (String[], Integer[], Float[], Boolean[], …) must be
      // turned into a React Native WritableArray. A raw Java array handed to
      // promise.resolve() / Arguments.makeNativeMap() throws
      // "Cannot convert argument of type class [Ljava.lang.String;" (Arguments.kt).
      // Normalize each element first so Int/Float land as Double, matching scalars.
      is Array<*> -> Arguments.makeNativeArray(value.map { getUserAttributeValueForRN(it) })
      is List<*> -> Arguments.makeNativeArray(value.map { getUserAttributeValueForRN(it) })
      // `ply_holdout`: promise.resolve() does not accept a raw Map either.
      is Map<*, *> -> Arguments.makeNativeMap(value.entries.associate { it.key.toString() to getUserAttributeValueForRN(it.value) })
      else -> value
    }
  }

  @ReactMethod
  fun clearUserAttribute(key: String) {
    Purchasely.clearUserAttribute(key)
  }

  @ReactMethod
  fun clearUserAttributes() {
    Purchasely.clearUserAttributes()
  }

  @ReactMethod
  fun userSubscriptions(invalidate: Boolean = false, promise: Promise) {
    GlobalScope.launch {
      try {
        val subscriptions = Purchasely.userSubscriptions(invalidate)
        val result = ArrayList<ReadableMap?>()
        for (data in subscriptions) {
          result.add(Arguments.makeNativeMap(subscriptionToMap(data)))
        }
        promise.resolve(Arguments.makeNativeArray(result))
      } catch (e: Exception) {
        promise.reject(e)
      }
    }
  }

  @ReactMethod
  fun userSubscriptionsHistory(invalidateCache: Boolean = false, promise: Promise) {
    GlobalScope.launch {
      try {
        val subscriptions = Purchasely.userSubscriptionsHistory(invalidateCache)
        val result = ArrayList<ReadableMap?>()
        for (data in subscriptions) {
          result.add(Arguments.makeNativeMap(subscriptionToMap(data)))
        }
        promise.resolve(Arguments.makeNativeArray(result))
      } catch (e: Exception) {
        promise.reject(e)
      }
    }
  }

  @ReactMethod
  fun handleDeeplink(deeplink: String?, promise: Promise) {
    if (deeplink == null) {
      promise.reject(IllegalStateException("Deeplink must not be null"))
      return
    }
    val uri = Uri.parse(deeplink)
    promise.resolve(Purchasely.handleDeeplink(uri, reactApplicationContext.currentActivity))
  }

  @ReactMethod
  fun isEligibleForIntroOffer(planVendorId: String, promise: Promise) {
    GlobalScope.launch {
      try {
        val plan = Purchasely.plan(planVendorId)
        if(plan != null) {
          promise.resolve(plan.isEligibleToOffer())
        } else {
          promise.reject(IllegalStateException("plan $planVendorId not found"))
        }
      } catch (e: Exception) {
        promise.reject(e)
      }
    }
  }

  @ReactMethod
  fun isAnonymous(promise: Promise) {
    promise.resolve(Purchasely.isAnonymous())
  }

  @ReactMethod
  fun userDidConsumeSubscriptionContent() {
    Purchasely.userDidConsumeSubscriptionContent()
  }

  private fun sendEvent(reactContext: ReactContext,
                        eventName: String,
                        params: WritableMap?) {
    reactContext
      .getJSModule(RCTDeviceEventEmitter::class.java)
      .emit(eventName, params)
  }

  @ReactMethod
  fun clearBuiltInAttributes() {
    Purchasely.clearBuiltInAttributes()
  }

  // [PAR-07] Reuses getUserAttributeValueForRN (same value shaping as
  // userAttributes/userAttribute) for consistency.
  @ReactMethod
  fun getBuiltInAttributes(promise: Promise) {
    val map = Purchasely.getBuiltInAttributes()
    promise.resolve(Arguments.makeNativeMap(
      map.mapValues { getUserAttributeValueForRN(it.value) }
    ))
  }

  @ReactMethod
  fun getBuiltInAttribute(key: String, promise: Promise) {
    val result = getUserAttributeValueForRN(Purchasely.getBuiltInAttribute(key))
    promise.resolve(result)
  }

  @ReactMethod
  // billingPlanType is Apple-only (iOS 26.4+ commitment) — the Android SDK has no
  // such option, so the arg is accepted for cross-platform bridge parity and ignored.
  fun setDynamicOffering(reference: String, planVendorId: String, offerId: String?, billingPlanType: String?, promise: Promise) {
     Purchasely.setDynamicOffering(reference, planVendorId, offerId) {
       promise.resolve(it)
     }
  }

  @ReactMethod
  fun getDynamicOfferings(promise: Promise) {
    Purchasely.getDynamicOfferings { offerings ->
      val result = ArrayList<ReadableMap?>()
      for (offering in offerings) {
        val map = mutableMapOf<String, String>()
        map["reference"] = offering.reference
        map["planVendorId"] = offering.planId
        if (offering.offerId != null) map["offerVendorId"] = offering.offerId!!
        // billingPlanType is Apple-only (iOS 26.4+ commitment) — Android's native
        // PLYDynamicOffering carries no such field, so this is always "unspecified"
        // here. Kept for cross-platform bridge parity (RN's PLYBillingPlanType is
        // a required field on every offering), matching the ignored `billingPlanType`
        // argument on setDynamicOffering above.
        map["billingPlanType"] = "unspecified"
        result.add(Arguments.makeNativeMap(map.toMap()))
      }
      promise.resolve(Arguments.makeNativeArray(result))
    }
  }

  @ReactMethod
  fun removeDynamicOffering(reference: String) {
    Purchasely.removeDynamicOffering(reference)
  }

  @ReactMethod
  fun clearDynamicOfferings() {
    Purchasely.clearDynamicOfferings()
  }

  @ReactMethod
  fun revokeDataProcessingConsent(purposes: ReadableArray) {
    // Native replaces the stored set, so an empty set grants every purpose back.
    Purchasely.revokeDataProcessingConsent(mapPurposesFromReadableArray(purposes))
  }

  @ReactMethod
  fun setDebugMode(enabled: Boolean) {
    Purchasely.debugMode = enabled
  }

  // [FLT-W-02 comment / PAR-19] Explicit, cross-platform "close everything"
  // entry point — distinct from request.close() (per-request on iOS, but
  // dismisses every displayed presentation on Android too, since the native
  // SDK does not yet expose a per-request close here either).
  @ReactMethod
  fun closeAllScreens() {
    Purchasely.closeAllScreens()
  }

  // region presentation — cross-platform bridge methods
  // See: the cross-platform bridge contract
  //
  // The bridge logic lives directly in this single native module. Lifecycle
  // events are emitted over the existing RCTDeviceEventEmitter using the
  // PURCHASELY_PRESENTATION_* event names. State + constants are in the companion object.

  /** preload entry point. JS calls this with a requestId + builder payload. */
  @ReactMethod
  fun preloadPresentation(requestId: String, payload: ReadableMap?, promise: Promise) {
    try {
      val prepared = buildPreparedPresentation(payload)
      activePresentationRequests[requestId] = prepared
      wirePresentationCallbacks(requestId, prepared)

      prepared.preload { loaded, error ->
        val map = Arguments.createMap()
        map.putString("requestId", requestId)
        loaded?.let {
          activeLoadedPresentations[requestId] = it
          map.putMap("presentation", it.toRNMap())
        }
        error?.let { map.putMap("error", it.toRNMap()) }
        sendEvent(reactApplicationContext, EVENT_PRESENTATION_LOADED, map)
      }
      promise.resolve(true)
    } catch (e: Throwable) {
      promise.reject("preload_failure", e.message, e)
    }
  }

  /**
   * display entry point. JS calls this with a requestId + builder payload
   * (+ optional transition).
   */
  @ReactMethod
  fun displayPresentation(
    requestId: String,
    payload: ReadableMap?,
    transition: ReadableMap?,
    promise: Promise
  ) {
    try {
      val activity: Activity = reactApplicationContext.currentActivity
        ?: throw IllegalStateException("No current activity to host the presentation")

      val prepared = activePresentationRequests[requestId] ?: buildPreparedPresentation(payload).also {
        activePresentationRequests[requestId] = it
        wirePresentationCallbacks(requestId, it)
      }

      val plyTransition: PLYTransition? = transition?.let { tm ->
        if (!tm.hasKey("type") || tm.isNull("type")) {
          null
        } else {
          val type = when (tm.getString("type")) {
            "fullScreen" -> PLYTransitionType.FULLSCREEN
            "push" -> PLYTransitionType.PUSH
            "modal" -> PLYTransitionType.MODAL
            "drawer" -> PLYTransitionType.DRAWER
            "popin" -> PLYTransitionType.POPIN
            // PLYTransitionType.INLINE_PAYWALL exists natively (PLYTransition.kt) and
            // is forwarded as the `x-display-mode-override` request header like any
            // other transition type; the flow's fragment picker (PLYFlowParentFragment)
            // has no dedicated inline-paywall case and falls back to the same basic
            // fragment used for FULLSCREEN, so this never renders differently from
            // FULLSCREEN today but does thread the caller's intent to the backend.
            "inlinePaywall" -> PLYTransitionType.INLINE_PAYWALL
            else -> PLYTransitionType.FULLSCREEN
          }
          // v6: width/height are typed dimensions ({ type: 'pixel'|'percentage',
          // value }), mirroring the native PLYTransitionDimension. The legacy
          // `heightPercentage` field was removed from the cross-platform API.
          fun readDimension(key: String): PLYTransitionDimension? {
            if (!tm.hasKey(key) || tm.isNull(key)) return null
            val dim = tm.getMap(key) ?: return null
            val dimType = when (dim.getString("type")) {
              "pixel" -> PLYDimensionType.PIXEL
              else -> PLYDimensionType.PERCENTAGE
            }
            val value =
              if (dim.hasKey("value") && !dim.isNull("value")) {
                dim.getDouble("value").toFloat()
              } else {
                0f
              }
            return PLYTransitionDimension(type = dimType, value = value)
          }
          val width = readDimension("width")
          val height = readDimension("height")
          val dismissible =
            if (tm.hasKey("dismissible") && !tm.isNull("dismissible")) {
              tm.getBoolean("dismissible")
            } else {
              true
            }
          // { light?, dark? } hex color strings, same shape the iOS bridge reads —
          // native Colors stores them as raw strings (resolved to a UIColor/@ColorInt
          // downstream), so no parsing is needed here.
          val backgroundColors: Colors? =
            if (!tm.hasKey("backgroundColors") || tm.isNull("backgroundColors")) {
              null
            } else {
              tm.getMap("backgroundColors")?.let { colorsMap ->
                val light = if (colorsMap.hasKey("light") && !colorsMap.isNull("light")) {
                  colorsMap.getString("light")
                } else {
                  null
                }
                val dark = if (colorsMap.hasKey("dark") && !colorsMap.isNull("dark")) {
                  colorsMap.getString("dark")
                } else {
                  null
                }
                if (light != null || dark != null) Colors(dark = dark, light = light) else null
              }
            }
          PLYTransition(
            type = type,
            width = width,
            height = height,
            backgroundColors = backgroundColors,
            dismissible = dismissible
          )
        }
      }

      // This `callback` — not the `onDismissed` wired by `wirePresentationCallbacks`
      // above — is what actually emits the event: `Prepared.display(callback:)`
      // (PLYPresentationDsl.kt) overwrites `prepared.onDismissed` with this
      // parameter before displaying. Passing the same `emitPresentationDismissed`
      // call here keeps the outcome identical either way; `onPresented` /
      // `onCloseRequested` (also wired above) are untouched by this overload and
      // still fire normally.
      prepared.display(
        context = activity,
        transition = plyTransition,
        presentation = { loaded -> activeLoadedPresentations[requestId] = loaded },
        callback = { outcome -> emitPresentationDismissed(reactApplicationContext, requestId, outcome) }
      )

      promise.resolve(true)
    } catch (e: Throwable) {
      // Reject only — the JS `.catch` on displayPresentation synthesizes the dismissed
      // outcome (onPresented(null, error) + onDismissed), mirroring the iOS
      // error path. Emitting a DISMISSED event here too would invoke the
      // user-supplied onDismissed callback twice.
      activePresentationRequests.remove(requestId)
      promise.reject("display_failure", e.message, e)
    }
  }

  @ReactMethod
  fun closePresentation(requestId: String) {
    // Defensive: an embedded PLYPresentationView with no flow listener re-reads
    // its own onCloseRequested on a native SelfClose (PLYPresentationView.close()),
    // so leaving it wired here could re-emit CLOSE_REQUESTED for what is actually
    // this JS-programmatic close. A full-screen close never takes that path
    // (ActionsOrchestrator's CloseAll bypasses it entirely), but clearing both
    // tracked handles costs nothing and closes the embedded-view gap.
    activePresentationRequests[requestId]?.onCloseRequested = null
    activeLoadedPresentations[requestId]?.onCloseRequested = null
    activePresentationRequests.remove(requestId)
    activeLoadedPresentations.remove(requestId)
    // The SDK does not yet expose a per-request close, so this dismisses
    // *every* displayed presentation, not just `requestId`. Warn the host when
    // other requests are still active so tearing down a stacked presentation is
    // not a silent surprise.
    if (activePresentationRequests.isNotEmpty()) {
      PLYLogger.w(
        "[Purchasely] close($requestId) dismisses ALL displayed presentations " +
          "(per-request close is not yet supported by the native SDK); " +
          "${activePresentationRequests.size} other active request(s) will also be closed."
      )
    }
    Purchasely.closeAllScreens()
  }

  @ReactMethod
  fun goBackToPreviousScreen(requestId: String) {
    val loaded = activeLoadedPresentations[requestId]
    if (loaded == null) {
      PLYLogger.w("[Purchasely] back($requestId) ignored: presentation is not loaded")
      return
    }
    loaded.back()
  }

  /**
   * Native `exposed()` on the presentation kept from `preloadPresentation`.
   * A requestId with no loaded presentation rejects with an argument error.
   */
  @ReactMethod
  fun exposedPresentation(requestId: String?, promise: Promise) {
    val loaded = requestId?.let { activeLoadedPresentations[it] }
    if (loaded == null) {
      promise.reject("ARG_INVALID", "exposed: no loaded presentation for this requestId, pass a presentation returned by preload()")
      return
    }
    loaded.exposed()
    promise.resolve(true)
  }

  /**
   * Resolve a loaded native presentation from the identifiers JS sends
   * (`screenId`, with `placementId` as fallback). A v6 presentation cannot be
   * rebuilt from a JS map, so the instance is looked up in the per-request
   * registry populated by preload/display.
   */
  private fun loadedClientPresentation(presentationMap: ReadableMap?): PLYPresentation? {
    if (presentationMap == null) {
      PLYLogger.e("presentation cannot be null")
      return null
    }
    val screenId = presentationMap.getString("screenId") ?: presentationMap.getString("id")
    val placementId = presentationMap.getString("placementId")
    return activeLoadedPresentations.values.firstOrNull {
      screenId != null && it.screenId == screenId
    } ?: activeLoadedPresentations.values.firstOrNull {
      screenId == null && placementId != null && it.placementId == placementId
    }
  }

  @ReactMethod
  fun clientPresentationDisplayed(presentationMap: ReadableMap?) {
    val presentation = loadedClientPresentation(presentationMap)
    if (presentation == null) {
      PLYLogger.w(
        "[Purchasely] clientPresentationDisplayed: no loaded presentation matches " +
          "$presentationMap — preload it first with Purchasely.presentation…build().preload()"
      )
      return
    }
    Purchasely.clientPresentationDisplayed(presentation)
  }

  @ReactMethod
  fun clientPresentationClosed(presentationMap: ReadableMap?) {
    val presentation = loadedClientPresentation(presentationMap)
    if (presentation == null) {
      PLYLogger.w(
        "[Purchasely] clientPresentationClosed: no loaded presentation matches " +
          "$presentationMap — preload it first with Purchasely.presentation…build().preload()"
      )
      return
    }
    Purchasely.clientPresentationClosed(presentation)
  }

  /** Renders the Custom Screen steps of flows with the React component [componentName]. */
  @ReactMethod
  fun setCustomScreenProvider(componentName: String, promise: Promise) {
    if (componentName.isBlank()) {
      promise.reject("ARG_INVALID", "setCustomScreenProvider: componentName cannot be blank")
      return
    }
    val provider = object : PLYCustomScreenProvider {
      override fun onCustomScreenRequested(presentation: PLYPresentation): PLYCustomScreen {
        val customScreenId = "ply_cs_${UUID.randomUUID()}"
        customScreenPresentations[customScreenId] = presentation
        val props = presentation.toRNMap().apply { putString("customScreenId", customScreenId) }
        return PLYCustomScreen.Fragment(
          PurchaselyCustomScreenFragment.newInstance(componentName, customScreenId, Arguments.toBundle(props) ?: Bundle())
        )
      }
    }
    // The flow reads the provider on the main thread.
    UiThreadUtil.runOnUiThread {
      Purchasely.setCustomScreenProvider(provider)
      promise.resolve(null)
    }
  }

  @ReactMethod
  fun removeCustomScreenProvider() {
    UiThreadUtil.runOnUiThread { Purchasely.setCustomScreenProvider(null) }
  }

  private fun customScreen(customScreenId: String, call: String): PLYPresentation? {
    val presentation = customScreenPresentations[customScreenId]
    if (presentation == null) PLYLogger.w("[Purchasely] $call ignored: no Custom Screen $customScreenId")
    return presentation
  }

  @ReactMethod
  fun executeConnection(customScreenId: String, connectionId: String?) {
    val presentation = customScreen(customScreenId, "executeConnection") ?: return
    val connection = connectionId?.let { id -> presentation.connections.firstOrNull { it.id == id } }
    if (connectionId != null && connection == null) {
      PLYLogger.w("[Purchasely] executeConnection ignored: no connection $connectionId on ${presentation.screenId}")
      return
    }
    UiThreadUtil.runOnUiThread { presentation.execute(connection) }
  }

  @ReactMethod
  fun customScreenBack(customScreenId: String) {
    val presentation = customScreen(customScreenId, "customScreenBack") ?: return
    UiThreadUtil.runOnUiThread { presentation.back() }
  }

  @ReactMethod
  fun customScreenClose(customScreenId: String) {
    val presentation = customScreen(customScreenId, "customScreenClose") ?: return
    UiThreadUtil.runOnUiThread { presentation.close() }
  }

  /** Register an interceptor for a given action kind. */
  @ReactMethod
  fun registerActionInterceptor(kind: String) {
    val actionType: Class<out PLYPresentationAction> = when (kind) {
      "close" -> PLYPresentationAction.Close::class.java
      "closeAll" -> PLYPresentationAction.CloseAll::class.java
      "login" -> PLYPresentationAction.Login::class.java
      "navigate" -> PLYPresentationAction.Navigate::class.java
      "purchase" -> PLYPresentationAction.Purchase::class.java
      "restore" -> PLYPresentationAction.Restore::class.java
      "openPresentation" -> PLYPresentationAction.OpenPresentation::class.java
      "openPlacement" -> PLYPresentationAction.OpenPlacement::class.java
      "promoCode" -> PLYPresentationAction.PromoCode::class.java
      "webCheckout" -> PLYPresentationAction.WebCheckout::class.java
      else -> {
        PLYLogger.w("[Purchasely] unknown interceptor kind: $kind")
        return
      }
    }

    Purchasely.interceptAction(actionType) { info, action, complete ->
      val callbackId = UUID.randomUUID().toString()
      val deferred = CompletableDeferred<PLYInterceptResult>()
      pendingActionInterceptors[callbackId] = deferred

      val payload = Arguments.createMap()
      payload.putString("requestId", "")
      payload.putString("callbackId", callbackId)
      payload.putString("kind", kind)
      payload.putMap("info", info.toRNMap())
      payload.putMap("payload", action.toRNPayload())
      sendEvent(reactApplicationContext, EVENT_ACTION_INTERCEPTED, payload)

      CoroutineScope(Dispatchers.Main).launch {
        // Bound the suspension: `withTimeoutOrNull` returns null if JS never
        // calls back within INTERCEPTOR_TIMEOUT_MS, and `runCatching` guards
        // against the deferred being cancelled. In every case we default to
        // NOT_HANDLED and drop the pending entry so neither the SDK action nor
        // the `complete` lambda is held alive forever.
        val result = runCatching {
          withTimeoutOrNull(INTERCEPTOR_TIMEOUT_MS) { deferred.await() }
        }.getOrNull() ?: PLYInterceptResult.NOT_HANDLED
        pendingActionInterceptors.remove(callbackId)
        complete(result)
      }
    }
  }

  @ReactMethod
  fun unregisterActionInterceptor(kind: String) {
    val actionType: Class<out PLYPresentationAction>? = when (kind) {
      "close" -> PLYPresentationAction.Close::class.java
      "closeAll" -> PLYPresentationAction.CloseAll::class.java
      "login" -> PLYPresentationAction.Login::class.java
      "navigate" -> PLYPresentationAction.Navigate::class.java
      "purchase" -> PLYPresentationAction.Purchase::class.java
      "restore" -> PLYPresentationAction.Restore::class.java
      "openPresentation" -> PLYPresentationAction.OpenPresentation::class.java
      "openPlacement" -> PLYPresentationAction.OpenPlacement::class.java
      "promoCode" -> PLYPresentationAction.PromoCode::class.java
      "webCheckout" -> PLYPresentationAction.WebCheckout::class.java
      else -> null
    }
    if (actionType == null) {
      PLYLogger.w("[Purchasely] unknown interceptor kind: $kind")
      return
    }
    runCatching {
      Purchasely.removeActionInterceptor(actionType)
    }.onFailure {
      PLYLogger.w("[Purchasely] removeActionInterceptor($kind) failed: ${it.message}")
    }
  }

  @ReactMethod
  fun completeActionInterceptor(callbackId: String, result: String) {
    val deferred = pendingActionInterceptors.remove(callbackId) ?: return
    deferred.complete(
      when (result) {
        "success" -> PLYInterceptResult.SUCCESS
        "failed" -> PLYInterceptResult.FAILED
        else -> PLYInterceptResult.NOT_HANDLED
      }
    )
  }

  // --- presentation private helpers ---

  /**
   * Build a [PLYPresentationBase.Prepared] from the JS payload.
   *
   * The JS `isDefault` flag (set by `PresentationBuilder.default()`) is
   * intentionally **not** read here: a `default()` request carries no
   * `placementId` and no `presentationId`, and the native SDK resolves the
   * default presentation (`ply_default`) precisely from that absence —
   * `PLYPresentationManager.getPresentation` routes a request with both ids
   * null to `apiService.getPresentation(null)`, which substitutes
   * `"ply_default"`. An empty builder is therefore the Android equivalent of
   * iOS `fetchPresentationWith:nil`, so no `isDefault` branch is required.
   */
  private fun buildPreparedPresentation(payload: ReadableMap?): PLYPresentationBase.Prepared {
    val builder = PLYPresentationBase.builder()
    payload?.let { p ->
      if (p.hasKey("placementId") && !p.isNull("placementId")) {
        builder.placementId(p.getString("placementId")!!)
      }
      if (p.hasKey("presentationId") && !p.isNull("presentationId")) {
        // The JS `screenId` is forwarded as the legacy native key `presentationId`.
        builder.screenId(p.getString("presentationId")!!)
      }
      if (p.hasKey("contentId") && !p.isNull("contentId")) {
        builder.contentId(p.getString("contentId"))
      }
      if (p.hasKey("displayCloseButton") && !p.isNull("displayCloseButton")) {
        builder.displayCloseButton(p.getBoolean("displayCloseButton"))
      }
      if (p.hasKey("displayBackButton") && !p.isNull("displayBackButton")) {
        builder.displayBackButton(p.getBoolean("displayBackButton"))
      }
      if (p.hasKey("backgroundColor") && !p.isNull("backgroundColor")) {
        runCatching {
          val color = android.graphics.Color.parseColor(p.getString("backgroundColor"))
          builder.backgroundColor(color)
        }.onFailure {
          PLYLogger.w("[Purchasely] invalid backgroundColor: ${p.getString("backgroundColor")}")
        }
      }
      if (p.hasKey("progressColor") && !p.isNull("progressColor")) {
        runCatching {
          val color = android.graphics.Color.parseColor(p.getString("progressColor"))
          builder.progressColor(color)
        }.onFailure {
          PLYLogger.w("[Purchasely] invalid progressColor: ${p.getString("progressColor")}")
        }
      }
    }
    return builder.build()
  }

  private fun wirePresentationCallbacks(requestId: String, prepared: PLYPresentationBase.Prepared) {
    prepared.onPresented = { presentation, error ->
      val payload = Arguments.createMap()
      payload.putString("requestId", requestId)
      presentation?.let { payload.putMap("presentation", it.toRNMap()) }
      error?.let { payload.putMap("error", it.toRNMap()) }
      sendEvent(reactApplicationContext, EVENT_PRESENTATION_PRESENTED, payload)
    }
    prepared.onCloseRequested = {
      val payload = Arguments.createMap()
      payload.putString("requestId", requestId)
      sendEvent(reactApplicationContext, EVENT_PRESENTATION_CLOSE_REQUESTED, payload)
    }
    prepared.onDismissed = { outcome: PLYPresentationOutcome ->
      emitPresentationDismissed(reactApplicationContext, requestId, outcome)
    }
  }

  /**
   * Emit the rich outcome of a presentation the app did NOT instantiate itself
   * (campaign, deeplink, Promoted In-App Purchase) to the global
   * `setDefaultPresentationDismissHandler` JS callback. Same payload shape as
   * [emitPresentationDismissed] but without a `requestId` — the SDK, not the
   * app, owns these presentations. The `presentation` field is always populated
   * so JS can identify which campaign/deeplink screen closed.
   */
  private fun emitDefaultPresentationDismissed(outcome: PLYPresentationOutcome) {
    val payload = Arguments.createMap()
    outcome.presentation?.let { payload.putMap("presentation", it.toRNMap()) }
    outcome.purchaseResult?.let { payload.putInt("purchaseResult", it.toRNOrdinal()) }
    outcome.plan?.let {
      payload.putMap("plan", Arguments.makeNativeMap(
        transformPlanToMap(it).toMutableMap()
      ))
    }
    outcome.closeReason?.let { payload.putString("closeReason", it.toRNString()) }
    outcome.error?.let { payload.putMap("error", it.toRNMap()) }
    sendEvent(reactApplicationContext, EVENT_DEFAULT_PRESENTATION_DISMISSED, payload)
  }

  private fun PLYInterceptorInfo.toRNMap(): WritableMap {
    val map = Arguments.createMap()
    contentId?.let { map.putString("contentId", it) }
    presentation?.let { map.putMap("presentation", it.toRNMap()) }
    return map
  }

  private fun PLYPresentationAction.toRNPayload(): WritableMap {
    val payload = Arguments.createMap()
    when (this) {
      is PLYPresentationAction.Navigate -> {
        payload.putString("url", url.toString())
        title?.let { payload.putString("title", it) }
      }
      is PLYPresentationAction.Purchase -> {
        payload.putMap(
          "plan",
          Arguments.makeNativeMap(
            transformPlanToMap(plan).toMutableMap()
          )
        )
        offer?.let {
          val offerMap = Arguments.createMap()
          it.vendorId?.let { v -> offerMap.putString("vendorId", v) }
          it.storeOfferId?.let { v -> offerMap.putString("storeOfferId", v) }
          it.publicId?.let { v -> offerMap.putString("publicId", v) }
          payload.putMap("offer", offerMap)
        }
        subscriptionOffer?.let { so ->
          val soMap = Arguments.createMap()
          soMap.putString("subscriptionId", so.subscriptionId)
          so.basePlanId?.let { soMap.putString("basePlanId", it) }
          so.offerToken?.let { soMap.putString("offerToken", it) }
          so.offerId?.let { soMap.putString("offerId", it) }
          payload.putMap("subscriptionOffer", soMap)
        }
      }
      is PLYPresentationAction.Close -> {
        payload.putString("closeReason", closeReason.toRNString())
      }
      is PLYPresentationAction.CloseAll -> {
        payload.putString("closeReason", closeReason.toRNString())
      }
      is PLYPresentationAction.OpenPresentation -> {
        payload.putString("presentationId", presentationId)
      }
      is PLYPresentationAction.OpenPlacement -> {
        payload.putString("placementId", placementId)
      }
      is PLYPresentationAction.WebCheckout -> {
        payload.putString("url", url.toString())
        payload.putString("clientReferenceId", clientReferenceId)
        payload.putString("queryParameterKey", queryParameterKey)
        payload.putString(
          "webCheckoutProvider",
          webCheckoutProvider.name.lowercase()
        )
      }
      else -> {
        // login, restore, promoCode → no extra payload.
      }
    }
    return payload
  }

  // endregion

  // [REC-15 / ENM-12] RN's own wire strings are kebab-case singular (e.g.
  // "third-party-integration"), while the other Purchasely SDKs use
  // SCREAMING_SNAKE_CASE plural (e.g. "THIRD_PARTY_INTEGRATIONS"). Verified
  // this bridge's mapping to the native PLYDataProcessingPurpose enum is
  // internally consistent and correct for its documented kebab strings — the
  // raw string never reaches the backend directly, only the resulting
  // native enum does, so this is not a GDPR wire-format leak. Widen
  // acceptance to also recognize the SCREAMING_SNAKE_CASE / plural
  // convention, so either naming works, without changing behavior for the
  // existing kebab strings.
  private fun mapPurposesFromReadableArray(purposes: ReadableArray): Set<PLYDataProcessingPurpose> {
    val result = mutableSetOf<PLYDataProcessingPurpose>()

    purposes.toArrayList().forEach { any ->
      val raw = (any as? String) ?: return@forEach
      var normalized = raw.lowercase(Locale.ROOT).replace('_', '-')
      if (normalized == "third-party-integrations") normalized = "third-party-integration"

      if (normalized == "all-non-essentials") {
        return setOf(PLYDataProcessingPurpose.AllNonEssentials)
      }

      when (normalized) {
        "analytics" -> result.add(PLYDataProcessingPurpose.Analytics)
        "identified-analytics" -> result.add(PLYDataProcessingPurpose.IdentifiedAnalytics)
        "campaigns" -> result.add(PLYDataProcessingPurpose.Campaigns)
        "personalization" -> result.add(PLYDataProcessingPurpose.Personalization)
        "third-party-integration" -> result.add(PLYDataProcessingPurpose.ThirdPartyIntegrations)
        "support-investigation" -> result.add(PLYDataProcessingPurpose.SupportInvestigation)
        // silently ignore unknown strings
      }
    }
    return result
  }

  companion object {
    // [ENM-06 / REC-17] The v5 TransactionOnly (0) / PaywallObserver (3)
    // modes were removed — only Observer / Full remain, keeping their
    // original ordinals (1 / 4) so already-shipped wire values don't change.
    private const val runningModeObserver = 1
    private const val runningModeFull = 4

    // bridge — event names, interceptor timeout, and per-request state
    // (kept in the companion to preserve the process-global semantics the
    // former standalone bridge object had).
    private const val EVENT_PRESENTATION_LOADED = "PURCHASELY_PRESENTATION_LOADED"
    private const val EVENT_PRESENTATION_PRESENTED = "PURCHASELY_PRESENTATION_PRESENTED"
    private const val EVENT_PRESENTATION_CLOSE_REQUESTED = "PURCHASELY_PRESENTATION_CLOSE_REQUESTED"
    private const val EVENT_PRESENTATION_DISMISSED = "PURCHASELY_PRESENTATION_DISMISSED"
    private const val EVENT_DEFAULT_PRESENTATION_DISMISSED = "PURCHASELY_DEFAULT_PRESENTATION_DISMISSED"
    private const val EVENT_ACTION_INTERCEPTED = "PURCHASELY_ACTION_INTERCEPTED"

    /**
     * Upper bound on how long the bridge waits for JS to resolve an intercepted
     * action via [completeActionInterceptor]. If the JS handler never calls back
     * (e.g. the event listener was torn down by a bridge reload), we fall back to
     * [PLYInterceptResult.NOT_HANDLED] so the SDK is never blocked indefinitely.
     */
    private const val INTERCEPTOR_TIMEOUT_MS = 30_000L

    /** Active presentation requests, keyed by the JS-supplied requestId. */
    private val activePresentationRequests = ConcurrentHashMap<String, PLYPresentationBase.Prepared>()

    /** Loaded presentations currently associated with a JS request id. */
    private val activeLoadedPresentations = ConcurrentHashMap<String, PLYPresentation>()

    /**
     * Look up a presentation preloaded through [preloadPresentation] by its JS
     * request id. Used by the embedded [PurchaselyViewManager] to reuse a
     * presentation the JS layer already preloaded instead of loading a new one.
     */
    fun loadedPresentation(requestId: String): PLYPresentation? =
      activeLoadedPresentations[requestId]

    /**
     * Drop `requestId`'s entries from both maps without emitting a dismissed
     * event or closing any screen. Used when an embedded `PLYPresentationView`
     * unmounts without ever dismissing (e.g. the host navigates away), so a
     * bridge-preloaded request it reused doesn't linger in these maps forever.
     */
    fun evictPresentationRequest(requestId: String) {
      activePresentationRequests.remove(requestId)
      activeLoadedPresentations.remove(requestId)
    }

    /** Presentations of the Custom Screens on display, by the id their props carry. */
    private val customScreenPresentations = ConcurrentHashMap<String, PLYPresentation>()

    fun releaseCustomScreen(customScreenId: String) {
      customScreenPresentations.remove(customScreenId)
    }

    /** Pending interceptor callbacks, resolved when JS calls completeActionInterceptor. */
    private val pendingActionInterceptors =
      ConcurrentHashMap<String, CompletableDeferred<PLYInterceptResult>>()

    /**
     * Map one [PLYSubscriptionData] to the JS `PLYSubscription` shape.
     *
     * Shared by `userSubscriptions`, `userSubscriptionsHistory` and the web
     * redemption listener, whose `context.subscription` is the same type, so
     * the three report one subscription shape.
     */
    fun subscriptionToMap(data: PLYSubscriptionData): Map<String, Any?> {
      return data.data.toMap().toMutableMap().apply {
        // WEB_CHECKOUT_STRIPE was missing here and fell into `else`, so a
        // web-checkout subscription reported a null source. Web2App
        // redemption grants subscriptions from that source, so the new
        // redemption context surfaced the gap.
        this["subscriptionSource"] = when(data.data.storeType) {
          StoreType.GOOGLE_PLAY_STORE -> StoreType.GOOGLE_PLAY_STORE.ordinal
          StoreType.HUAWEI_APP_GALLERY -> StoreType.HUAWEI_APP_GALLERY.ordinal
          StoreType.AMAZON_APP_STORE -> StoreType.AMAZON_APP_STORE.ordinal
          StoreType.APPLE_APP_STORE -> StoreType.APPLE_APP_STORE.ordinal
          StoreType.STRIPE -> StoreType.STRIPE.ordinal
          else -> null
        }
        // Both replace the native maps, whose plans have a text type and no basePlanId.
        this["plan"] = transformPlanToMap(data.plan)
        this["product"] = data.product.toMap() + ("plans" to data.product.plans.map(::transformPlanToMap))
        remove("subscription_status") //Add in a next version
      }
    }

    fun transformPlanToMap(plan: PLYPlan?): Map<String, Any?> {
      if(plan == null) return emptyMap()

      // Native PLYPlan.toMap() already emits hasOfferPrice/offerPrice/offerAmount/
      // offerDuration/offerPeriod/hasFreeTrial under these exact names (PLYPlan.kt) —
      // only basePlanId (a plan property, not part of toMap()) needs adding here to
      // satisfy the cross-platform wire-key contract.
      return plan.toMap().toMutableMap().apply {
        this["type"] = when(plan.type) {
          DistributionType.RENEWING_SUBSCRIPTION -> DistributionType.RENEWING_SUBSCRIPTION.ordinal
          DistributionType.NON_RENEWING_SUBSCRIPTION -> DistributionType.NON_RENEWING_SUBSCRIPTION.ordinal
          DistributionType.CONSUMABLE -> DistributionType.CONSUMABLE.ordinal
          DistributionType.NON_CONSUMABLE -> DistributionType.NON_CONSUMABLE.ordinal
          DistributionType.UNKNOWN -> DistributionType.UNKNOWN.ordinal
          else -> null
        }
        this["basePlanId"] = plan.basePlanId
      }
    }

    // Native PLYProduct.toMap() gives each plan a text type and no basePlanId.
    fun transformProductToMap(product: PLYProduct): Map<String, Any?> =
      product.toMap() + ("plans" to product.plans.map(::transformPlanToMap))

    fun PLYPresentationPlan.toMap(): Map<String, Any?> {
      return mapOf(
        Pair("planVendorId", planVendorId),
        Pair("storeProductId", storeProductId),
        Pair("basePlanId", basePlanId),
        Pair("storeOfferId", storeOfferId),
        Pair("offerId", storeOfferId),
        Pair("offerVendorId", offerVendorId),
        Pair("default", default)
      )
    }

    /**
     * Convert a [PLYPresentation] to a React-Native map. We expose the screenId
     * (mapped from the SDK `screenId`) and keep `id` as alias for compat.
     */
    private fun PLYPresentation.toRNMap(): WritableMap {
      val map = Arguments.createMap()
      map.putString("screenId", screenId)
      map.putString("id", screenId)
      placementId?.let { map.putString("placementId", it) }
      contentId?.let { map.putString("contentId", it) }
      // Audience / AB-test ids live in the request payload; expose what we have.
      runCatching { audienceId?.let { map.putString("audienceId", it) } }
      runCatching { abTestId?.let { map.putString("abTestId", it) } }
      runCatching { abTestVariantId?.let { map.putString("abTestVariantId", it) } }
      runCatching { campaignId?.let { map.putString("campaignId", it) } }
      runCatching { flowId?.let { map.putString("flowId", it) } }
      runCatching { language?.let { map.putString("language", it) } }
      runCatching { map.putInt("type", type.ordinal) }
      runCatching { map.putInt("height", height) }
      if (plans.isNotEmpty()) {
        val planMaps = plans.map { Arguments.makeNativeMap(it.toMap()) }
        map.putArray("plans", Arguments.makeNativeArray(planMaps))
      }
      metadata?.let { map.putMap("metadata", Arguments.makeNativeMap(it.toRNMetadataMap())) }
      val connectionMaps = connections.map { Arguments.createMap().apply { putString("id", it.id) } }
      map.putArray("connections", Arguments.makeNativeArray(connectionMaps))
      return map
    }

    private fun io.purchasely.ext.presentation.PLYPresentationMetadata.toRNMetadataMap(): Map<String, Any?> {
      return keys().associateWith { key -> get(key) }
    }

    private fun PLYError.toRNMap(): WritableMap {
      val map = Arguments.createMap()
      map.putString("message", message ?: "Unknown error")
      return map
    }

    private fun PLYCloseReason.toRNString(): String = when (this) {
      PLYCloseReason.BUTTON -> "button"
      PLYCloseReason.BACK_SYSTEM -> "backSystem"
      PLYCloseReason.PROGRAMMATIC -> "programmatic"
    }

    private fun PLYPurchaseResult.toRNOrdinal(): Int = when (this) {
      PLYPurchaseResult.PURCHASED -> 0
      PLYPurchaseResult.CANCELLED -> 1
      PLYPurchaseResult.RESTORED -> 2
    }

    /**
     * Emit a `PURCHASELY_PRESENTATION_DISMISSED` event, keyed by `requestId` —
     * the bridge id for a preloaded/displayed request, or the JS-generated id
     * an embedded `PLYPresentationView` routes on when it has no bridge
     * request of its own (its `presentation` prop / fresh `placementId`
     * paths). Purging `requestId`'s entry is a no-op when it was never a key
     * in these maps (e.g. that JS-generated id).
     */
    fun emitPresentationDismissed(reactContext: ReactContext, requestId: String, outcome: PLYPresentationOutcome) {
      val payload = Arguments.createMap()
      payload.putString("requestId", requestId)
      outcome.presentation?.let { payload.putMap("presentation", it.toRNMap()) }
      outcome.purchaseResult?.let { payload.putInt("purchaseResult", it.toRNOrdinal()) }
      outcome.plan?.let {
        payload.putMap("plan", Arguments.makeNativeMap(
          transformPlanToMap(it).toMutableMap()
        ))
      }
      outcome.closeReason?.let { payload.putString("closeReason", it.toRNString()) }
      outcome.error?.let { payload.putMap("error", it.toRNMap()) }
      reactContext.getJSModule(RCTDeviceEventEmitter::class.java).emit(EVENT_PRESENTATION_DISMISSED, payload)
      activePresentationRequests.remove(requestId)
      activeLoadedPresentations.remove(requestId)
    }
  }

  suspend fun io.purchasely.ext.presentation.PLYPresentationMetadata.toMap(): Map<String, Any> {
    val metadata = mutableMapOf<String, Any>()
    this.keys()?.forEach { key ->
      val value = when (this.type(key)) {
        kotlin.String::class.java.simpleName -> this.getString(key)
        else -> this.get(key)
      }
      value?.let {
        metadata.put(key, it)
      }
    }

    return metadata
  }
}

/**
 * Parse a canonical UUID string, or return null.
 *
 * JS has no UUID type, so an anonymous user id crosses the bridge as a string.
 * `UUID.fromString` is lenient and accepts a short form such as `"1-2-3-4-5"`
 * that the iOS `NSUUID` parser refuses. The round-trip check makes both
 * platforms agree on what "canonical" means, so one id string is accepted, or
 * refused, on both.
 *
 * The caller logs the refusal. This function stays pure so a unit test can
 * drive it without an Android logger.
 */
internal fun parseCanonicalUuid(value: String?): UUID? {
  if (value == null) return null
  val parsed = try {
    UUID.fromString(value)
  } catch (e: IllegalArgumentException) {
    return null
  }
  return if (parsed.toString().equals(value, ignoreCase = true)) parsed else null
}

/**
 * Flatten a [PLYWebRedemptionResult] to the shape the JS listener receives.
 *
 * The sealed Kotlin result and the flat iOS `PLYWebRedemptionResult` object
 * both map to the same 5 keys, so one JS listener drives both platforms. A
 * `Failure` still reports `replay = false` and `context = null`, which keeps
 * the JS shape stable.
 *
 * `context` and `context.subscription` stay separately nullable: a success can
 * carry no context at all, and a present context can carry no subscription.
 */
internal fun webRedemptionResultToMap(result: PLYWebRedemptionResult): Map<String, Any?> = when (result) {
  is PLYWebRedemptionResult.Success -> mapOf(
    Pair("isSuccess", true),
    Pair("context", result.context?.let { context ->
      mapOf(Pair("subscription", context.subscription?.let(PurchaselyModule::subscriptionToMap)))
    }),
    Pair("replay", result.replay),
    Pair("errorCode", null),
    Pair("errorMessage", null),
  )
  is PLYWebRedemptionResult.Failure -> mapOf(
    Pair("isSuccess", false),
    Pair("context", null),
    Pair("replay", false),
    Pair("errorCode", result.errorCode),
    Pair("errorMessage", result.errorMessage),
  )
}

/**
 * Map a [PLYUserSubscriptionStatus] to the JS `PLYUserSubscriptionStatus` shape.
 * `reason` is the enum name, or null for a status call. `subscription` is the
 * map `userSubscriptions()` returns, or null.
 */
internal fun userSubscriptionStatusToMap(status: PLYUserSubscriptionStatus): Map<String, Any?> = mapOf(
  Pair("isActive", status.isActive),
  Pair("reason", status.reason?.name),
  Pair("subscription", status.subscription?.let(PurchaselyModule::subscriptionToMap)),
)
