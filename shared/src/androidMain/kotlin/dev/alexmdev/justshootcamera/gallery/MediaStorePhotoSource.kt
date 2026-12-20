package dev.alexmdev.justshootcamera.gallery

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.MediaStore.Images.Media
import android.util.Log
import androidx.core.content.ContextCompat
import dev.alexmdev.justshootcamera.camera.PHOTO_ALBUM
import dev.alexmdev.justshootcamera.camera.PHOTO_NAME_PREFIX
import dev.alexmdev.justshootcamera.domain.gateway.GalleryPhotoSource
import dev.alexmdev.justshootcamera.domain.model.GalleryPhoto
import dev.alexmdev.justshootcamera.domain.model.PhotoId
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal class MediaStorePhotoSource(private val context: Context) : GalleryPhotoSource {
    override suspend fun listPhotos(): Result<List<GalleryPhoto>> = withContext(Dispatchers.IO) {
        try {
            val photos = queryPhotos()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // Scoped storage may hide older captures. The user's folder grant gives us a second way to read them.
                context.galleryAlbumGrant()?.let { tree ->
                    try {
                        context.addAlbumFolderPhotos(tree, photos)
                    } catch (failure: IOException) {
                        Log.w("Gallery", "Could not read older photos from the folder", failure)
                    } catch (failure: SecurityException) {
                        Log.w("Gallery", "Folder access is unavailable", failure)
                    }
                }
            }
            Result.success(photos.values.toList())
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            Log.w("Gallery", "Could not read the JustShootCamera album", failure)
            Result.failure(failure)
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun queryPhotos(): MutableMap<String, GalleryPhoto> {
        if (!context.canReadGalleryPhotos()) throw SecurityException("Photo storage access was denied")

        val projection = mutableListOf(Media._ID, Media.DATE_TAKEN, Media.DATE_ADDED, Media.DISPLAY_NAME)
        val selection: String
        val arguments: Array<String>
        val legacyAlbum: File?
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            legacyAlbum = null
            selection = "${Media.RELATIVE_PATH} = ? AND ${Media.MIME_TYPE} = ? AND " +
                "${Media.OWNER_PACKAGE_NAME} = ? AND ${Media.IS_PENDING} = 0"
            arguments = arrayOf("${Environment.DIRECTORY_DCIM}/$PHOTO_ALBUM/", "image/jpeg", context.packageName)
        } else {
            // Android 7–9 has no owner or relative-path columns. Recognize captures by their
            // existing filename prefix and exact album directory.
            legacyAlbum = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), PHOTO_ALBUM)
            projection += Media.DATA
            selection = "${Media.DATA} LIKE ? AND ${Media.MIME_TYPE} = ?"
            arguments = arrayOf("${legacyAlbum.path}/$PHOTO_NAME_PREFIX%", "image/jpeg")
        }

        val cursor = context.contentResolver.query(photoCollection(), projection.toTypedArray(), selection, arguments, null)
            ?: throw IOException("MediaStore returned no album cursor")
        return cursor.use {
            val id = it.getColumnIndexOrThrow(Media._ID)
            val taken = it.getColumnIndexOrThrow(Media.DATE_TAKEN)
            val added = it.getColumnIndexOrThrow(Media.DATE_ADDED)
            val name = it.getColumnIndexOrThrow(Media.DISPLAY_NAME)
            val data = if (legacyAlbum != null) it.getColumnIndexOrThrow(Media.DATA) else null
            linkedMapOf<String, GalleryPhoto>().apply {
                while (it.moveToNext()) {
                    currentCoroutineContext().ensureActive()
                    val filename = it.getString(name) ?: continue
                    if (data != null) {
                        val file = it.getString(data)?.let(::File) ?: continue
                        if (file.parentFile != legacyAlbum || !file.name.startsWith(PHOTO_NAME_PREFIX)) continue
                    }
                    // DATE_TAKEN is in milliseconds. Older indexed JPEGs may only have DATE_ADDED in seconds.
                    val takenAtMillis = it.getLong(taken).takeIf { date -> date > 0 } ?: it.getLong(added) * 1000
                    put(filename, GalleryPhoto(PhotoId(it.getLong(id).toString()), takenAtMillis))
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
internal fun Context.canReadGalleryPhotos(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
    ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

internal fun PhotoId.androidPhotoUri(): Uri = value.toLongOrNull()?.let {
    ContentUris.withAppendedId(photoCollection(), it)
} ?: Uri.parse(value)

private fun photoCollection(): Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
    Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
} else {
    Media.EXTERNAL_CONTENT_URI
}
