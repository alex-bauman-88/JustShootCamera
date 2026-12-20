package dev.alexmdev.justshootcamera.ui.camera

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import dev.alexmdev.justshootcamera.domain.model.CameraLightingState
import dev.alexmdev.justshootcamera.domain.model.LightingMode
import dev.alexmdev.justshootcamera.domain.model.PhotoResolutionPreset
import dev.alexmdev.justshootcamera.presentation.camera.CameraAvailability
import dev.alexmdev.justshootcamera.presentation.camera.CameraCaptureStatus
import dev.alexmdev.justshootcamera.presentation.camera.CameraUiState
import dev.alexmdev.justshootcamera.presentation.camera.FocusIndicator
import dev.alexmdev.justshootcamera.presentation.camera.PreviewPoint
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PreviewFocusGesturesTest {
    @get:Rule
    val compose = createComposeRule()

    private val taps = mutableListOf<Offset>()
    private val holds = mutableListOf<Offset>()
    private var photos = 0
    private var lightPresses = 0
    private var presetPresses = 0
    private var galleryPresses = 0

    @Test
    fun liftingAfterALongPressProducesNoTapAndTheNextTapStillWorks() {
        showCamera()
        val preview = compose.onNodeWithTag("preview")
        val edge = Offset(12f, 24f)
        preview.performTouchInput { longClick(edge) }
        compose.runOnIdle {
            assertEquals(listOf(edge), holds)
            assertTrue(taps.isEmpty())
        }
        preview.performTouchInput { click(edge) }
        compose.runOnIdle {
            assertEquals(listOf(edge), taps)
            assertEquals(1, holds.size)
        }
    }

    @Test
    fun touchingTheShutterTakesAPhotoWithoutSendingAPreviewGesture() {
        showCamera()
        val shutter = compose.onNodeWithContentDescription("Take photo").assertIsDisplayed()
        shutter.performTouchInput { click() }
        compose.runOnIdle { assertEquals(1, photos) }
        shutter.performTouchInput { longClick() }
        compose.runOnIdle {
            assertTrue(taps.isEmpty())
            assertTrue(holds.isEmpty())
        }
    }

    @Test
    fun cameraControlsStayInTheirCornersAndDoNotSendPreviewGestures() {
        showCamera()
        val preview = compose.onNodeWithTag("preview").fetchSemanticsNode().boundsInRoot
        val shutter = compose.onNodeWithContentDescription("Take photo").fetchSemanticsNode().boundsInRoot
        val light = compose.onNodeWithContentDescription("Camera light")
        val preset = compose.onNodeWithContentDescription("Photo resolution")
        val gallery = compose.onNodeWithContentDescription("Gallery")

        assertEquals(preview.center.x, shutter.center.x, absoluteTolerance = 1f)
        assertTrue(shutter.top >= preview.bottom)
        assertTrue(gallery.fetchSemanticsNode().boundsInRoot.center.x < shutter.center.x)
        assertTrue(light.fetchSemanticsNode().boundsInRoot.center.x < preview.center.x)
        assertTrue(preset.fetchSemanticsNode().boundsInRoot.center.x > preview.center.x)

        listOf(light, preset, gallery).forEach { it.performTouchInput { click() } }
        compose.runOnIdle {
            assertEquals(1, lightPresses)
            assertEquals(1, presetPresses)
            assertEquals(1, galleryPresses)
            assertTrue(taps.isEmpty())
            assertTrue(holds.isEmpty())
        }
    }

    @Test
    fun locationAndLightingIconsCanBeTappedIndependentlyWhenCloseTogether() {
        showCamera(withPhotoLocation = true)
        val location = compose.onNodeWithContentDescription("Photo location").assertIsDisplayed()
        val lighting = compose.onNodeWithContentDescription("Camera light").assertIsDisplayed()
        val locationBounds = location.fetchSemanticsNode().boundsInRoot
        val lightingBounds = lighting.fetchSemanticsNode().boundsInRoot

        assertTrue(locationBounds.center.x < lightingBounds.center.x)
        lighting.performTouchInput { click(Offset(width / 3f, height / 2f)) }
        compose.runOnIdle { assertEquals(1, lightPresses) }

        location.performTouchInput { click() }
        compose.onNodeWithText("Save photo location").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(1, lightPresses)
            assertTrue(taps.isEmpty())
        }
    }

    @Test
    fun lockLabelAppearsOnlyAfterConfirmationAndStaysUntilUnlock() {
        val point = PreviewPoint(0.5f, 0.5f)
        val indicator = mutableStateOf<FocusIndicator?>(FocusIndicator.Focusing(point))
        compose.setContent { PreviewFocusOverlay(indicator.value) }
        val label = compose.onNodeWithText("AE/AF LOCK")
        label.assertDoesNotExist()
        compose.runOnIdle { indicator.value = FocusIndicator.Locked(point) }
        label.assertIsDisplayed()
        compose.mainClock.advanceTimeBy(6_000)
        label.assertIsDisplayed()
        compose.runOnIdle { indicator.value = null }
        label.assertDoesNotExist()
    }

    private fun showCamera(withPhotoLocation: Boolean = false) {
        val ready = CameraUiState(
            selectedPreset = PhotoResolutionPreset.MEDIUM,
            cameraAvailability = CameraAvailability.Ready,
            captureStatus = CameraCaptureStatus.Idle,
            lighting = CameraLightingState(setOf(LightingMode.FLASH), LightingMode.OFF),
            isChangingLightingMode = false,
            lightingChangeFailed = false,
        )
        compose.setContent {
            CameraScreen(
                uiState = ready,
                onPresetCycleRequested = { presetPresses++ },
                onLightingModeCycleRequested = { lightPresses++ },
                onCaptureRequested = { photos++ },
                onPermissionRequested = {},
                onRetry = null,
                onOpenGallery = { galleryPresses++ },
                photoLocationControl = if (withPhotoLocation) {
                    { PhotoLocationControl(false, false, onEnabledChange = {}, onRequestPermission = {}) }
                } else null,
                previewContent = {
                    Box(
                        Modifier.fillMaxSize().testTag("preview").previewFocusGestures(
                            onTap = { point: Offset -> taps += point },
                            onLongPress = { point: Offset -> holds += point },
                        ),
                    )
                },
            )
        }
    }
}
