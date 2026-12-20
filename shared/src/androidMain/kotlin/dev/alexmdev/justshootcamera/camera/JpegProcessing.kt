package dev.alexmdev.justshootcamera.camera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.exifinterface.media.ExifInterface
import dev.alexmdev.justshootcamera.domain.model.PhotoCoordinates
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal data class PreparedJpeg(
    val file: File,
    val dimensions: JpegDimensions,
    val orientation: Int,
)

internal data class JpegCaptureMetadata(
    val takenAtMillis: Long,
    val timeZone: TimeZone,
    val location: PhotoCoordinates?,
)

// This function runs on the gateway's IO dispatcher. ResolutionSelector expresses a preference
// among camera modes; only inspecting the resulting JPEG can prove the saved pixel limit.
internal suspend fun prepareJpegForPersistence(
    captured: File,
    processed: File,
    maxLongEdge: Int,
    jpegQuality: Int,
    capture: JpegCaptureMetadata? = null,
): PreparedJpeg {
    val source = captured.inputStream().use(::readJpegDimensions)
    val sourceExif = ExifInterface(captured)
    val orientation = sourceExif.normalizedOrientation()
    val target = source.fitWithin(maxLongEdge)

    var sampleSize = 1
    while (sampleSize <= Int.MAX_VALUE / 2 &&
        source.width / (sampleSize * 2) >= target.width &&
        source.height / (sampleSize * 2) >= target.height
    ) {
        sampleSize *= 2
    }
    currentCoroutineContext().ensureActive()
    var decoded: Bitmap? = null
    var scaled: Bitmap? = null
    try {
        // Power-of-two sampling avoids decoding a very large native JPEG at full resolution.
        // Stop above the desired size, then perform just one precise proportional downscale.
        decoded = BitmapFactory.decodeFile(
            captured.absolutePath,
            BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inScaled = false
            },
        ) ?: throw IOException("Could not decode the captured JPEG.")
        currentCoroutineContext().ensureActive()
        if (decoded.width < target.width || decoded.height < target.height) {
            throw IOException("JPEG decoder returned insufficient source pixels.")
        }
        scaled = Bitmap.createScaledBitmap(
            decoded,
            target.width,
            target.height,
            true
        )
        if (scaled !== decoded) {
            decoded.recycle()
            decoded = null
        }
        currentCoroutineContext().ensureActive()
        // Encode at the requested quality even when the original dimensions fit the limit.
        processed.outputStream().use { output ->
            if (!scaled.compress(Bitmap.CompressFormat.JPEG, jpegQuality, output)) {
                throw IOException("JPEG compression failed.")
            }
        }

        writeCaptureExif(processed, sourceExif, target, orientation, capture)
        currentCoroutineContext().ensureActive()
        val result = PreparedJpeg(processed, target, orientation)
        processed.inputStream().use { validateJpegDimensions(it, target, maxLongEdge) }
        if (processed.inputStream().use(::readJpegOrientation) != orientation) {
            throw IOException("Processed JPEG lost its orientation.")
        }
        return result
    } catch (failure: OutOfMemoryError) {
        throw IOException("Insufficient memory to process the JPEG.", failure)
    } finally {
        scaled?.recycle()
        if (decoded !== scaled) decoded?.recycle()
    }
}

private val copiedCaptureTags = listOf(
    ExifInterface.TAG_DATETIME_ORIGINAL,
    ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
    ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
    ExifInterface.TAG_MAKE,
    ExifInterface.TAG_MODEL,
    ExifInterface.TAG_LENS_MAKE,
    ExifInterface.TAG_LENS_MODEL,
    ExifInterface.TAG_FOCAL_LENGTH,
    ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
    ExifInterface.TAG_F_NUMBER,
    ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
    ExifInterface.TAG_SENSITIVITY_TYPE,
    ExifInterface.TAG_EXPOSURE_TIME,
    ExifInterface.TAG_EXPOSURE_BIAS_VALUE,
    ExifInterface.TAG_WHITE_BALANCE,
)

private fun writeCaptureExif(
    processed: File,
    source: ExifInterface,
    dimensions: JpegDimensions,
    orientation: Int,
    capture: JpegCaptureMetadata?,
) {
    ExifInterface(processed).apply {
        // Keep the original rotation/mirroring because BitmapFactory works with stored pixels.
        setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
        setAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION, dimensions.width.toString())
        setAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION, dimensions.height.toString())
        // An explicit allowlist avoids carrying old dimensions, embedded thumbnails or GPS tags.
        for (tag in copiedCaptureTags) {
            source.getAttribute(tag)?.let { setAttribute(tag, it) }
        }
        if (capture != null) {
            val date = Date(capture.takenAtMillis)
            val localTime = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).apply { timeZone = capture.timeZone }
            val utcOffset = SimpleDateFormat("XXX", Locale.US).apply { timeZone = capture.timeZone }
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, localTime.format(date))
            setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, utcOffset.format(date).let { if (it == "Z") "+00:00" else it })
            setAttribute(ExifInterface.TAG_SUBSEC_TIME_ORIGINAL, (capture.takenAtMillis % 1_000).toString().padStart(3, '0'))
            capture.location?.let { setLatLong(it.latitude, it.longitude) }
        }
        saveAttributes()
    }
}

internal fun readJpegDimensions(input: InputStream): JpegDimensions {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeStream(input, null, bounds)
    if (bounds.outMimeType != "image/jpeg" || bounds.outWidth <= 0 || bounds.outHeight <= 0) {
        throw IOException("Output is not a readable JPEG.")
    }
    return JpegDimensions(bounds.outWidth, bounds.outHeight)
}

internal fun readJpegOrientation(input: InputStream): Int = ExifInterface(input).normalizedOrientation()

private fun ExifInterface.normalizedOrientation(): Int = getAttributeInt(
        ExifInterface.TAG_ORIENTATION,
        ExifInterface.ORIENTATION_NORMAL
    )
    .takeIf { it in ExifInterface.ORIENTATION_NORMAL..ExifInterface.ORIENTATION_ROTATE_270 }
    ?: ExifInterface.ORIENTATION_NORMAL

internal fun validateJpegDimensions(
    input: InputStream,
    expected: JpegDimensions,
    maxLongEdge: Int,
) {
    val actual = readJpegDimensions(input)
    if (actual != expected || maxOf(actual.width, actual.height) > maxLongEdge) {
        throw IOException("Saved JPEG dimensions do not satisfy the requested limit.")
    }
}
