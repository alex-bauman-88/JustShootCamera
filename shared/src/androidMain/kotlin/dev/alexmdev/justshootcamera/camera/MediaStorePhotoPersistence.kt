package dev.alexmdev.justshootcamera.camera

import android.Manifest
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.UUID
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal const val PHOTO_ALBUM = "JustShootCamera"
internal const val PHOTO_NAME_PREFIX = "JustShootCamera_"

internal suspend fun persistJpeg(context: Context, jpeg: PreparedJpeg, maxLongEdge: Int, takenAtMillis: Long) {
    val resolver = context.contentResolver
    val displayName = "$PHOTO_NAME_PREFIX${takenAtMillis}_${UUID.randomUUID()}.jpg"
    val supportsPendingMediaStoreWrites = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        put(MediaStore.Images.Media.WIDTH, jpeg.dimensions.width)
        put(MediaStore.Images.Media.HEIGHT, jpeg.dimensions.height)
        put(MediaStore.Images.Media.DATE_TAKEN, takenAtMillis)
    }
    var uri: Uri? = null
    var legacyStaging: File? = null
    var legacyPhoto: File? = null
    var published = false
    try {
        if (supportsPendingMediaStoreWrites) {
            // On API 29+, IS_PENDING keeps the row private until validation succeeds.
            values.put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_DCIM}/$PHOTO_ALBUM/"
            )
            values.put(MediaStore.Images.Media.IS_PENDING, 1)
            uri = resolver.insert(
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                values,
            ) ?: throw IOException("MediaStore did not create an image entry.")
            val output = resolver.openOutputStream(uri, "w")
                ?: throw IOException("MediaStore did not open the image for writing.")
            output.use { copyJpeg(jpeg.file, it) }
        } else {
            requireLegacyStoragePermission(context)
            if (Environment.getExternalStorageState() != Environment.MEDIA_MOUNTED) {
                throw IOException("Shared photo storage is not writable.")
            }
            val directory = legacyPhotoDirectory()
            if (!directory.isDirectory && !directory.mkdirs()) {
                throw IOException("Could not create the JustShootCamera photo directory.")
            }

            // Write a hidden staging file first. Older Android has no pending-row mechanism,
            // so register the final name with MediaStore only after a complete JPEG exists.
            val staging = File(directory, ".$displayName.pending")
            if (!staging.createNewFile()) throw IOException("Temporary photo name already exists.")
            legacyStaging = staging
            staging.outputStream().use { copyJpeg(jpeg.file, it) }
            staging.inputStream().use { validateJpegDimensions(it, jpeg.dimensions, maxLongEdge) }
            currentCoroutineContext().ensureActive()
            requireLegacyStoragePermission(context)
            val finalPhoto = File(directory, displayName)
            if (finalPhoto.exists() || !staging.renameTo(finalPhoto)) {
                throw IOException("Could not move the completed JPEG to its final name.")
            }
            legacyPhoto = finalPhoto
            // DATA is necessary only for the pre-scoped-storage API: it indexes our complete
            // file at the exact public DCIM destination. It is never used on Android 10+.
            putLegacyPhotoMetadata(values, finalPhoto, jpeg.orientation)
            uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("MediaStore did not register the completed photo.")
        }

        validateStoredJpeg(resolver, checkNotNull(uri), jpeg, maxLongEdge)
        currentCoroutineContext().ensureActive()
        if (supportsPendingMediaStoreWrites) {
            val publishValues = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            if (resolver.update(uri, publishValues, null, null) != 1) {
                throw IOException("MediaStore did not publish the completed photo.")
            }
        }
        // There is no suspension between publication and this flag. Cancellation while returning
        // to the caller must not delete a photo that has already been successfully published.
        published = true
    } finally {
        if (!published) {
            // Failed/cancelled output must not leave broken gallery items or orphaned files.
            // Cleanup is synchronous on IO, so it also runs in an already cancelled coroutine.
            uri?.let { incomplete ->
                try {
                    if (resolver.delete(incomplete, null, null) != 1) {
                        Log.w(
                            "CameraXCameraGateway",
                            "Incomplete MediaStore entry was not deleted."
                        )
                    }
                } catch (failure: Exception) {
                    Log.w("CameraXCameraGateway", "Incomplete MediaStore cleanup failed", failure)
                }
            }
            legacyPhoto?.let(::deleteIncompletePhoto)
        }
        legacyStaging?.let(::deleteIncompletePhoto)
    }
}

private suspend fun copyJpeg(source: File, output: OutputStream) {
    source.inputStream().use { input ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            val count = input.read(buffer)
            if (count < 0) break
            output.write(buffer, 0, count)
            total += count
        }
        if (total <= 0 || total != source.length()) throw IOException("JPEG copy was incomplete.")
        output.flush()
    }
}

private fun validateStoredJpeg(
    resolver: ContentResolver,
    uri: Uri,
    expected: PreparedJpeg,
    maxLongEdge: Int,
) {
    val descriptor = resolver.openFileDescriptor(uri, "r")
        ?: throw IOException("MediaStore did not reopen the saved image.")
    descriptor.use {
        if (it.statSize != expected.file.length()) throw IOException("Saved JPEG length differs from the source.")
    }
    val dimensionsInput = resolver.openInputStream(uri)
        ?: throw IOException("MediaStore did not open the saved JPEG.")
    dimensionsInput.use { validateJpegDimensions(it, expected.dimensions, maxLongEdge) }
    val orientationInput = resolver.openInputStream(uri)
        ?: throw IOException("MediaStore did not open the saved JPEG metadata.")
    if (orientationInput.use(::readJpegOrientation) != expected.orientation) {
        throw IOException("Saved JPEG orientation differs from the source.")
    }
}

private fun requireLegacyStoragePermission(context: Context) {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
        PackageManager.PERMISSION_GRANTED
    ) {
        throw SecurityException("Legacy shared-storage permission is missing.")
    }
}

@Suppress("DEPRECATION")
private fun legacyPhotoDirectory(): File = File(
    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
    PHOTO_ALBUM,
)

@Suppress("DEPRECATION")
private fun putLegacyPhotoMetadata(values: ContentValues, photo: File, orientation: Int) {
    values.put(MediaStore.Images.Media.DATA, photo.absolutePath)
    values.put(MediaStore.Images.Media.SIZE, photo.length())
    // Older gallery thumbnail loaders may read indexed rotation instead of opening EXIF.
    // MediaStore stores degrees here; the JPEG's EXIF still carries any mirroring information.
    values.put(MediaStore.Images.Media.ORIENTATION, mediaStoreOrientation(orientation))
}

internal fun mediaStoreOrientation(orientation: Int): Int = when (orientation) {
    ExifInterface.ORIENTATION_ROTATE_90, ExifInterface.ORIENTATION_TRANSVERSE -> 90
    ExifInterface.ORIENTATION_ROTATE_180, ExifInterface.ORIENTATION_FLIP_VERTICAL -> 180
    ExifInterface.ORIENTATION_ROTATE_270, ExifInterface.ORIENTATION_TRANSPOSE -> 270
    else -> 0
}

private fun deleteIncompletePhoto(file: File) {
    try {
        if (!file.delete() && file.exists()) {
            Log.w("CameraXCameraGateway", "Incomplete shared photo could not be deleted.")
        }
    } catch (failure: Exception) {
        Log.w("CameraXCameraGateway", "Incomplete shared photo cleanup failed", failure)
    }
}
