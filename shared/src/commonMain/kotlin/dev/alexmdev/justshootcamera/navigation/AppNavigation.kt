package dev.alexmdev.justshootcamera.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.metadata
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import dev.alexmdev.justshootcamera.domain.model.PhotoId
import dev.alexmdev.justshootcamera.ui.gallery.GalleryPage
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

// Register route serializers explicitly because reflection-based back-stack restoration is Android-only.
private val appNavigationSavedStateConfiguration =
    SavedStateConfiguration {
        serializersModule =
            SerializersModule {
                polymorphic(NavKey::class) {
                    subclass(AppRoute.Camera.serializer())
                    subclass(AppRoute.Gallery.serializer())
                    subclass(AppRoute.PhotoViewer.serializer())
                }
            }
    }

// The gallery sits above the camera on pop. Fade just that layer and keep the camera fixed.
// The predictive transition uses the same fade so it can follow the gesture and reverse on cancel.
private val galleryTransitions = metadata {
    put(NavDisplay.PopTransitionKey) {
        EnterTransition.None togetherWith fadeOut(tween(durationMillis = 120))
    }
    put(NavDisplay.PredictivePopTransitionKey) {
        EnterTransition.None togetherWith fadeOut(tween(durationMillis = 120))
    }
}

@Composable
internal fun AppNavigation(
    cameraDestination: @Composable (onOpenGallery: (() -> Unit)?, isCurrent: Boolean) -> Unit,
    galleryDestination: (@Composable (onOpenPhoto: (PhotoId) -> Unit) -> Unit)?,
    photoViewerDestination: (@Composable (PhotoId) -> Unit)?,
) {
    val backStack =
        rememberNavBackStack(
            configuration = appNavigationSavedStateConfiguration,
            AppRoute.Camera,
        )
    val galleryAvailable = galleryDestination != null && photoViewerDestination != null
    LaunchedEffect(galleryAvailable) {
        if (!galleryAvailable) while (backStack.size > 1) backStack.removeLastOrNull()
    }
    val goBack: () -> Unit = { if (backStack.size > 1) backStack.removeLastOrNull() }

    NavDisplay(
        backStack = backStack,
        onBack = goBack,
        entryProvider =
            entryProvider {
                entry<AppRoute.Camera> {
                    val openGallery: (() -> Unit)? = if (galleryAvailable) {
                        { if (backStack.lastOrNull() == AppRoute.Camera) backStack.add(AppRoute.Gallery) }
                    } else null
                    // Predictive Back may compose the camera before committing the pop.
                    cameraDestination(openGallery, backStack.lastOrNull() == AppRoute.Camera)
                }
                entry<AppRoute.Gallery>(metadata = galleryTransitions) {
                    GalleryPage(title = "Gallery", onBack = goBack) {
                        galleryDestination?.invoke { photoId ->
                            if (backStack.lastOrNull() == AppRoute.Gallery) {
                                backStack.add(AppRoute.PhotoViewer(photoId))
                            }
                        }
                    }
                }
                entry<AppRoute.PhotoViewer> { route ->
                    GalleryPage(title = "Photo", onBack = goBack) {
                        photoViewerDestination?.invoke(route.photoId)
                    }
                }
            },
    )
}
