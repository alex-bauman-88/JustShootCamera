package dev.alexmdev.justshootcamera.ads

import android.content.Context
import android.util.Log
import com.google.android.gms.ads.MobileAds
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object MobileAdsInitializer {
    private val started = AtomicBoolean()
    private val ready = CompletableDeferred<Boolean>()

    // All consumers await the same initialization result for the lifetime of the process.
    // Callers must wait for UMP before using this initializer.
    suspend fun awaitReady(context: Context): Boolean {
        if (!AdsConfig.ADS_ENABLED) return false
        withContext(Dispatchers.IO) {
            if (started.compareAndSet(false, true)) {
                try {
                    MobileAds.initialize(context.applicationContext) { ready.complete(true) }
                } catch (failure: RuntimeException) {
                    Log.w("MobileAdsInitializer", "Could not initialize demo ads", failure)
                    ready.complete(false)
                }
            }
        }
        return ready.await()
    }
}
