package dev.alexmdev.justshootcamera

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import dev.alexmdev.justshootcamera.domain.model.PhotoId
import dev.alexmdev.justshootcamera.navigation.AppNavigation

@Composable
fun App(
    cameraDestination: @Composable (onOpenGallery: (() -> Unit)?, isCurrent: Boolean) -> Unit,
    galleryDestination: (@Composable (onOpenPhoto: (PhotoId) -> Unit) -> Unit)? = null,
    photoViewerDestination: (@Composable (PhotoId) -> Unit)? = null,
) {
    MaterialTheme {
        AppNavigation(cameraDestination, galleryDestination, photoViewerDestination)
    }
}
