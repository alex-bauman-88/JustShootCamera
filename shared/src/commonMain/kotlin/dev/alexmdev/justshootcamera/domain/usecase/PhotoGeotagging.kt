package dev.alexmdev.justshootcamera.domain.usecase

import dev.alexmdev.justshootcamera.domain.model.PhotoCoordinates
import kotlinx.coroutines.flow.StateFlow

internal interface PhotoLocationPreferences {
    val enabled: StateFlow<Boolean>
    fun setEnabled(enabled: Boolean)
}

internal data class PhotoLocationFix(val coordinates: PhotoCoordinates, val ageMillis: Long)

internal fun interface PhotoLocationSource {
    fun latestFix(): PhotoLocationFix?
}

internal class PhotoGeotagging(
    private val preferences: PhotoLocationPreferences,
    private val source: PhotoLocationSource,
) {
    fun locationForCapture(): PhotoCoordinates? {
        if (!preferences.enabled.value) return null
        val fix = source.latestFix() ?: return null
        return fix.coordinates.takeIf { fix.ageMillis in 0..60_000 }
    }
}
