package dev.alexmdev.justshootcamera.domain.usecase

import dev.alexmdev.justshootcamera.domain.model.PhotoCoordinates
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PhotoGeotaggingTest {
    private val coordinates = PhotoCoordinates(35.25, 139.5)
    private val preferences = object : PhotoLocationPreferences {
        override val enabled = MutableStateFlow(false)
        override fun setEnabled(enabled: Boolean) { this.enabled.value = enabled }
    }

    @Test
    fun disabledCaptureDoesNotConsultTheLocationSource() {
        val geotagging = PhotoGeotagging(preferences) { error("Location must not be read while disabled") }

        assertNull(geotagging.locationForCapture())
    }

    @Test
    fun enabledCaptureUsesOnlyAnAvailableRecentFix() {
        var fix: PhotoLocationFix? = null
        val geotagging = PhotoGeotagging(preferences) { fix }
        preferences.setEnabled(true)

        assertNull(geotagging.locationForCapture())
        fix = PhotoLocationFix(coordinates, ageMillis = 60_001)
        assertNull(geotagging.locationForCapture())
        fix = PhotoLocationFix(coordinates, ageMillis = 60_000)
        assertEquals(coordinates, geotagging.locationForCapture())
        preferences.setEnabled(false)
        assertNull(geotagging.locationForCapture())
    }
}
