package dev.alexmdev.justshootcamera.ui.camera

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.alexmdev.justshootcamera.domain.model.CameraLightingState
import dev.alexmdev.justshootcamera.domain.model.PhotoResolutionPreset
import dev.alexmdev.justshootcamera.presentation.camera.CameraAvailability
import dev.alexmdev.justshootcamera.presentation.camera.CameraCaptureStatus
import dev.alexmdev.justshootcamera.presentation.camera.CameraUiState
import dev.alexmdev.justshootcamera.presentation.camera.nextCameraPreset

@Composable
fun CameraPlaceholder() {
    var preset by remember { mutableStateOf(PhotoResolutionPreset.MEDIUM) }
    CameraScreen(
        uiState = CameraUiState(
            selectedPreset = preset,
            cameraAvailability = CameraAvailability.Unavailable,
            captureStatus = CameraCaptureStatus.Idle,
            lighting = CameraLightingState.Unavailable,
            isChangingLightingMode = false,
            lightingChangeFailed = false,
        ),
        onPresetCycleRequested = { preset = preset.nextCameraPreset() },
        onLightingModeCycleRequested = {},
        onCaptureRequested = {},
        onPermissionRequested = {},
        onRetry = null,
        previewContent = {},
    )
}
