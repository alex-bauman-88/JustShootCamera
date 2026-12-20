package dev.alexmdev.justshootcamera.ads

import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import com.google.android.ump.ConsentDebugSettings
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.FormError
import com.google.android.ump.UserMessagingPlatform
import dev.alexmdev.justshootcamera.BuildConfig
import kotlinx.coroutines.launch

internal class AdConsent(private val activity: ComponentActivity) {
    private val consentInformation =
        UserMessagingPlatform.getConsentInformation(activity.applicationContext)

    var canRequestAds by mutableStateOf(false)
        private set
    var privacyOptionsRequired by mutableStateOf(false)
        private set
    var privacyOptionsOpen by mutableStateOf(false)
        private set

    fun refresh() {
        consentInformation.requestConsentInfoUpdate(
            activity,
            consentRequestParameters(),
            {
                // An update can finish in the background. Wait for a foreground Activity to show the form.
                activity.lifecycleScope.launch {
                    activity.lifecycle.withResumed {
                        if (!activity.isFinishing) {
                            UserMessagingPlatform.loadAndShowConsentFormIfRequired(
                                activity,
                                ::updateState,
                            )
                        }
                    }
                }
            },
            ::updateState,
        )
    }

    fun showPrivacyOptions() {
        if (!privacyOptionsRequired || privacyOptionsOpen) return
        privacyOptionsOpen = true
        canRequestAds = false
        UserMessagingPlatform.showPrivacyOptionsForm(activity, ::updateState)
    }

    private fun updateState(error: FormError?) {
        if (activity.isDestroyed || activity.isFinishing) return
        if (error != null) Log.w(TAG, "UMP error (${error.errorCode}): ${error.message}")

        // On errors UMP may still permit requests based on an earlier, valid privacy choice.
        // On a first launch with no usable consent state, the gallery stays ad-free.
        canRequestAds = consentInformation.canRequestAds()
        privacyOptionsRequired = consentInformation.privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
        privacyOptionsOpen = false
        Log.d(TAG, "canRequestAds=$canRequestAds, privacyOptionsRequired=$privacyOptionsRequired")
    }

    private fun consentRequestParameters(): ConsentRequestParameters {
        val parameters = ConsentRequestParameters.Builder()
        val testDeviceId = BuildConfig.UMP_TEST_DEVICE_ID
        if (BuildConfig.DEBUG && testDeviceId.isNotEmpty()) {
            val debugSettings = ConsentDebugSettings.Builder(activity)
                .setDebugGeography(ConsentDebugSettings.DebugGeography.DEBUG_GEOGRAPHY_EEA)
            if (testDeviceId != "emulator") debugSettings.addTestDeviceHashedId(testDeviceId)
            parameters.setConsentDebugSettings(debugSettings.build())
        }
        return parameters.build()
    }

    private companion object {
        const val TAG = "AdConsent"
    }
}
