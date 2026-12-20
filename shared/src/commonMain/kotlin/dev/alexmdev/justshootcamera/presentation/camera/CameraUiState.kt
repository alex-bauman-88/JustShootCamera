package dev.alexmdev.justshootcamera.presentation.camera

import dev.alexmdev.justshootcamera.domain.model.CameraLightingState
import dev.alexmdev.justshootcamera.domain.model.CapturePhotoResult
import dev.alexmdev.justshootcamera.domain.model.PhotoResolutionPreset

data class CameraUiState(
    val selectedPreset: PhotoResolutionPreset,
    val cameraAvailability: CameraAvailability,
    val captureStatus: CameraCaptureStatus,
    val lighting: CameraLightingState,
    val isChangingLightingMode: Boolean,
    val lightingChangeFailed: Boolean,
) {
    internal val canOperateCamera: Boolean
        get() = cameraAvailability == CameraAvailability.Ready &&
            captureStatus != CameraCaptureStatus.InProgress &&
            !isChangingLightingMode
}

// Camera unavailability must preserve the result of a completed capture.
enum class CameraAvailability {
    Initializing,
    Ready,
    PermissionDenied,
    Unavailable,
    Error,
    Paused,
}

sealed interface CameraCaptureStatus {

    data object Idle : CameraCaptureStatus

    data object InProgress : CameraCaptureStatus

    data class Completed(
        val result: CapturePhotoResult,
    ) : CameraCaptureStatus
}
