package dev.alexmdev.justshootcamera.domain.gateway

import dev.alexmdev.justshootcamera.domain.model.PhotoDetails
import dev.alexmdev.justshootcamera.domain.model.PhotoId

internal fun interface PhotoDetailsSource {
    suspend fun read(photoId: PhotoId): Result<PhotoDetails>
}
