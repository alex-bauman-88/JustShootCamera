package dev.alexmdev.justshootcamera.domain.model

import kotlinx.serialization.Serializable

@Serializable
@JvmInline
value class PhotoId(val value: String)

internal data class GalleryPhoto(val id: PhotoId, val takenAtMillis: Long)
