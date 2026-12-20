package dev.alexmdev.justshootcamera.ads

import android.app.Application
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewModelScope
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import dev.alexmdev.justshootcamera.BuildConfig
import dev.alexmdev.justshootcamera.ui.camera.CompositionGrid
import dev.alexmdev.justshootcamera.ui.camera.CompositionGridAccess
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

// Activity-scoped, so the reward and the cache survive rotation. The ViewModel never saves an Activity.
internal class RewardedGridViewModel(private val app: Application) : AndroidViewModel(app) {
    // Google ads expire after one hour. Leave a small margin before handing an object to show().
    private val cache = RewardedAdCache<RewardedAd>(SystemClock::elapsedRealtime, 55 * 60_000L)
    private var requestsAllowed = false
    private var preloadJob: Job? = null
    private var unlockedGrids by mutableStateOf(emptySet<CompositionGrid>())
    private var access by mutableStateOf(CompositionGridAccess.Unavailable)
    private val timing = RewardedAdTiming()
    private var pendingGrid by mutableStateOf<CompositionGrid?>(null)

    var loadMode by mutableStateOf(RewardedLoadMode.Preload)
        private set

    val hasPendingPresentation: Boolean
        get() = pendingGrid != null && access == CompositionGridAccess.ReadyToUnlock

    fun accessFor(grid: CompositionGrid): CompositionGridAccess =
        if (grid in unlockedGrids) CompositionGridAccess.Available else access

    fun setRequestsAllowed(allowed: Boolean) {
        if (requestsAllowed == allowed) return
        requestsAllowed = allowed
        if (!allowed) {
            // A change to privacy choices invalidates any ad loaded with the previous choices.
            preloadJob?.cancel()
            cache.clear()
            cancelPendingShow()
            timing.reset()
        }
        if (access != CompositionGridAccess.ShowingReward) access = idleAccess()
    }

    fun menuOpened(grid: CompositionGrid) {
        if (!requestsAllowed || grid in unlockedGrids) return
        timing.menuOpened(loadMode)
        if (loadMode == RewardedLoadMode.Preload) preload(grid)
    }

    fun resetTrial(mode: RewardedLoadMode) {
        if (!BuildConfig.DEBUG || access == CompositionGridAccess.ShowingReward) return
        preloadJob?.cancel()
        cache.clear()
        cancelPendingShow()
        timing.reset()
        unlockedGrids = emptySet()
        loadMode = mode
        access = idleAccess()
    }

    fun cancelPendingShow() {
        if (pendingGrid == null) return
        pendingGrid = null
        timing.finishWatch("watch cancelled")
    }

    fun preload(grid: CompositionGrid) {
        if (!requestsAllowed || grid in unlockedGrids ||
            access == CompositionGridAccess.Loading || access == CompositionGridAccess.ShowingReward
        ) return
        if (cache.hasFreshAd()) {
            access = CompositionGridAccess.ReadyToUnlock
            Log.d(TAG, "Reusing preloaded test ad")
            return
        }

        access = CompositionGridAccess.Loading
        preloadJob = viewModelScope.launch {
            Log.d(TAG, "Preloading a rewarded test ad")
            var ad: RewardedAd? = null
            try {
                ad = withTimeoutOrNull(20_000L) {
                    if (MobileAdsInitializer.awaitReady(app)) {
                        timing.loadStarted()
                        loadAd()
                    } else null
                }
            } finally {
                timing.loadFinished(ready = ad != null)
            }
            if (ad == null) {
                pendingGrid = null
                timing.finishWatch("ad load failed or timed out")
                access = retryAccess()
            } else {
                cache.store(ad)
                access = CompositionGridAccess.ReadyToUnlock
                Log.d(TAG, "Rewarded test ad cached and ready")
            }
        }
    }

    fun requestShow(grid: CompositionGrid) {
        if (!requestsAllowed || pendingGrid != null || grid in unlockedGrids ||
            access == CompositionGridAccess.ShowingReward
        ) return
        val ready = cache.hasFreshAd()
        timing.watchTapped(ready)
        pendingGrid = grid
        if (!ready && access != CompositionGridAccess.Loading) preload(grid)
    }

    fun presentPending(activity: ComponentActivity) {
        val grid = pendingGrid ?: return
        if (!requestsAllowed || !hasPendingPresentation || activity.isFinishing ||
            !activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        ) return
        val ad = cache.take()
        if (ad == null) {
            preload(grid)
            return
        }
        pendingGrid = null
        access = CompositionGridAccess.ShowingReward
        Log.d(TAG, "Showing the rewarded test ad")
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                timing.finishWatch("ad shown")
            }

            override fun onAdDismissedFullScreenContent() {
                timing.finishWatch("ad dismissed before shown callback")
                access = retryAccess()
                Log.d(TAG, "Rewarded test ad dismissed")
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                timing.finishWatch("ad failed to show")
                access = retryAccess()
                Log.w(TAG, "Rewarded test ad could not be shown (${error.code}): ${error.message}")
            }
        }
        ad.show(activity) {
            unlockedGrids = unlockedGrids + grid
            Log.d(TAG, "Reward earned for ${grid.name}")
        }
    }

    private fun idleAccess(): CompositionGridAccess = when {
        !requestsAllowed -> CompositionGridAccess.Unavailable
        BuildConfig.DEBUG -> CompositionGridAccess.ReadyToRequest
        else -> CompositionGridAccess.Retry
    }

    private fun retryAccess(): CompositionGridAccess =
        if (requestsAllowed) CompositionGridAccess.Retry else CompositionGridAccess.Unavailable

    override fun onCleared() {
        timing.reset()
    }

    // Resume on the ViewModel's main scope. Late SDK callbacks are ignored after cancellation.
    private suspend fun loadAd(): RewardedAd? = suspendCancellableCoroutine { result ->
        RewardedAd.load(
            app,
            AdsConfig.TEST_REWARDED_UNIT,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    if (result.isActive) result.resume(ad)
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    Log.w(TAG, "Rewarded test ad unavailable (${error.code}): ${error.message}")
                    if (result.isActive) result.resume(null)
                }
            },
        )
    }

    private companion object {
        const val TAG = "RewardedGrid"
    }
}
