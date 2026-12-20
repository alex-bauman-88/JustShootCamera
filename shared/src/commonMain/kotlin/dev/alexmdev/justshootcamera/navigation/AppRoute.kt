package dev.alexmdev.justshootcamera.navigation

import androidx.navigation3.runtime.NavKey
import dev.alexmdev.justshootcamera.domain.model.PhotoId
import kotlinx.serialization.Serializable

sealed interface AppRoute : NavKey {

    @Serializable
    data object Camera : AppRoute

    @Serializable
    data object Gallery : AppRoute

    @Serializable
    data class PhotoViewer(val photoId: PhotoId) : AppRoute
}
