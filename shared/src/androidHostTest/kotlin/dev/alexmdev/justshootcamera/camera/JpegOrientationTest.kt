package dev.alexmdev.justshootcamera.camera

import androidx.exifinterface.media.ExifInterface
import kotlin.test.Test
import kotlin.test.assertEquals

class JpegOrientationTest {

    @Test
    fun normallyOrientedJpegHasNoMediaStoreRotation() {
        assertEquals(0, mediaStoreOrientation(ExifInterface.ORIENTATION_NORMAL))
    }

    @Test
    fun quarterHalfAndThreeQuarterTurnsAreIndexedInDegrees() {
        assertEquals(90, mediaStoreOrientation(ExifInterface.ORIENTATION_ROTATE_90))
        assertEquals(180, mediaStoreOrientation(ExifInterface.ORIENTATION_ROTATE_180))
        assertEquals(270, mediaStoreOrientation(ExifInterface.ORIENTATION_ROTATE_270))
    }

    @Test
    fun mirroredJpegIndexesItsRotationWhileExifRetainsTheMirror() {
        assertEquals(0, mediaStoreOrientation(ExifInterface.ORIENTATION_FLIP_HORIZONTAL))
        assertEquals(180, mediaStoreOrientation(ExifInterface.ORIENTATION_FLIP_VERTICAL))
        assertEquals(270, mediaStoreOrientation(ExifInterface.ORIENTATION_TRANSPOSE))
        assertEquals(90, mediaStoreOrientation(ExifInterface.ORIENTATION_TRANSVERSE))
    }

    @Test
    fun undefinedExifOrientationHasNoMediaStoreRotation() {
        assertEquals(0, mediaStoreOrientation(ExifInterface.ORIENTATION_UNDEFINED))
    }

    @Test
    fun unsupportedExifOrientationHasNoMediaStoreRotation() {
        assertEquals(0, mediaStoreOrientation(-1))
        assertEquals(0, mediaStoreOrientation(Int.MAX_VALUE))
    }
}
