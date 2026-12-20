package dev.alexmdev.justshootcamera.ui.gallery

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.test.espresso.Espresso.pressBack
import dev.alexmdev.justshootcamera.App
import dev.alexmdev.justshootcamera.domain.model.GalleryPhoto
import dev.alexmdev.justshootcamera.domain.model.PhotoId
import dev.alexmdev.justshootcamera.presentation.gallery.GalleryUiState
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GalleryFlowTest {
    @get:Rule
    val compose = createComposeRule()

    private val photos = List(120) { index ->
        GalleryPhoto(PhotoId("photo-$index"), takenAtMillis = 120L - index)
    }

    @Test
    fun tappingAScrolledThumbnailOpensThatPhotoAndSystemBackRestoresTheGridThenCamera() {
        compose.setContent {
            App(
                cameraDestination = { openGallery, _ ->
                    Button(onClick = checkNotNull(openGallery)) { Text("Open gallery") }
                },
                galleryDestination = { openPhoto ->
                    GalleryScreen(
                        state = GalleryUiState.Photos(photos),
                        onPhotoSelected = openPhoto,
                        thumbnail = { photo -> Text(photo.id.value) },
                    )
                },
                photoViewerDestination = { photoId ->
                    GalleryPhotoPager(photoId, GalleryUiState.Photos(photos)) { Text("Viewing ${it.value}") }
                },
            )
        }

        compose.onNodeWithText("Open gallery").performClick()
        compose.onNodeWithTag("gallery-grid").performScrollToIndex(60)
        val thumbnail = compose.onNodeWithText("photo-60").assertIsDisplayed()
        val previousTop = thumbnail.fetchSemanticsNode().boundsInRoot.top
        thumbnail.performTouchInput { click() }
        compose.onNodeWithText("Viewing photo-60").assertIsDisplayed()
        compose.onNodeWithTag("gallery-photo-pager").performTouchInput { swipeLeft() }
        compose.onNodeWithText("Viewing photo-61").assertIsDisplayed()

        pressBack()
        thumbnail.assertIsDisplayed()
        assertEquals(previousTop, thumbnail.fetchSemanticsNode().boundsInRoot.top, absoluteTolerance = 1f)

        pressBack()
        compose.onNodeWithText("Open gallery").assertIsDisplayed()

        compose.onNodeWithText("Open gallery").performClick()
        compose.onNodeWithText("Back").performClick()
        compose.onNodeWithText("Open gallery").assertIsDisplayed()
    }

    @Test
    fun predictiveBackPreviewsCameraWithoutCommittingUntilGestureCompletes() {
        val gesture = DirectNavigationEventInput()
        compose.setContent {
            val dispatcher = checkNotNull(LocalNavigationEventDispatcherOwner.current).navigationEventDispatcher
            DisposableEffect(dispatcher) {
                dispatcher.addInput(gesture)
                onDispose { dispatcher.removeInput(gesture) }
            }
            App(
                cameraDestination = { openGallery, isCurrent ->
                    if (isCurrent) {
                        Button(onClick = checkNotNull(openGallery)) { Text("Open gallery") }
                    } else {
                        Text("Camera preview")
                    }
                },
                galleryDestination = { Text("Gallery contents") },
                photoViewerDestination = {},
            )
        }

        compose.onNodeWithText("Open gallery").performClick()
        compose.onNodeWithText("Gallery contents").assertIsDisplayed()
        fun startGesture() = compose.runOnIdle {
            gesture.backStarted(NavigationEvent(swipeEdge = NavigationEvent.EDGE_LEFT))
            gesture.backProgressed(NavigationEvent(swipeEdge = NavigationEvent.EDGE_LEFT, progress = 0.6f))
        }

        startGesture()
        compose.onNodeWithText("Camera preview").assertExists()
        compose.onNodeWithText("Open gallery").assertDoesNotExist()
        compose.runOnIdle { gesture.backCancelled() }
        compose.onNodeWithText("Gallery contents").assertIsDisplayed()
        compose.onNodeWithText("Camera preview").assertDoesNotExist()

        startGesture()
        compose.onNodeWithText("Camera preview").assertExists()
        compose.runOnIdle { gesture.backCompleted() }
        compose.onNodeWithText("Open gallery").assertIsDisplayed()
        compose.onNodeWithText("Gallery contents").assertDoesNotExist()
    }

    @Test
    fun bottomBannerHasItsOwnRowAndTheGridReclaimsTheSpaceWhenItIsUnavailable() {
        val bannerAvailable = mutableStateOf(true)
        compose.setContent {
            GalleryScreen(
                state = GalleryUiState.Photos(photos),
                onPhotoSelected = {},
                thumbnail = { photo -> Text(photo.id.value) },
                banner = {
                    if (bannerAvailable.value) {
                        Box(Modifier.size(width = 320.dp, height = 50.dp).testTag("test-banner"))
                    }
                },
            )
        }

        val grid = compose.onNodeWithTag("gallery-grid").assertIsDisplayed()
        val banner = compose.onNodeWithTag("test-banner").assertIsDisplayed()
        val gridWithBanner = grid.fetchSemanticsNode().boundsInRoot
        val bannerBounds = banner.fetchSemanticsNode().boundsInRoot
        assertTrue(gridWithBanner.bottom <= bannerBounds.top, "The grid overlaps the banner")
        grid.performScrollToIndex(photos.lastIndex)
        compose.onNodeWithText(photos.last().id.value).assertIsDisplayed()

        compose.runOnIdle { bannerAvailable.value = false }
        banner.assertDoesNotExist()
        val expandedGrid = grid.fetchSemanticsNode().boundsInRoot
        assertTrue(expandedGrid.bottom >= bannerBounds.bottom, "The grid did not reclaim the banner row")
        compose.onNodeWithText(photos.last().id.value).assertIsDisplayed()
    }
}
