package dev.alexmdev.justshootcamera.ads

import android.os.Build
import android.os.SystemClock
import android.os.Trace
import android.util.Log
import dev.alexmdev.justshootcamera.BuildConfig

internal enum class RewardedLoadMode { OnTap, Preload }

internal class RewardedAdTiming {
    private var trial = 0
    private var mode = RewardedLoadMode.Preload
    private var menuAt: Long? = null
    private var watchAt: Long? = null
    private var cacheHit = false
    private var loadAt: Long? = null

    fun menuOpened(loadMode: RewardedLoadMode) {
        if (!BuildConfig.DEBUG || menuAt != null) return
        trial++
        mode = loadMode
        menuAt = SystemClock.elapsedRealtime()
        event("menu opened")
    }

    fun loadStarted() {
        if (menuAt == null) return
        loadAt = SystemClock.elapsedRealtime()
        event("ad load started")
        beginSpan("Rewarded SDK load")
    }

    fun loadFinished(ready: Boolean) {
        val start = loadAt ?: return
        loadAt = null
        endSpan("Rewarded SDK load")
        val duration = SystemClock.elapsedRealtime() - start
        event(if (ready) "ad ready" else "ad load ended without an ad", "loadMs=$duration")
    }

    fun watchTapped(ready: Boolean) {
        val menu = menuAt ?: return
        if (watchAt != null) return
        val now = SystemClock.elapsedRealtime()
        watchAt = now
        cacheHit = ready
        event("watch tapped", "cacheHit=$ready menuToTapMs=${now - menu}")
        beginSpan("Rewarded tap to shown")
    }

    fun finishWatch(outcome: String) {
        val start = watchAt ?: return
        watchAt = null
        endSpan("Rewarded tap to shown")
        val latency = SystemClock.elapsedRealtime() - start
        event(outcome, "cacheHit=$cacheHit tapToOutcomeMs=$latency")
    }

    fun reset() {
        finishWatch("watch cancelled")
        loadFinished(ready = false)
        menuAt = null
    }

    private fun event(name: String, details: String = "") {
        Trace.beginSection("Rewarded · $name")
        Trace.endSection()
        Log.d("RewardedTiming", "trial=$trial mode=$mode event=$name $details".trimEnd())
    }

    private fun beginSpan(name: String) {
        if (Build.VERSION.SDK_INT >= 29) Trace.beginAsyncSection(name, trial)
    }

    private fun endSpan(name: String) {
        if (Build.VERSION.SDK_INT >= 29) Trace.endAsyncSection(name, trial)
    }
}
