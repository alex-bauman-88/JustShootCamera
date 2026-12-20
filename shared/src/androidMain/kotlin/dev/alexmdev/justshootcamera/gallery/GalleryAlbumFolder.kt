package dev.alexmdev.justshootcamera.gallery

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import dev.alexmdev.justshootcamera.camera.PHOTO_ALBUM
import dev.alexmdev.justshootcamera.camera.PHOTO_NAME_PREFIX
import dev.alexmdev.justshootcamera.domain.model.GalleryPhoto
import dev.alexmdev.justshootcamera.domain.model.PhotoId
import java.io.IOException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private const val STORAGE_PROVIDER = "com.android.externalstorage.documents"
private val albumDocumentId = "primary:${Environment.DIRECTORY_DCIM}/$PHOTO_ALBUM"

internal val galleryAlbumPickerStart: Uri
    get() = DocumentsContract.buildDocumentUri(STORAGE_PROVIDER, albumDocumentId)

private fun Uri.isGalleryAlbum(): Boolean = authority == STORAGE_PROVIDER &&
    DocumentsContract.isTreeUri(this) && DocumentsContract.getTreeDocumentId(this) == albumDocumentId

internal fun Context.galleryAlbumGrant(): Uri? = contentResolver.persistedUriPermissions
    .firstOrNull { it.isReadPermission && it.uri.isGalleryAlbum() }
    ?.uri

internal fun Context.grantGalleryAlbum(uri: Uri): Boolean {
    if (!uri.isGalleryAlbum()) return false
    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return true
}

internal suspend fun Context.addAlbumFolderPhotos(tree: Uri, photos: MutableMap<String, GalleryPhoto>) {
    val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    val projection = arrayOf(
        Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_LAST_MODIFIED,
    )
    val cursor = contentResolver.query(children, projection, null, null, null)
        ?: throw IOException("The selected JustShootCamera folder is unavailable")
    cursor.use {
        val id = it.getColumnIndexOrThrow(Document.COLUMN_DOCUMENT_ID)
        val name = it.getColumnIndexOrThrow(Document.COLUMN_DISPLAY_NAME)
        val mime = it.getColumnIndexOrThrow(Document.COLUMN_MIME_TYPE)
        val modified = it.getColumnIndexOrThrow(Document.COLUMN_LAST_MODIFIED)
        while (it.moveToNext()) {
            currentCoroutineContext().ensureActive()
            val filename = it.getString(name) ?: continue
            // Prefer the existing MediaStore row for photos found by both sources to keep their IDs stable.
            if (!filename.startsWith(PHOTO_NAME_PREFIX) || it.getString(mime) != "image/jpeg" || filename in photos) continue
            // Our filenames carry capture time. A backup or restore can change the filesystem's modified time.
            val taken = filename.appPhotoTakenAtMillis() ?: it.getLong(modified)
            val documentUri = DocumentsContract.buildDocumentUriUsingTree(tree, it.getString(id))
            photos[filename] = GalleryPhoto(PhotoId(documentUri.toString()), taken)
        }
    }
}

internal fun String.appPhotoTakenAtMillis(): Long? = takeIf { startsWith(PHOTO_NAME_PREFIX) }
    ?.removePrefix(PHOTO_NAME_PREFIX)?.substringBefore('_')?.toLongOrNull()?.takeIf { it > 0 }
