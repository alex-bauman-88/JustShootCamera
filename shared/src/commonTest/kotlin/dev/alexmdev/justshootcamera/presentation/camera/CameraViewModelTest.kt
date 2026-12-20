package dev.alexmdev.justshootcamera.presentation.camera

import androidx.lifecycle.viewModelScope
import dev.alexmdev.justshootcamera.domain.gateway.GalleryPhotoSource
import dev.alexmdev.justshootcamera.domain.gateway.fake.FakeCameraGateway
import dev.alexmdev.justshootcamera.domain.model.CameraLightingState
import dev.alexmdev.justshootcamera.domain.model.CapturePhotoError
import dev.alexmdev.justshootcamera.domain.model.CapturePhotoResult
import dev.alexmdev.justshootcamera.domain.model.GalleryPhoto
import dev.alexmdev.justshootcamera.domain.model.LightingMode
import dev.alexmdev.justshootcamera.domain.model.PhotoId
import dev.alexmdev.justshootcamera.domain.model.PhotoResolutionPreset
import dev.alexmdev.justshootcamera.domain.usecase.CapturePhotoUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CameraViewModelTest {

    private val viewModels = mutableListOf<CameraViewModel>()

    @BeforeTest
    fun useControlledMainDispatcher() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @AfterTest
    fun releaseViewModelsAndMainDispatcher() {
        viewModels.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    @Test
    fun initialStateExplicitlyContainsMediumInitializingAndIdle() {
        assertEquals(
            CameraUiState(
                selectedPreset = PhotoResolutionPreset.MEDIUM,
                cameraAvailability = CameraAvailability.Initializing,
                captureStatus = CameraCaptureStatus.Idle,
                lighting = CameraLightingState(supportedModes = emptySet(), activeMode = LightingMode.OFF),
                isChangingLightingMode = false,
                lightingChangeFailed = false,
            ),
            viewModel().uiState.value,
        )
    }

    @Test
    fun galleryPreviewUpdatesAfterEachSuccessfulSaveAndOnReturnToCamera() = runTest {
        val savedPhotos = mutableListOf<GalleryPhoto>()
        var nextCaptureResult: CapturePhotoResult = CapturePhotoResult.Success
        var albumReads = 0
        val gateway = FakeCameraGateway {
            if (nextCaptureResult == CapturePhotoResult.Success) {
                val timestamp = savedPhotos.size.toLong() + 1
                savedPhotos += GalleryPhoto(PhotoId("shot-$timestamp"), timestamp)
            }
            nextCaptureResult
        }
        val source = GalleryPhotoSource {
            albumReads++
            Result.success(savedPhotos.toList())
        }
        val viewModel = viewModel(gateway, source)
        viewModel.onCameraAvailabilityChanged(CameraAvailability.Ready)
        viewModel.onGalleryPreviewVisibilityChanged(true)
        runCurrent()
        assertNull(viewModel.galleryPreviewPhotoId.value)

        for (shot in 1..2) {
            viewModel.onCaptureRequested()
            runCurrent()
            assertEquals(PhotoId("shot-$shot"), viewModel.galleryPreviewPhotoId.value)
        }
        assertEquals(3, albumReads)

        nextCaptureResult = CapturePhotoResult.Failure(CapturePhotoError.CAMERA_UNAVAILABLE)
        viewModel.onCaptureRequested()
        runCurrent()
        assertEquals(3, albumReads)
        assertEquals(PhotoId("shot-2"), viewModel.galleryPreviewPhotoId.value)

        viewModel.onGalleryPreviewVisibilityChanged(false)
        savedPhotos.removeAt(1)
        viewModel.onGalleryPreviewVisibilityChanged(true)
        runCurrent()
        assertEquals(PhotoId("shot-1"), viewModel.galleryPreviewPhotoId.value)
    }

    @Test
    fun presetCycleRepeatsFromMedium() {
        val viewModel = viewModel()
        assertEquals(PhotoResolutionPreset.MEDIUM, viewModel.uiState.value.selectedPreset)

        listOf(
            PhotoResolutionPreset.HIGH,
            PhotoResolutionPreset.LOW,
            PhotoResolutionPreset.MEDIUM,
            PhotoResolutionPreset.HIGH,
            PhotoResolutionPreset.LOW,
            PhotoResolutionPreset.MEDIUM,
        ).forEach { expected ->
            viewModel.onPresetCycleRequested()
            assertEquals(expected, viewModel.uiState.value.selectedPreset)
        }
    }

    @Test
    fun lightCycleIncludesOffAndSkipsUnavailableModes() = runTest {
        listOf(
            emptyList(),
            listOf(LightingMode.FLASH),
            listOf(LightingMode.TORCH),
            listOf(LightingMode.FLASH, LightingMode.TORCH),
        ).forEach { supported ->
            val gateway = FakeCameraGateway { CapturePhotoResult.Success }
            gateway.lightingState.value = CameraLightingState(supported.toSet(), LightingMode.OFF)
            val viewModel = viewModel(gateway)
            viewModel.onCameraAvailabilityChanged(CameraAvailability.Ready)
            val cycle = supported + LightingMode.OFF

            cycle.forEach { expected ->
                viewModel.onLightingModeCycleRequested()
                viewModel.onLightingModeCycleRequested()
                runCurrent()
                assertEquals(expected, viewModel.uiState.value.lighting.activeMode)
            }

            assertEquals(if (supported.isEmpty()) emptyList() else cycle, gateway.requestedLightingModes)
        }
    }

    @Test
    fun availabilityTransitionsPreservePresetAndCaptureStatus() {
        val viewModel = viewModel()
        viewModel.onPresetSelected(PhotoResolutionPreset.HIGH)

        CameraAvailability.entries.forEach { availability ->
            viewModel.onCameraAvailabilityChanged(availability)

            assertEquals(availability, viewModel.uiState.value.cameraAvailability)
            assertEquals(PhotoResolutionPreset.HIGH, viewModel.uiState.value.selectedPreset)
            assertEquals(CameraCaptureStatus.Idle, viewModel.uiState.value.captureStatus)
        }
    }

    @Test
    fun shutterIsIgnoredInEveryStateOtherThanReady() = runTest {
        val gateway = FakeCameraGateway { CapturePhotoResult.Success }
        val viewModel = viewModel(gateway)

        CameraAvailability.entries.filter { it != CameraAvailability.Ready }.forEach { availability ->
            viewModel.onCameraAvailabilityChanged(availability)
            viewModel.onCaptureRequested()
            runCurrent()

            assertEquals(CameraCaptureStatus.Idle, viewModel.uiState.value.captureStatus)
        }

        assertTrue(gateway.requestedCaptures.isEmpty())
    }

    @Test
    fun selectingEachPresetUpdatesUiStateWithoutCapturing() {
        val gateway = FakeCameraGateway { CapturePhotoResult.Success }
        val viewModel = viewModel(gateway)

        PhotoResolutionPreset.entries.forEach { preset ->
            viewModel.onPresetSelected(preset)
            assertEquals(preset, viewModel.uiState.value.selectedPreset)
        }

        assertTrue(gateway.requestedCaptures.isEmpty())
    }

    @Test
    fun capturePassesDefaultJpegQualityForEachPreset() = runTest {
        val gateway = FakeCameraGateway { CapturePhotoResult.Success }
        val viewModel = viewModel(gateway)
        viewModel.onCameraAvailabilityChanged(CameraAvailability.Ready)

        PhotoResolutionPreset.entries.forEach { preset ->
            viewModel.onPresetSelected(preset)
            viewModel.onCaptureRequested()
            runCurrent()
        }

        assertEquals(
            listOf(
                PhotoResolutionPreset.LOW to 50,
                PhotoResolutionPreset.MEDIUM to 80,
                PhotoResolutionPreset.HIGH to 98,
            ),
            gateway.requestedCaptures,
        )
    }

    @Test
    fun rapidRepeatedShutterPressesStartOneCaptureWithTheOriginalPreset() = runTest {
        val completion = CompletableDeferred<CapturePhotoResult>()
        val gateway = FakeCameraGateway { completion.await() }
        val viewModel = viewModel(gateway)
        viewModel.onCameraAvailabilityChanged(CameraAvailability.Ready)
        viewModel.onPresetSelected(PhotoResolutionPreset.LOW)

        viewModel.onCaptureRequested()
        viewModel.onCaptureRequested()
        viewModel.onPresetSelected(PhotoResolutionPreset.HIGH)
        runCurrent()
        viewModel.onCaptureRequested()
        runCurrent()

        assertEquals(CameraCaptureStatus.InProgress, viewModel.uiState.value.captureStatus)
        assertEquals(listOf(PhotoResolutionPreset.LOW to 50), gateway.requestedCaptures)
        assertEquals(PhotoResolutionPreset.HIGH, viewModel.uiState.value.selectedPreset)

        completion.complete(CapturePhotoResult.Success)
        runCurrent()

        assertEquals(
            CameraCaptureStatus.Completed(CapturePhotoResult.Success),
            viewModel.uiState.value.captureStatus,
        )
    }

    @Test
    fun successIsPublishedOnlyAfterTheGatewayCompletes() = runTest {
        val completion = CompletableDeferred<CapturePhotoResult>()
        val viewModel = viewModel(FakeCameraGateway { completion.await() })
        viewModel.onCameraAvailabilityChanged(CameraAvailability.Ready)

        viewModel.onCaptureRequested()
        runCurrent()
        assertEquals(CameraCaptureStatus.InProgress, viewModel.uiState.value.captureStatus)

        completion.complete(CapturePhotoResult.Success)
        runCurrent()
        assertEquals(
            CameraCaptureStatus.Completed(CapturePhotoResult.Success),
            viewModel.uiState.value.captureStatus,
        )
    }

    @Test
    fun clearingCaptureFeedbackKeepsAnActiveCaptureAndTheSelectedPreset() = runTest {
        val completion = CompletableDeferred<CapturePhotoResult>()
        val viewModel = viewModel(FakeCameraGateway { completion.await() })
        viewModel.onCameraAvailabilityChanged(CameraAvailability.Ready)
        viewModel.onPresetSelected(PhotoResolutionPreset.HIGH)
        viewModel.onCaptureRequested()

        viewModel.clearCaptureResult()
        assertEquals(CameraCaptureStatus.InProgress, viewModel.uiState.value.captureStatus)

        completion.complete(CapturePhotoResult.Success)
        runCurrent()
        viewModel.clearCaptureResult()
        assertEquals(CameraCaptureStatus.Idle, viewModel.uiState.value.captureStatus)
        assertEquals(PhotoResolutionPreset.HIGH, viewModel.uiState.value.selectedPreset)
    }

    @Test
    fun everyCaptureFailureIsPreservedWithoutReportingSuccess() = runTest {
        CapturePhotoError.entries.forEach { error ->
            val failure = CapturePhotoResult.Failure(error)
            val viewModel = viewModel(FakeCameraGateway { failure })
            viewModel.onCameraAvailabilityChanged(CameraAvailability.Ready)

            viewModel.onCaptureRequested()
            runCurrent()

            assertEquals(CameraCaptureStatus.Completed(failure), viewModel.uiState.value.captureStatus)
        }
    }

    @Test
    fun completionDoesNotMakeABackgroundedCameraReady() = runTest {
        val completion = CompletableDeferred<CapturePhotoResult>()
        val gateway = FakeCameraGateway { completion.await() }
        val viewModel = viewModel(gateway)
        viewModel.onCameraAvailabilityChanged(CameraAvailability.Ready)
        viewModel.onCaptureRequested()
        runCurrent()

        viewModel.onCameraAvailabilityChanged(CameraAvailability.Paused)
        completion.complete(CapturePhotoResult.Success)
        runCurrent()
        viewModel.onCaptureRequested()
        runCurrent()

        assertEquals(CameraAvailability.Paused, viewModel.uiState.value.cameraAvailability)
        assertEquals(CameraCaptureStatus.Completed(CapturePhotoResult.Success), viewModel.uiState.value.captureStatus)
        assertEquals(listOf(PhotoResolutionPreset.MEDIUM to 80), gateway.requestedCaptures)
    }

    @Test
    fun readyCameraOffersOnlyItsSupportedLightingModesAndCanStillTakePhotos() = runTest {
        val capabilities = listOf(
            emptySet(),
            setOf(LightingMode.FLASH),
            setOf(LightingMode.TORCH),
            setOf(LightingMode.FLASH, LightingMode.TORCH),
        )
        for (supportedModes in capabilities) {
            val gateway = gatewayWithLighting(supportedModes)
            val viewModel = viewModel(gateway)
            viewModel.onCameraAvailabilityChanged(CameraAvailability.Ready)
            runCurrent()

            assertEquals(supportedModes, viewModel.uiState.value.lighting.supportedModes)
            assertEquals(LightingMode.OFF, viewModel.uiState.value.lighting.activeMode)

            (setOf(LightingMode.FLASH, LightingMode.TORCH) - supportedModes)
                .forEach(viewModel::onLightingModeSelected)
            viewModel.onCaptureRequested()
            runCurrent()

            assertTrue(gateway.requestedLightingModes.isEmpty())
            assertEquals(listOf(PhotoResolutionPreset.MEDIUM to 80), gateway.requestedCaptures)
        }
    }

    @Test
    fun modeChangeWaitsForConfirmationAndBlocksShutterAndOtherModeRequests() = runTest {
        val gateway = gatewayWithLighting()
        val completion = CompletableDeferred<Unit>()
        gateway.changeLightingBehavior = { mode ->
            completion.await()
            gateway.lightingState.value = gateway.lightingState.value.copy(activeMode = mode)
            true
        }
        val viewModel = viewModel(gateway)
        viewModel.onCameraAvailabilityChanged(CameraAvailability.Ready)
        runCurrent()

        viewModel.onLightingModeSelected(LightingMode.TORCH)
        viewModel.onCaptureRequested()
        viewModel.onLightingModeSelected(LightingMode.FLASH)
        runCurrent()

        assertTrue(viewModel.uiState.value.isChangingLightingMode)
        assertEquals(LightingMode.OFF, viewModel.uiState.value.lighting.activeMode)
        assertEquals(listOf(LightingMode.TORCH), gateway.requestedLightingModes)
        assertTrue(gateway.requestedCaptures.isEmpty())

        completion.complete(Unit)
        runCurrent()

        assertFalse(viewModel.uiState.value.isChangingLightingMode)
        assertEquals(LightingMode.TORCH, viewModel.uiState.value.lighting.activeMode)
        viewModel.onCaptureRequested()
        runCurrent()
        assertEquals(listOf(PhotoResolutionPreset.MEDIUM to 80), gateway.requestedCaptures)
        assertEquals(LightingMode.TORCH, viewModel.uiState.value.lighting.activeMode)
    }

    @Test
    fun lightingModeCannotChangeUntilThePhotoIsSaved() = runTest {
        val completion = CompletableDeferred<CapturePhotoResult>()
        val gateway = gatewayWithLighting().apply { capturePhotoBehavior = { completion.await() } }
        val viewModel = viewModel(gateway)
        viewModel.onCameraAvailabilityChanged(CameraAvailability.Ready)
        runCurrent()

        viewModel.onCaptureRequested()
        viewModel.onLightingModeSelected(LightingMode.FLASH)
        runCurrent()

        assertEquals(CameraCaptureStatus.InProgress, viewModel.uiState.value.captureStatus)
        assertTrue(gateway.requestedLightingModes.isEmpty())

        completion.complete(CapturePhotoResult.Success)
        runCurrent()
        viewModel.onLightingModeSelected(LightingMode.FLASH)
        runCurrent()

        assertEquals(listOf(LightingMode.FLASH), gateway.requestedLightingModes)
        assertEquals(LightingMode.FLASH, viewModel.uiState.value.lighting.activeMode)
    }

    @Test
    fun rejectedModeChangeShowsTheActualModeAndAllowsRetryAndCapture() = runTest {
        val gateway = gatewayWithLighting()
        val viewModel = viewModel(gateway)
        viewModel.onCameraAvailabilityChanged(CameraAvailability.Ready)
        runCurrent()
        viewModel.onLightingModeSelected(LightingMode.TORCH)
        runCurrent()

        gateway.changeLightingBehavior = {
            gateway.lightingState.value = gateway.lightingState.value.copy(activeMode = LightingMode.OFF)
            false
        }
        viewModel.onLightingModeSelected(LightingMode.FLASH)
        runCurrent()

        assertTrue(viewModel.uiState.value.lightingChangeFailed)
        assertFalse(viewModel.uiState.value.isChangingLightingMode)
        assertEquals(LightingMode.OFF, viewModel.uiState.value.lighting.activeMode)

        viewModel.onLightingModeSelected(LightingMode.OFF)
        viewModel.onCaptureRequested()
        runCurrent()
        assertEquals(listOf(LightingMode.TORCH, LightingMode.FLASH), gateway.requestedLightingModes)
        assertEquals(listOf(PhotoResolutionPreset.MEDIUM to 80), gateway.requestedCaptures)

        viewModel.onLightingModeSelected(LightingMode.FLASH)
        runCurrent()
        assertEquals(
            listOf(LightingMode.TORCH, LightingMode.FLASH, LightingMode.FLASH),
            gateway.requestedLightingModes,
        )
    }

    @Test
    fun lateTorchConfirmationDoesNotRestoreTorchAfterCameraAccessStops() = runTest {
        val stoppedStates = listOf(
            CameraAvailability.Paused,
            CameraAvailability.PermissionDenied,
            CameraAvailability.Unavailable,
        )
        for (stoppedState in stoppedStates) {
            val gateway = gatewayWithLighting()
            val completion = CompletableDeferred<Boolean>()
            gateway.changeLightingBehavior = { completion.await() }
            val viewModel = viewModel(gateway)
            viewModel.onCameraAvailabilityChanged(CameraAvailability.Ready)
            runCurrent()

            viewModel.onLightingModeSelected(LightingMode.TORCH)
            runCurrent()
            assertTrue(viewModel.uiState.value.isChangingLightingMode)

            viewModel.onCameraAvailabilityChanged(stoppedState)
            runCurrent()
            viewModel.onCameraAvailabilityChanged(CameraAvailability.Ready)
            runCurrent()
            completion.complete(true)
            runCurrent()

            assertEquals(LightingMode.OFF, viewModel.uiState.value.lighting.activeMode)
            assertFalse(viewModel.uiState.value.isChangingLightingMode)
            assertFalse(viewModel.uiState.value.lightingChangeFailed)
            assertEquals(listOf(LightingMode.TORCH), gateway.requestedLightingModes)
        }
    }

    @Test
    fun returningToTheSameCameraKeepsFlashButDoesNotRestoreTorch() = runTest {
        val gateway = gatewayWithLighting()
        val viewModel = viewModel(gateway)
        viewModel.onCameraAvailabilityChanged(CameraAvailability.Ready)
        runCurrent()

        viewModel.onLightingModeSelected(LightingMode.FLASH)
        runCurrent()
        viewModel.onCameraAvailabilityChanged(CameraAvailability.Paused)
        runCurrent()
        viewModel.onCameraAvailabilityChanged(CameraAvailability.Ready)
        runCurrent()
        assertEquals(LightingMode.FLASH, viewModel.uiState.value.lighting.activeMode)

        viewModel.onLightingModeSelected(LightingMode.TORCH)
        runCurrent()
        viewModel.onCameraAvailabilityChanged(CameraAvailability.Paused)
        gateway.lightingState.value = gateway.lightingState.value.copy(activeMode = LightingMode.OFF)
        runCurrent()
        viewModel.onCameraAvailabilityChanged(CameraAvailability.Ready)
        runCurrent()
        assertEquals(LightingMode.OFF, viewModel.uiState.value.lighting.activeMode)

        viewModel.onLightingModeSelected(LightingMode.TORCH)
        runCurrent()
        assertEquals(LightingMode.TORCH, viewModel.uiState.value.lighting.activeMode)
        assertEquals(
            listOf(LightingMode.FLASH, LightingMode.TORCH, LightingMode.TORCH),
            gateway.requestedLightingModes,
        )
    }

    private fun gatewayWithLighting(
        supportedModes: Set<LightingMode> = setOf(LightingMode.FLASH, LightingMode.TORCH),
    ) = FakeCameraGateway { CapturePhotoResult.Success }.apply {
        lightingState.value = lightingState.value.copy(supportedModes = supportedModes)
    }

    private fun viewModel(
        gateway: FakeCameraGateway = FakeCameraGateway { CapturePhotoResult.Success },
        galleryPhotoSource: GalleryPhotoSource? = null,
    ): CameraViewModel = CameraViewModel(
        capturePhotoUseCase = CapturePhotoUseCase(gateway),
        cameraGateway = gateway,
        initialPreset = PhotoResolutionPreset.MEDIUM,
        galleryPhotoSource = galleryPhotoSource,
    ).also { viewModels += it }
}
