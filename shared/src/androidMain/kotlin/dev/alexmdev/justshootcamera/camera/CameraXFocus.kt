package dev.alexmdev.justshootcamera.camera

import android.hardware.camera2.CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE
import android.hardware.camera2.CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES
import android.hardware.camera2.CameraCharacteristics.CONTROL_AF_MODE_AUTO
import androidx.camera.camera2.interop.cameraCharacteristics
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraInfo
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.FocusMeteringAction.FLAG_AE
import androidx.camera.core.FocusMeteringAction.FLAG_AF
import androidx.camera.core.FocusMeteringAction.FLAG_AWB
import androidx.camera.core.MeteringPoint
import dev.alexmdev.justshootcamera.presentation.camera.FocusResult
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal data class CameraXFocusCapabilities(
    val autofocus: Boolean,
    val focusPoint: Boolean,
    val exposurePoint: Boolean,
    val whiteBalancePoint: Boolean,
    val exposureLock: Boolean,
)

internal fun CameraInfo.focusCapabilities(point: MeteringPoint): CameraXFocusCapabilities {
    // A combined query succeeds if ANY region works. Probe each one separately so a
    // working exposure meter cannot be mistaken for selectable autofocus.
    fun supports(mode: Int) = isFocusMeteringSupported(FocusMeteringAction.Builder(point, mode).build())

    // CameraX can report a successful scan on a fixed lens. Check the underlying camera's
    // ability to trigger a scan and lock exposure before trusting a combined result.
    val characteristics = cameraCharacteristics
    return CameraXFocusCapabilities(
        autofocus = characteristics[CONTROL_AF_AVAILABLE_MODES]?.contains(CONTROL_AF_MODE_AUTO) == true,
        focusPoint = supports(FLAG_AF),
        exposurePoint = supports(FLAG_AE),
        whiteBalancePoint = supports(FLAG_AWB),
        exposureLock = characteristics[CONTROL_AE_LOCK_AVAILABLE] == true,
    )
}

internal suspend fun CameraControl.requestFocus(
    point: MeteringPoint,
    lock: Boolean,
    capabilities: CameraXFocusCapabilities,
): FocusResult {
    val canFocus = capabilities.autofocus && capabilities.focusPoint
    if (lock && !(canFocus && capabilities.exposurePoint && capabilities.exposureLock)) {
        return FocusResult.LockUnsupported
    }

    val limitation = when {
        !capabilities.autofocus -> FocusResult.NoAutofocus
        !canFocus -> FocusResult.PointUnsupported
        else -> null
    }
    var regions = if (canFocus) FLAG_AF else 0
    if (capabilities.exposurePoint) regions = regions or FLAG_AE
    if (!lock && capabilities.whiteBalancePoint) regions = regions or FLAG_AWB
    if (regions == 0) return checkNotNull(limitation)

    val locks = when {
        lock -> FLAG_AF or FLAG_AE
        canFocus -> FLAG_AF
        else -> 0
    }
    val action = FocusMeteringAction.Builder(point, regions)
        .setLockingMode(locks)
        .disableAutoCancel()
        .build()

    return try {
        // CameraX 1.7 completes the action after applying its supported locks. Check
        // focus success as well, since a completed scan can leave the subject blurry.
        val result = startFocusAndMetering(action).awaitCameraResult()
        when {
            limitation != null -> limitation
            !result.isFocusSuccessful -> FocusResult.Failed
            lock -> FocusResult.Locked
            else -> FocusResult.Focused
        }
    } catch (failure: Exception) {
        currentCoroutineContext().ensureActive()
        limitation ?: FocusResult.Failed
    }
}
