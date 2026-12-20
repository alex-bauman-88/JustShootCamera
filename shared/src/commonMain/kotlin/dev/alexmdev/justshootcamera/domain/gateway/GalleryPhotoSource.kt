package dev.alexmdev.justshootcamera.domain.gateway

import dev.alexmdev.justshootcamera.domain.model.GalleryPhoto

internal fun interface GalleryPhotoSource {
    suspend fun listPhotos(): Result<List<GalleryPhoto>>
}
