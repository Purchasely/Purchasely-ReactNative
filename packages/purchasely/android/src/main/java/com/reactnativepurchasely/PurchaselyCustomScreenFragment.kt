package com.reactnativepurchasely

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.fragment.app.Fragment
import com.facebook.react.ReactApplication
import com.facebook.react.ReactRootView
import com.facebook.react.interfaces.fabric.ReactSurface
import com.facebook.react.internal.featureflags.ReactNativeFeatureFlags

/**
 * Renders the app's Custom Screen component inside a Purchasely flow step, on
 * the React instance of the app, so the component shares the app's JS state.
 */
class PurchaselyCustomScreenFragment : Fragment() {
  private var reactSurface: ReactSurface? = null
  private var reactRootView: ReactRootView? = null

  // The flow runs in its own activity. React pauses with the app's activity and
  // would not render or handle touches here, so the flow activity takes over
  // the host lifecycle while this step shows.
  override fun onResume() {
    super.onResume()
    forwardHostLifecycle(resumed = true)
  }

  override fun onPause() {
    forwardHostLifecycle(resumed = false)
    super.onPause()
  }

  private fun forwardHostLifecycle(resumed: Boolean) {
    runCatching {
      val activity = requireActivity()
      val application = activity.application as ReactApplication
      if (ReactNativeFeatureFlags.enableBridgelessArchitecture()) {
        val host = application.reactHost ?: return
        if (resumed) host.onHostResume(activity) else host.onHostPause(activity)
      } else {
        @Suppress("DEPRECATION")
        val manager = application.reactNativeHost.reactInstanceManager
        if (resumed) manager.onHostResume(activity) else manager.onHostPause(activity)
      }
    }.onFailure { Log.w(TAG, "Unable to forward the host lifecycle to React", it) }
  }

  override fun onCreateView(
    inflater: LayoutInflater,
    container: ViewGroup?,
    savedInstanceState: Bundle?
  ): View {
    val hostView = FrameLayout(requireContext())
    runCatching {
      val application = requireActivity().application as ReactApplication
      val args = requireArguments()
      val componentName = requireNotNull(args.getString(ARG_COMPONENT_NAME))
      val initialProps = Bundle().apply { putBundle("presentation", args.getBundle(ARG_PRESENTATION)) }
      val reactView = if (ReactNativeFeatureFlags.enableBridgelessArchitecture()) {
        val host = requireNotNull(application.reactHost) { "No ReactHost" }
        host.createSurface(requireContext(), componentName, initialProps)
          .also { reactSurface = it; it.start() }
          .view
      } else {
        @Suppress("DEPRECATION")
        ReactRootView(requireContext()).also {
          reactRootView = it
          it.startReactApplication(application.reactNativeHost.reactInstanceManager, componentName, initialProps)
        }
      }
      hostView.addView(reactView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }.onFailure { Log.w(TAG, "Unable to mount the Custom Screen component", it) }
    return hostView
  }

  override fun onDestroyView() {
    reactSurface?.stop()
    reactSurface = null
    reactRootView?.unmountReactApplication()
    reactRootView = null
    super.onDestroyView()
  }

  override fun onDestroy() {
    // A configuration change recreates this fragment: keep the presentation.
    if (activity?.isChangingConfigurations != true) {
      arguments?.getString(ARG_CUSTOM_SCREEN_ID)?.let { PurchaselyModule.releaseCustomScreen(it) }
    }
    super.onDestroy()
  }

  companion object {
    private const val TAG = "PurchaselyCustomScreen"
    private const val MATCH_PARENT = ViewGroup.LayoutParams.MATCH_PARENT
    private const val ARG_COMPONENT_NAME = "componentName"
    private const val ARG_CUSTOM_SCREEN_ID = "customScreenId"
    private const val ARG_PRESENTATION = "presentation"

    fun newInstance(componentName: String, customScreenId: String, presentation: Bundle) =
      PurchaselyCustomScreenFragment().apply {
        arguments = Bundle().apply {
          putString(ARG_COMPONENT_NAME, componentName)
          putString(ARG_CUSTOM_SCREEN_ID, customScreenId)
          putBundle(ARG_PRESENTATION, presentation)
        }
      }
  }
}
