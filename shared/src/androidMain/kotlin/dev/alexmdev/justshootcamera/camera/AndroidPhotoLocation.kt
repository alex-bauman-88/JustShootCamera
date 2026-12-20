package dev.alexmdev.justshootcamera.camera

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import dev.alexmdev.justshootcamera.domain.model.PhotoCoordinates
import dev.alexmdev.justshootcamera.domain.usecase.PhotoLocationFix
import dev.alexmdev.justshootcamera.domain.usecase.PhotoLocationPreferences
import dev.alexmdev.justshootcamera.domain.usecase.PhotoLocationSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class AndroidPhotoLocationPreferences(context: Context) : PhotoLocationPreferences {
    private val store by lazy { context.getSharedPreferences("photo_location", Context.MODE_PRIVATE) }
    private val state by lazy { MutableStateFlow(store.getBoolean("enabled", false)) }
    override val enabled by lazy { state.asStateFlow() }

    override fun setEnabled(enabled: Boolean) {
        store.edit().putBoolean("enabled", enabled).apply()
        state.value = enabled
    }
}

internal class AndroidPhotoLocation(private val context: Context) : PhotoLocationSource {
    private val manager by lazy { context.getSystemService(LocationManager::class.java) }
    private var listener: LocationListenerCompat? = null
    private var latestLocation: Location? = null

    fun hasPermission(): Boolean = hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ||
        hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)

    @SuppressLint("MissingPermission")
    fun start() {
        if (listener != null || !hasPermission()) return
        val locationManager = manager ?: return
        val callback = object : LocationListenerCompat {
            override fun onLocationChanged(location: Location) {
                // A queued callback from a previously stopped request must not restore its fix.
                if (listener === this) rememberIfNewer(location)
            }

            override fun onProviderDisabled(provider: String) {
                if (listener === this && latestLocation?.provider == provider) latestLocation = null
            }
        }
        listener = callback
        val precise = hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
        // Keep the subscription while the screen is visible so location can recover if a provider
        // is switched back on. Cached fixes are only considered for currently enabled providers.
        for (provider in locationManager.allProviders) {
            if (provider != LocationManager.NETWORK_PROVIDER && provider != "fused" &&
                !(provider == LocationManager.GPS_PROVIDER && precise)
            ) continue
            try {
                if (locationManager.isProviderEnabled(provider)) {
                    locationManager.getLastKnownLocation(provider)?.let(::rememberIfNewer)
                }
                locationManager.requestLocationUpdates(provider, 5_000L, 0f, callback, Looper.getMainLooper())
            } catch (_: SecurityException) {
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    fun stop() {
        val previous = listener ?: return
        listener = null
        latestLocation = null
        manager?.removeUpdates(previous)
    }

    override fun latestFix(): PhotoLocationFix? {
        val fix = latestLocation ?: return null
        val locationManager = manager ?: return null
        if (!hasPermission() || !LocationManagerCompat.isLocationEnabled(locationManager)) return null

        // Android's monotonic timestamp measures age even if the clock or time zone was changed.
        val ageMillis = (SystemClock.elapsedRealtimeNanos() - fix.elapsedRealtimeNanos) / 1_000_000L
        return PhotoLocationFix(PhotoCoordinates(fix.latitude, fix.longitude), ageMillis)
    }

    private fun rememberIfNewer(location: Location) {
        if (location.elapsedRealtimeNanos >= (latestLocation?.elapsedRealtimeNanos ?: 0L)) {
            latestLocation = location
        }
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
