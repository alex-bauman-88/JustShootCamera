package dev.alexmdev.justshootcamera.camera

import android.graphics.Bitmap
import androidx.exifinterface.media.ExifInterface
import androidx.test.platform.app.InstrumentationRegistry
import dev.alexmdev.justshootcamera.domain.PhotoResolutionPolicy
import dev.alexmdev.justshootcamera.domain.model.PhotoCoordinates
import dev.alexmdev.justshootcamera.domain.model.PhotoResolutionPreset
import java.io.File
import java.util.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class JpegProcessingTest {
    @Test
    fun writesTheShutterTimeAndOnlyTheOptedInCoordinates() = runTest {
        val cacheDir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val source = File.createTempFile("capture-location-", ".jpg", cacheDir)
        val processed = File(cacheDir, "${source.nameWithoutExtension}-output.jpg")

        try {
            val bitmap = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888)
            try {
                source.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)) }
            } finally {
                bitmap.recycle()
            }
            ExifInterface(source).apply {
                setLatLong(12.0, 34.0)
                saveAttributes()
            }
            val capture = JpegCaptureMetadata(123L, TimeZone.getTimeZone("GMT+05:30"), PhotoCoordinates(35.25, 139.5))
            prepareJpegForPersistence(source, processed, 64, 80, capture)
            val withLocation = ExifInterface(processed)
            assertEquals("1970:01:01 05:30:00", withLocation.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
            assertEquals("+05:30", withLocation.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL))
            assertEquals("123", withLocation.getAttribute(ExifInterface.TAG_SUBSEC_TIME_ORIGINAL))
            val coordinates = checkNotNull(withLocation.latLong)
            assertEquals(35.25, coordinates[0], absoluteTolerance = 0.00001)
            assertEquals(139.5, coordinates[1], absoluteTolerance = 0.00001)

            prepareJpegForPersistence(source, processed, 64, 80, capture.copy(location = null))
            assertNull(ExifInterface(processed).latLong)
        } finally {
            deleteWorkingFile(processed)
            deleteWorkingFile(source)
        }
    }

    @Test
    fun lowPresetKeepsCaptureExif() = verifyCaptureExif(PhotoResolutionPreset.LOW, quality = 50)

    @Test
    fun mediumPresetKeepsCaptureExif() = verifyCaptureExif(PhotoResolutionPreset.MEDIUM, quality = 80)

    @Test
    fun highPresetKeepsCaptureExif() = verifyCaptureExif(PhotoResolutionPreset.HIGH, quality = 98)

    private fun verifyCaptureExif(preset: PhotoResolutionPreset, quality: Int) = runTest {
        val cacheDir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val source = File.createTempFile("capture-exif-", ".jpg", cacheDir)
        val processed = File(cacheDir, "${source.nameWithoutExtension}-output.jpg")
        val captureTags = mapOf(
            ExifInterface.TAG_DATETIME_ORIGINAL to "2026:12:20 12:15:34",
            ExifInterface.TAG_OFFSET_TIME_ORIGINAL to "+01:00",
            ExifInterface.TAG_ORIENTATION to ExifInterface.ORIENTATION_ROTATE_90.toString(),
            ExifInterface.TAG_MAKE to "Test Camera Co.",
            ExifInterface.TAG_MODEL to "Test Camera",
            ExifInterface.TAG_LENS_MODEL to "Test Lens",
            ExifInterface.TAG_FOCAL_LENGTH to "23/1",
            ExifInterface.TAG_F_NUMBER to "18/10",
            ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY to "320",
            ExifInterface.TAG_EXPOSURE_TIME to "1/40",
            ExifInterface.TAG_EXPOSURE_BIAS_VALUE to "-1/3",
            ExifInterface.TAG_WHITE_BALANCE to ExifInterface.WHITE_BALANCE_AUTO.toString(),
        )

        try {
            val bitmap = Bitmap.createBitmap(3000, 1500, Bitmap.Config.ARGB_8888)
            try {
                source.outputStream().use {
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it))
                }
            } finally {
                bitmap.recycle()
            }
            ExifInterface(source.absolutePath).apply {
                captureTags.forEach { (tag, value) -> setAttribute(tag, value) }
                saveAttributes()
            }
            // Read back the fixture because EXIF may normalize equivalent rational values on write.
            val original = ExifInterface(source.absolutePath)
            val limit = PhotoResolutionPolicy.maxLongEdgeFor(preset)
            val jpeg = prepareJpegForPersistence(source, processed, limit, quality)
            assertEquals(JpegDimensions(limit, limit / 2), jpeg.file.inputStream().use(::readJpegDimensions))

            val saved = ExifInterface(jpeg.file.absolutePath)
            for (tag in captureTags.keys) {
                val expected = checkNotNull(original.getAttribute(tag)) { "Fixture is missing $tag" }
                assertEquals(expected, saved.getAttribute(tag), "$preset lost or changed $tag")
            }
            assertNull(saved.latLong, "$preset added a geotag to a JPEG without location")
        } finally {
            deleteWorkingFile(processed)
            deleteWorkingFile(source)
        }
    }

    @Test
    fun reencodesAtRequestedQualityWhenDimensionsAlreadyFit() = runTest {
        val cacheDir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val source = File.createTempFile("source-", ".jpg", cacheDir)
        val processed = File(cacheDir, "${source.nameWithoutExtension}-output.jpg")
        val orientation = ExifInterface.ORIENTATION_TRANSVERSE

        try {
            val bitmap = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888)
            try {
                source.outputStream().use {
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it))
                }
            } finally {
                bitmap.recycle()
            }
            ExifInterface(source.absolutePath).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
                saveAttributes()
            }

            val low = prepareJpegForPersistence(source, processed, maxLongEdge = 64, jpegQuality = 50)
            assertEquals(processed, low.file)
            val lowQualityBytes = low.file.readBytes()

            val high = prepareJpegForPersistence(source, processed, maxLongEdge = 64, jpegQuality = 98)
            assertEquals(processed, high.file)
            assertEquals(JpegDimensions(64, 48), high.dimensions)
            assertEquals(orientation, high.file.inputStream().use(::readJpegOrientation))
            assertFalse(lowQualityBytes.contentEquals(high.file.readBytes()))
        } finally {
            deleteWorkingFile(processed)
            deleteWorkingFile(source)
        }
    }
}
