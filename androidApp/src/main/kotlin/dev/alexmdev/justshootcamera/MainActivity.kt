package dev.alexmdev.justshootcamera

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.withResumed
import dev.alexmdev.justshootcamera.ads.AdConsent
import dev.alexmdev.justshootcamera.ads.AdsConfig
import dev.alexmdev.justshootcamera.ads.RewardedGridViewModel
import dev.alexmdev.justshootcamera.ads.RewardedLoadMode
import dev.alexmdev.justshootcamera.ui.camera.AndroidCameraHost
import dev.alexmdev.justshootcamera.ui.camera.CameraPlaceholder
import dev.alexmdev.justshootcamera.ui.camera.CompositionGrid
import dev.alexmdev.justshootcamera.ui.camera.CompositionGridAccess
import dev.alexmdev.justshootcamera.ui.camera.CompositionGridControls
import dev.alexmdev.justshootcamera.ui.camera.CompositionGridOption
import dev.alexmdev.justshootcamera.ui.gallery.AndroidGalleryHost

class MainActivity : ComponentActivity() {
    private val rewardedGrid by viewModels<RewardedGridViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Android reads the starting theme before onCreate. Restore the app theme before creating the UI.
        setTheme(applicationInfo.theme)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val adConsent = if (AdsConfig.ADS_ENABLED) AdConsent(this) else null
        setContent {
            val reward = if (AdsConfig.ADS_ENABLED) rewardedGrid else null
            val canRequestAds = adConsent?.canRequestAds == true
            LaunchedEffect(reward, canRequestAds) {
                reward?.setRequestsAllowed(canRequestAds)
            }
            val presentPending = reward?.hasPendingPresentation == true
            LaunchedEffect(presentPending, canRequestAds) {
                if (presentPending && canRequestAds) {
                    lifecycle.withResumed { reward.presentPending(this@MainActivity) }
                }
            }
            val grid = CompositionGrid.RuleOfThirds
            val gridControls = CompositionGridControls(
                options = listOf(
                    CompositionGridOption(grid, reward?.accessFor(grid) ?: CompositionGridAccess.Available),
                ),
                onMenuOpened = {
                    if (adConsent?.canRequestAds == true) reward?.menuOpened(grid)
                },
                onUnlockRequested = {
                    if (adConsent?.canRequestAds == true) reward?.requestShow(it)
                },
                onRetryRequested = {
                    if (adConsent?.canRequestAds == true) reward?.preload(it)
                },
                onMenuClosed = { reward?.cancelPendingShow() },
                canRequestDuringLoad = BuildConfig.DEBUG,
                menuFooter = if (BuildConfig.DEBUG && reward != null) {
                    { close ->
                        RewardedDebugControls(reward.loadMode) { mode ->
                            close()
                            reward.resetTrial(mode)
                        }
                    }
                } else null,
            )
            AndroidCameraHost(gridControls) { cameraDestination ->
                AndroidGalleryHost(cameraDestination) {
                    if (adConsent != null) GalleryAdFooter(adConsent)
                }
            }
        }
        adConsent?.refresh()
    }
}

@Composable
private fun RewardedDebugControls(
    mode: RewardedLoadMode,
    onReset: (RewardedLoadMode) -> Unit,
) {
    TextButton(onClick = {
        onReset(if (mode == RewardedLoadMode.Preload) RewardedLoadMode.OnTap else RewardedLoadMode.Preload)
    }) {
        Text(if (mode == RewardedLoadMode.Preload) "Debug mode: Preload" else "Debug mode: On tap")
    }
    TextButton(onClick = { onReset(mode) }) { Text("Reset ad trial") }
}

@Composable
private fun GalleryAdFooter(adConsent: AdConsent) {
    if (!adConsent.privacyOptionsRequired && !adConsent.canRequestAds) return

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (adConsent.privacyOptionsRequired) {
            TextButton(
                enabled = !adConsent.privacyOptionsOpen,
                onClick = adConsent::showPrivacyOptions,
            ) {
                Text(stringResource(R.string.ad_privacy_options))
            }
        }
        if (adConsent.canRequestAds) GalleryTestBanner()
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App(cameraDestination = { _, _ -> CameraPlaceholder() })
}
