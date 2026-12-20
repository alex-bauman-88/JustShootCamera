package dev.alexmdev.justshootcamera.presentation.camera

import androidx.lifecycle.viewModelScope
import dev.alexmdev.justshootcamera.domain.gateway.fake.FakeCameraGateway
import dev.alexmdev.justshootcamera.domain.model.CapturePhotoResult
import dev.alexmdev.justshootcamera.domain.model.LightingMode
import dev.alexmdev.justshootcamera.domain.model.PhotoResolutionPreset
import dev.alexmdev.justshootcamera.domain.usecase.CapturePhotoUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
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
class PreviewFocusControllerTest {
    private val edge = PreviewPoint(0.94f, 0.25f)
    private val center = PreviewPoint(0.5f, 0.5f)
    private val gateway = FakeCameraGateway { CapturePhotoResult.Success }
    private lateinit var viewModel: CameraViewModel
    private val requests = mutableListOf<Request>()
    private val messages = mutableListOf<String>()
    private var releases = 0

    @BeforeTest
    fun openCamera() {
        Dispatchers.setMain(StandardTestDispatcher())
        viewModel = CameraViewModel(CapturePhotoUseCase(gateway), gateway, PhotoResolutionPreset.MEDIUM)
        viewModel.onCameraAvailabilityChanged(CameraAvailability.Ready)
    }

    @AfterTest
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun tapShowsFeedbackForOneSecondButRestoresAutofocusFiveSecondsFromTheTap() = runTest {
        val focus = controller()
        runCurrent()
        assertNull(focus.indicator.value)
        assertTrue(requests.isEmpty())

        focus.onTap(edge)
        runCurrent()
        val request = requests.single()
        assertEquals(edge, request.point)
        assertFalse(request.lock)
        assertEquals(FocusIndicator.Focusing(edge), focus.indicator.value)

        advanceTimeBy(2_000)
        reply(FocusResult.Focused)
        assertEquals(FocusIndicator.Focused(edge), focus.indicator.value)
        advanceTimeBy(800)
        assertEquals(FocusIndicator.Focused(edge), focus.indicator.value)
        advanceTimeBy(400)
        assertNull(focus.indicator.value)

        advanceTimeBy(4_999 - testScheduler.currentTime)
        runCurrent()
        assertEquals(0, releases)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, releases)
        assertTrue(messages.isEmpty())
    }

    @Test
    fun newTapReplacesTheTargetAndIgnoresThePreviousResultAndDeadline() = runTest {
        val focus = controller()
        focus.onTap(edge)
        runCurrent()
        advanceTimeBy(4_500)
        val secondTapTime = testScheduler.currentTime
        focus.onTap(center)
        runCurrent()
        assertEquals(listOf(edge, center), requests.map { it.point })
        val releasesAtSecondTap = releases
        reply(FocusResult.Focused)
        reply(FocusResult.Failed, requests.first())

        advanceTimeBy(600)
        assertEquals(FocusIndicator.Focused(center), focus.indicator.value)
        assertEquals(releasesAtSecondTap, releases)
        advanceTimeBy(secondTapTime + 4_999 - testScheduler.currentTime)
        runCurrent()
        assertEquals(releasesAtSecondTap, releases)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(releasesAtSecondTap + 1, releases)
    }

    @Test
    fun aTapOnTheSamePointSupersedesAPendingLock() = runTest {
        val focus = controller()
        focus.onLongPress(edge)
        runCurrent()
        focus.onTap(edge)
        runCurrent()
        assertEquals(listOf(true, false), requests.map { it.lock })

        val releasesAtTap = releases
        reply(FocusResult.Locked, requests.first())
        assertEquals(FocusIndicator.Focusing(edge), focus.indicator.value)
        reply(FocusResult.Focused)
        assertEquals(FocusIndicator.Focused(edge), focus.indicator.value)
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(releasesAtTap + 1, releases)
        assertNull(focus.indicator.value)
    }

    @Test
    fun anUnfinishedScanExpiresAndItsLateSuccessCannotBringTheFrameBack() = runTest {
        val focus = controller()
        focus.onTap(edge)
        runCurrent()
        assertEquals(FocusIndicator.Focusing(edge), focus.indicator.value)

        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(1, releases)
        assertNull(focus.indicator.value)
        reply(FocusResult.Focused)
        assertNull(focus.indicator.value)
        assertTrue(messages.isEmpty())
    }

    @Test
    fun longPressSurvivesAnEarlierTapFadeAndTimeoutAndMultiplePhotos() = runTest {
        val focus = controller()
        focus.onTap(edge)
        runCurrent()
        reply(FocusResult.Focused)
        advanceTimeBy(300)

        focus.onLongPress(center)
        runCurrent()
        val lock = requests.last()
        assertTrue(lock.lock)
        assertEquals(center, lock.point)
        assertEquals(FocusIndicator.Focusing(center), focus.indicator.value)
        reply(FocusResult.Locked)
        val releasesAtLock = releases
        repeat(2) {
            advanceTimeBy(6_000)
            viewModel.onCaptureRequested()
            runCurrent()
            assertEquals(FocusIndicator.Locked(center), focus.indicator.value)
            assertEquals(releasesAtLock, releases)
        }
        assertEquals(2, gateway.requestedCaptures.size)
        assertEquals(2, requests.size)
    }

    @Test
    fun movingTheLockAndReturningToATimedTapReleaseBothLocksBeforeEachRequest() = runTest {
        val focus = controller()
        focus.onLongPress(edge)
        runCurrent()
        reply(FocusResult.Locked)

        focus.onLongPress(center)
        runCurrent()
        val moved = requests[1]
        assertTrue(moved.lock)
        assertEquals(1, moved.releasesBeforeStart)
        reply(FocusResult.Locked)
        assertEquals(FocusIndicator.Locked(center), focus.indicator.value)

        focus.onTap(edge)
        runCurrent()
        val tap = requests[2]
        assertFalse(tap.lock)
        assertEquals(2, tap.releasesBeforeStart)
        reply(FocusResult.Focused)
        assertEquals(FocusIndicator.Focused(edge), focus.indicator.value)
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(3, releases)
        assertNull(focus.indicator.value)
    }

    @Test
    fun failedOrPartialLockIsReleasedAndShowsBriefFailureFeedback() = runTest {
        val focus = controller()
        for (result in listOf(FocusResult.Failed, FocusResult.Focused)) {
            focus.onLongPress(edge)
            runCurrent()
            val releasesBeforeResult = releases
            reply(result)
            assertEquals(releasesBeforeResult + 1, releases)
            assertEquals(FocusIndicator.Failed(edge), focus.indicator.value)
            assertTrue(messages.isEmpty())
            advanceTimeBy(1_200)
            assertNull(focus.indicator.value)
        }
    }

    @Test
    fun shutterWorksDuringAFocusAttemptAndAfterFailureWithoutASnackbar() = runTest {
        val focus = controller()
        focus.onTap(center)
        runCurrent()
        viewModel.onCaptureRequested()
        runCurrent()
        assertEquals(1, gateway.requestedCaptures.size)

        reply(FocusResult.Failed)
        assertEquals(FocusIndicator.Failed(center), focus.indicator.value)
        viewModel.onCaptureRequested()
        runCurrent()
        assertEquals(2, gateway.requestedCaptures.size)
        assertTrue(messages.isEmpty())
        advanceTimeBy(1_200)
        assertNull(focus.indicator.value)
    }

    @Test
    fun openingSavingAndSwitchingLightsIgnoreBothGesturesWithoutReplayingThem() = runTest {
        val focus = controller()
        fun tryBothGestures() {
            focus.onTap(edge)
            focus.onLongPress(center)
            runCurrent()
            assertTrue(requests.isEmpty())
            assertNull(focus.indicator.value)
        }

        viewModel.onCameraAvailabilityChanged(CameraAvailability.Initializing)
        tryBothGestures()
        val lighting = gateway.lightingState
        lighting.value = lighting.value.copy(supportedModes = setOf(LightingMode.TORCH))
        viewModel.onCameraAvailabilityChanged(CameraAvailability.Ready)
        val lightApplied = CompletableDeferred<Boolean>()
        gateway.changeLightingBehavior = { lightApplied.await() }
        viewModel.onLightingModeSelected(LightingMode.TORCH)
        assertTrue(viewModel.uiState.value.isChangingLightingMode)
        tryBothGestures()
        lightApplied.complete(true)
        runCurrent()

        val saved = CompletableDeferred<CapturePhotoResult>()
        gateway.capturePhotoBehavior = { saved.await() }
        viewModel.onCaptureRequested()
        assertEquals(CameraCaptureStatus.InProgress, viewModel.uiState.value.captureStatus)
        tryBothGestures()
        saved.complete(CapturePhotoResult.Success)
        runCurrent()
        assertTrue(requests.isEmpty())
        assertTrue(messages.isEmpty())
        focus.onTap(edge)
        runCurrent()
        assertEquals(edge, requests.single().point)
    }

    @Test
    fun eachUnsupportedGestureExplainsItsOwnLimitationOncePerSession() = runTest {
        val focus = controller()
        repeat(2) {
            focus.onTap(edge)
            runCurrent()
            reply(FocusResult.NoAutofocus)
            assertNull(focus.indicator.value)
            focus.onLongPress(center)
            runCurrent()
            reply(FocusResult.LockUnsupported)
            assertNull(focus.indicator.value)
        }
        val autofocusMessage = "Autofocus is not supported by this camera."
        assertEquals(
            listOf(autofocusMessage, "Focus and exposure lock is not supported by this camera."),
            messages,
        )
        viewModel.onCaptureRequested()
        runCurrent()
        assertEquals(1, gateway.requestedCaptures.size)

        focus.close()
        val reopened = controller()
        reopened.onTap(center)
        runCurrent()
        reply(FocusResult.NoAutofocus)
        assertEquals(3, messages.size)
        assertEquals(autofocusMessage, messages.last())
    }

    @Test
    fun autofocusWithoutPointSelectionHasItsOwnMessageAndNeverShowsSuccess() = runTest {
        val focus = controller()
        repeat(2) {
            focus.onTap(center)
            runCurrent()
            reply(FocusResult.PointUnsupported)
            assertNull(focus.indicator.value)
        }
        assertEquals(listOf("Tap to focus is not supported by this camera."), messages)
    }

    @Test
    fun backgroundingReleasesTheLockAndReturningStartsUnlocked() = runTest {
        val focus = controller()
        focus.onLongPress(edge)
        runCurrent()
        reply(FocusResult.Locked)
        assertEquals(FocusIndicator.Locked(edge), focus.indicator.value)

        viewModel.onCameraAvailabilityChanged(CameraAvailability.Paused)
        runCurrent()
        assertEquals(1, releases)
        assertNull(focus.indicator.value)
        viewModel.onCameraAvailabilityChanged(CameraAvailability.Ready)
        runCurrent()
        assertNull(focus.indicator.value)
        assertEquals(1, requests.size)
    }

    @Test
    fun losingAccessInvalidatesPendingResultsAndTheOldTimerEvenAtTheSamePoint() = runTest {
        val focus = controller()
        focus.onTap(edge)
        runCurrent()
        viewModel.onCameraAvailabilityChanged(CameraAvailability.PermissionDenied)
        runCurrent()
        assertEquals(1, releases)
        assertNull(focus.indicator.value)
        viewModel.onCameraAvailabilityChanged(CameraAvailability.Ready)
        runCurrent()
        focus.onLongPress(edge)
        runCurrent()
        reply(FocusResult.Locked)
        reply(FocusResult.Failed, requests.first())
        advanceTimeBy(6_000)
        assertEquals(1, releases)
        assertEquals(FocusIndicator.Locked(edge), focus.indicator.value)
    }

    @Test
    fun closingThePreviewDiscardsALateLockConfirmation() = runTest {
        val focus = controller()
        focus.onLongPress(edge)
        runCurrent()
        focus.close()
        reply(FocusResult.Locked)
        assertNull(focus.indicator.value)
        assertEquals(1, releases)
        assertTrue(messages.isEmpty())
    }

    private class Request(val point: PreviewPoint, val lock: Boolean, val releasesBeforeStart: Int) {
        val result = CompletableDeferred<FocusResult>()
    }

    private suspend fun requestFocus(point: PreviewPoint, lock: Boolean): FocusResult {
        val request = Request(point, lock, releases)
        requests += request
        return request.result.await()
    }

    private fun TestScope.reply(result: FocusResult, request: Request = requests.last()) {
        assertTrue(request.result.complete(result), "Expected a new focus request")
        runCurrent()
    }

    private fun TestScope.controller() = PreviewFocusController(
        scope = backgroundScope,
        cameraState = viewModel.uiState,
        requestFocus = ::requestFocus,
        cancelFocus = { releases += 1 },
        showMessage = { message: String -> messages += message },
    )
}
