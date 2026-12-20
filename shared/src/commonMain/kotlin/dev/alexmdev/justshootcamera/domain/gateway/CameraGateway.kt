package dev.alexmdev.justshootcamera.domain.gateway

import dev.alexmdev.justshootcamera.domain.model.CameraLightingState
import dev.alexmdev.justshootcamera.domain.model.CapturePhotoResult
import dev.alexmdev.justshootcamera.domain.model.LightingMode
import dev.alexmdev.justshootcamera.domain.model.PhotoResolutionPreset
import kotlinx.coroutines.flow.StateFlow

interface CameraGateway {

    // Stopping camera access turns off the torch and invalidates pending lighting requests.
    val lightingState: StateFlow<CameraLightingState>

    suspend fun setLightingMode(mode: LightingMode): Boolean

    suspend fun capturePhoto(
        preset: PhotoResolutionPreset,
        jpegQuality: Int,
    ): CapturePhotoResult
}
