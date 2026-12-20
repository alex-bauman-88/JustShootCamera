package dev.alexmdev.justshootcamera.presentation.camera

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class PreviewPoint(val x: Float, val y: Float)

internal sealed interface FocusIndicator {
    val point: PreviewPoint

    data class Focusing(override val point: PreviewPoint) : FocusIndicator
    data class Focused(override val point: PreviewPoint) : FocusIndicator
    data class Failed(override val point: PreviewPoint) : FocusIndicator
    data class Locked(override val point: PreviewPoint) : FocusIndicator
}

internal enum class FocusResult {
    Focused, Locked, Failed, NoAutofocus, PointUnsupported, LockUnsupported,
}

internal class PreviewFocusController(
    private val scope: CoroutineScope,
    private val cameraState: StateFlow<CameraUiState>,
    private val requestFocus: suspend (PreviewPoint, Boolean) -> FocusResult,
    private val cancelFocus: () -> Unit,
    private val showMessage: suspend (String) -> Unit,
) {
    private val _indicator = MutableStateFlow<FocusIndicator?>(null)
    val indicator = _indicator.asStateFlow()

    private val reported = mutableSetOf<FocusResult>()
    private var scan: Job? = null
    private var timeout: Job? = null
    private var feedback: Job? = null
    private var metering = false

    private val availability = scope.launch {
        cameraState.collect { state ->
            if (state.cameraAvailability != CameraAvailability.Ready) reset()
        }
    }

    // When the platform rotates or letterboxes the image, its camera point and the
    // indicator's position in the whole preview can differ.
    fun onTap(point: PreviewPoint, indicatorPoint: PreviewPoint = point) =
        start(point, indicatorPoint, lock = false)

    fun onLongPress(point: PreviewPoint, indicatorPoint: PreviewPoint = point) =
        start(point, indicatorPoint, lock = true)

    private fun start(point: PreviewPoint, display: PreviewPoint, lock: Boolean) {
        if (!availability.isActive || !cameraState.value.canOperateCamera) return
        reset()
        metering = true
        _indicator.value = FocusIndicator.Focusing(display)

        // The deadline includes time spent waiting for the lens. A late result must never
        // revive the frame, but a result already on screen gets its full second of feedback.
        if (!lock) {
            timeout = scope.launch {
                delay(5_000)
                scan?.cancel()
                release()
                if (_indicator.value is FocusIndicator.Focusing) _indicator.value = null
            }
        }

        scan = scope.launch {
            val result = requestFocus(point, lock)
            ensureActive()
            if (lock && result != FocusResult.Locked) release()

            when {
                result == FocusResult.Locked && lock -> _indicator.value = FocusIndicator.Locked(display)
                result == FocusResult.Focused && !lock -> showBriefly(FocusIndicator.Focused(display))
                result == FocusResult.NoAutofocus -> explain(result, "Autofocus is not supported by this camera.")
                result == FocusResult.PointUnsupported -> explain(result, "Tap to focus is not supported by this camera.")
                result == FocusResult.LockUnsupported ->
                    explain(result, "Focus and exposure lock is not supported by this camera.")
                else -> showBriefly(FocusIndicator.Failed(display))
            }
        }
    }

    private fun showBriefly(frame: FocusIndicator) {
        _indicator.value = frame
        feedback = scope.launch {
            delay(1_000)
            _indicator.value = null
        }
    }

    private fun explain(result: FocusResult, message: String) {
        _indicator.value = null
        // SnackbarHost queues different limitations. Repeated taps must not cut one short.
        if (reported.add(result)) scope.launch { showMessage(message) }
    }

    private fun release() {
        if (metering) cancelFocus()
        metering = false
    }

    private fun reset() {
        scan?.cancel()
        timeout?.cancel()
        feedback?.cancel()
        release()
        _indicator.value = null
    }

    fun close() {
        availability.cancel()
        reset()
    }
}
