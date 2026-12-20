package dev.alexmdev.justshootcamera.domain

import dev.alexmdev.justshootcamera.domain.model.PhotoResolutionPreset
import kotlin.test.Test
import kotlin.test.assertEquals

class PhotoResolutionPolicyTest {

    @Test
    fun lowPresetHasMaximumLongEdgeOf1280Pixels() {
        assertEquals(1280, PhotoResolutionPolicy.maxLongEdgeFor(PhotoResolutionPreset.LOW))
    }

    @Test
    fun mediumPresetHasMaximumLongEdgeOf1920Pixels() {
        assertEquals(1920, PhotoResolutionPolicy.maxLongEdgeFor(PhotoResolutionPreset.MEDIUM))
    }

    @Test
    fun highPresetHasMaximumLongEdgeOf2560Pixels() {
        assertEquals(2560, PhotoResolutionPolicy.maxLongEdgeFor(PhotoResolutionPreset.HIGH))
    }
}
