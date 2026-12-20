package dev.alexmdev.justshootcamera.presentation.camera

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alexmdev.justshootcamera.domain.gateway.CameraGateway
import dev.alexmdev.justshootcamera.domain.gateway.GalleryPhotoSource
import dev.alexmdev.justshootcamera.domain.model.CameraLightingState
import dev.alexmdev.justshootcamera.domain.model.CapturePhotoResult
import dev.alexmdev.justshootcamera.domain.model.LightingMode
import dev.alexmdev.justshootcamera.domain.model.PhotoId
import dev.alexmdev.justshootcamera.domain.model.PhotoResolutionPreset
import dev.alexmdev.justshootcamera.domain.usecase.CapturePhotoUseCase
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class CameraViewModel(
    private val capturePhotoUseCase: CapturePhotoUseCase,
    private val cameraGateway: CameraGateway,
    initialPreset: PhotoResolutionPreset,
    private val galleryPhotoSource: GalleryPhotoSource? = null,
) : ViewModel() {

    private val _uiState =
        MutableStateFlow(
            CameraUiState(
                selectedPreset = initialPreset,
                cameraAvailability = CameraAvailability.Initializing,
                captureStatus = CameraCaptureStatus.Idle,
                lighting = CameraLightingState.Unavailable,
                isChangingLightingMode = false,
                lightingChangeFailed = false,
            ),
        )

    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private val _galleryPreviewPhotoId = MutableStateFlow<PhotoId?>(null)
    val galleryPreviewPhotoId = _galleryPreviewPhotoId.asStateFlow()

    private var isGalleryPreviewVisible = false
    private var galleryPreviewRefresh: Job? = null
    private var lightingChange: Job? = null

    init {
        viewModelScope.launch {
            cameraGateway.lightingState.collect {
                _uiState.update { state ->
                    if (state.cameraAvailability == CameraAvailability.Ready && !state.isChangingLightingMode) {
                        // Read the latest snapshot in case a queued emission predates a finished request.
                        state.copy(lighting = cameraGateway.lightingState.value)
                    } else {
                        state
                    }
                }
            }
        }
    }

    fun onCameraAvailabilityChanged(availability: CameraAvailability) {
        if (availability != CameraAvailability.Ready) {
            lightingChange?.cancel()
            lightingChange = null
        }
        _uiState.update { currentState ->
            if (availability == CameraAvailability.Ready) {
                currentState.copy(
                    cameraAvailability = availability,
                    lighting = if (currentState.isChangingLightingMode) {
                        currentState.lighting
                    } else {
                        cameraGateway.lightingState.value
                    },
                )
            } else {
                currentState.copy(
                    cameraAvailability = availability,
                    lighting = CameraLightingState.Unavailable,
                    isChangingLightingMode = false,
                    lightingChangeFailed = false,
                )
            }
        }
    }

    fun onGalleryPreviewVisibilityChanged(isVisible: Boolean) {
        isGalleryPreviewVisible = isVisible
        if (isVisible) refreshGalleryPreview() else galleryPreviewRefresh?.cancel()
    }

    private fun refreshGalleryPreview() {
        val source = galleryPhotoSource ?: return
        // Keep the current image while querying. A later refresh must win over a slow earlier one.
        galleryPreviewRefresh?.cancel()
        galleryPreviewRefresh = viewModelScope.launch {
            val photos = source.listPhotos()
            ensureActive()
            _galleryPreviewPhotoId.value = photos.getOrNull()?.maxByOrNull { it.takenAtMillis }?.id
        }
    }

    // The retained ViewModel must not replay a finished capture message after a gallery visit.
    fun clearCaptureResult() {
        _uiState.update { state ->
            if (state.captureStatus is CameraCaptureStatus.Completed) {
                state.copy(captureStatus = CameraCaptureStatus.Idle)
            } else {
                state
            }
        }
    }

    fun onLightingModeCycleRequested() {
        val lighting = _uiState.value.lighting
        val modes = LightingMode.entries.filter { it == LightingMode.OFF || it in lighting.supportedModes }
        val nextIndex = (modes.indexOf(lighting.activeMode) + 1) % modes.size
        onLightingModeSelected(modes[nextIndex])
    }

    fun onLightingModeSelected(mode: LightingMode) {
        val state = _uiState.value
        if (!state.canOperateCamera || mode == state.lighting.activeMode ||
            (mode != LightingMode.OFF && mode !in state.lighting.supportedModes)
        ) {
            return
        }

        _uiState.value = state.copy(isChangingLightingMode = true, lightingChangeFailed = false)
        lightingChange = viewModelScope.launch {
            val applied = cameraGateway.setLightingMode(mode)
            ensureActive()
            _uiState.update {
                it.copy(
                    lighting = cameraGateway.lightingState.value,
                    isChangingLightingMode = false,
                    lightingChangeFailed = !applied,
                )
            }
        }
    }

    fun onPresetCycleRequested() {
        _uiState.update { currentState ->
            currentState.copy(selectedPreset = currentState.selectedPreset.nextCameraPreset())
        }
    }

    fun onPresetSelected(preset: PhotoResolutionPreset) {
        _uiState.update { currentState ->
            currentState.copy(
                selectedPreset = preset,
            )
        }
    }

    fun onCaptureRequested() {
        val state = _uiState.value
        if (!state.canOperateCamera) return

        // Snapshot the selected preset before starting asynchronous work.
        // If the user changes the selection while capture is running, this request
        // still uses the preset that was selected when the shutter was pressed.
        val capturePreset = state.selectedPreset

        _uiState.update { currentState ->
            currentState.copy(
                captureStatus = CameraCaptureStatus.InProgress,
            )
        }

        viewModelScope.launch {
            val result = capturePhotoUseCase(capturePreset)

            _uiState.update { currentState ->
                currentState.copy(
                    captureStatus = CameraCaptureStatus.Completed(
                        result = result,
                    ),
                )
            }
            if (result == CapturePhotoResult.Success && isGalleryPreviewVisible) refreshGalleryPreview()
        }
    }
}

internal fun PhotoResolutionPreset.nextCameraPreset(): PhotoResolutionPreset = when (this) {
    PhotoResolutionPreset.MEDIUM -> PhotoResolutionPreset.HIGH
    PhotoResolutionPreset.HIGH -> PhotoResolutionPreset.LOW
    PhotoResolutionPreset.LOW -> PhotoResolutionPreset.MEDIUM
}
