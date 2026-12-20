package dev.alexmdev.justshootcamera

import android.util.Log
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import dev.alexmdev.justshootcamera.ads.AdsConfig
import dev.alexmdev.justshootcamera.ads.MobileAdsInitializer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

private const val BANNER_TAG = "GalleryTestBanner"

@Composable
internal fun GalleryTestBanner() {
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        if (maxWidth >= 320.dp && maxHeight >= 50.dp) FixedTestBanner()
    }
}

@Composable
private fun FixedTestBanner() {
    val context = LocalContext.current.applicationContext
    val firstLoad = remember { CompletableDeferred<Boolean>() }
    var view by remember { mutableStateOf<AdView?>(null) }
    var visible by remember { mutableStateOf(true) }

    if (visible) {
        AndroidView(
            modifier = Modifier.size(width = 320.dp, height = 50.dp),
            factory = { activityContext ->
                AdView(activityContext).apply {
                    adUnitId = AdsConfig.TEST_BANNER_UNIT
                    setAdSize(AdSize.BANNER)
                    adListener = object : AdListener() {
                        override fun onAdLoaded() {
                            Log.d(BANNER_TAG, "AdMob test banner loaded")
                            firstLoad.complete(true)
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            Log.d(BANNER_TAG, "Test banner unavailable (${error.code}): ${error.message}")
                            firstLoad.complete(false)
                        }
                    }
                }.also { view = it }
            },
            onRelease = { adView -> adView.destroy() },
        )
    }

    val currentView = view
    LaunchedEffect(currentView) {
        if (currentView != null) {
            val loaded = withTimeoutOrNull(15_000L) {
                if (!MobileAdsInitializer.awaitReady(context)) return@withTimeoutOrNull false
                // loadAd itself must run on the main thread.
                currentView.loadAd(AdRequest.Builder().build())
                firstLoad.await()
            }
            if (loaded != true) visible = false
        }
    }
}
