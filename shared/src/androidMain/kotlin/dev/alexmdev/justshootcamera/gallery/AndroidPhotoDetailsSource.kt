package dev.alexmdev.justshootcamera.gallery

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import dev.alexmdev.justshootcamera.camera.PHOTO_ALBUM
import dev.alexmdev.justshootcamera.camera.readJpegDimensions
import dev.alexmdev.justshootcamera.domain.gateway.PhotoDetailsSource
import dev.alexmdev.justshootcamera.domain.model.PhotoCoordinates
import dev.alexmdev.justshootcamera.domain.model.PhotoDetails
import dev.alexmdev.justshootcamera.domain.model.PhotoId
import dev.alexmdev.justshootcamera.domain.model.PhotoPixels
import dev.alexmdev.justshootcamera.domain.model.PhotoWhiteBalance
import java.io.IOException
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class AndroidPhotoDetailsSource(context: Context) : PhotoDetailsSource {
    private val resolver = context.contentResolver

    override suspend fun read(photoId: PhotoId): Result<PhotoDetails> = withContext(Dispatchers.IO) {
        try {
            Result.success(readDetails(photoId.androidPhotoUri()))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Log.w("PhotoDetails", "Could not read the selected photo", failure)
            Result.failure(failure)
        }
    }

    private fun readDetails(uri: Uri): PhotoDetails {
        val indexed = resolver.queryPhotoDetails(uri)
        // Read the JPEG bounds directly. Old EXIF and MediaStore values can describe the original
        // capture dimensions even after another app has resized the file.
        val dimensions = resolver.openInputStream(uri)?.use(::readJpegDimensions)
            ?: throw IOException("Could not open photo")
        val exif = resolver.openInputStream(uri)?.use(::ExifInterface)
            ?: throw IOException("Could not read JPEG metadata")
        val make = exif.text(ExifInterface.TAG_MAKE)
        val model = exif.text(ExifInterface.TAG_MODEL)
        val camera = when {
            model != null && make != null && !model.startsWith(make, ignoreCase = true) -> "$make $model"
            else -> model ?: make
        }
        val size = resolver.openAssetFileDescriptor(uri, "r")?.use { it.length.takeIf { size -> size > 0 } }
        return PhotoDetails(
            fileName = indexed?.name,
            album = indexed?.album ?: PHOTO_ALBUM,
            capturedAt = exif.captureDateLabel() ?: indexed?.takenAtMillis?.let(::dateLabel),
            fileSizeBytes = size ?: indexed?.sizeBytes,
            storedPixels = PhotoPixels(dimensions.width, dimensions.height),
            rotationDegrees = exif.rotationDegrees,
            camera = camera,
            lens = exif.text(ExifInterface.TAG_LENS_MODEL),
            focalLengthMm = exif.number(ExifInterface.TAG_FOCAL_LENGTH)?.takeIf { it > 0 },
            aperture = exif.number(ExifInterface.TAG_F_NUMBER)?.takeIf { it > 0 },
            iso = exif.getAttributeInt(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, -1).takeIf { it > 0 },
            exposureSeconds = exif.number(ExifInterface.TAG_EXPOSURE_TIME)?.takeIf { it > 0 },
            exposureCompensationEv = exif.number(ExifInterface.TAG_EXPOSURE_BIAS_VALUE),
            whiteBalance = when (exif.getAttributeInt(ExifInterface.TAG_WHITE_BALANCE, -1)) {
                ExifInterface.WHITE_BALANCE_AUTO.toInt() -> PhotoWhiteBalance.AUTO
                ExifInterface.WHITE_BALANCE_MANUAL.toInt() -> PhotoWhiteBalance.MANUAL
                else -> null
            },
            location = exif.latLong?.let { (latitude, longitude) -> PhotoCoordinates(latitude, longitude) },
        )
    }
}

private data class IndexedPhotoDetails(val name: String?, val album: String?, val sizeBytes: Long?, val takenAtMillis: Long?)

private fun ContentResolver.queryPhotoDetails(uri: Uri): IndexedPhotoDetails? {
    val projection = mutableListOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
    // The folder picker grants document URIs for photos from an older installation. Those
    // providers support OpenableColumns, whereas dates and relative paths are MediaStore columns.
    if (uri.authority == MediaStore.AUTHORITY) {
        projection += MediaStore.Images.Media.DATE_TAKEN
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) projection += MediaStore.Images.Media.RELATIVE_PATH
    }
    return query(uri, projection.toTypedArray(), null, null, null)?.use { cursor ->
        if (!cursor.moveToFirst()) return@use null
        val name = cursor.text(OpenableColumns.DISPLAY_NAME)
        IndexedPhotoDetails(
            name = name,
            album = cursor.text(MediaStore.Images.Media.RELATIVE_PATH)?.trimEnd('/')?.substringAfterLast('/'),
            sizeBytes = cursor.positiveLong(OpenableColumns.SIZE),
            takenAtMillis = cursor.positiveLong(MediaStore.Images.Media.DATE_TAKEN) ?: name?.appPhotoTakenAtMillis(),
        )
    }
}

private fun Cursor.text(column: String): String? = getColumnIndex(column).takeIf { it >= 0 }?.let(::getString)

private fun Cursor.positiveLong(column: String): Long? =
    getColumnIndex(column).takeIf { it >= 0 }?.let(::getLong)?.takeIf { it > 0 }

private fun ExifInterface.text(tag: String): String? = getAttribute(tag)?.trim()?.takeIf { it.isNotEmpty() }

private fun ExifInterface.number(tag: String): Double? = getAttributeDouble(tag, Double.NaN).takeIf { it.isFinite() }

private fun ExifInterface.captureDateLabel(): String? {
    val original = text(ExifInterface.TAG_DATETIME_ORIGINAL) ?: return null
    // Parse in UTC only to preserve the recorded wall-clock time when displaying it elsewhere.
    // EXIF stores the original offset in a separate tag, which we display alongside the time.
    val wallTimeZone = TimeZone.getTimeZone("UTC")
    val date = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).apply {
        timeZone = wallTimeZone
        isLenient = false
    }.parse(original, java.text.ParsePosition(0)) ?: return null
    val label = dateLabel(date.time, wallTimeZone)
    val offset = text(ExifInterface.TAG_OFFSET_TIME_ORIGINAL)
    return if (offset == null) label else "$label (UTC$offset)"
}

private fun dateLabel(millis: Long, zone: TimeZone = TimeZone.getDefault()): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).apply { timeZone = zone }.format(Date(millis))
