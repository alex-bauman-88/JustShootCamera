package dev.alexmdev.justshootcamera.domain.usecase

import dev.alexmdev.justshootcamera.domain.gateway.CameraGateway
import dev.alexmdev.justshootcamera.domain.model.CapturePhotoResult
import dev.alexmdev.justshootcamera.domain.model.PhotoResolutionPreset

class CapturePhotoUseCase(
    private val cameraGateway: CameraGateway,
) {

    suspend operator fun invoke(
        preset: PhotoResolutionPreset,
    ): CapturePhotoResult {
        val jpegQuality = when (preset) {
            PhotoResolutionPreset.LOW -> 50
            PhotoResolutionPreset.MEDIUM -> 80
            PhotoResolutionPreset.HIGH -> 98
        }
        return cameraGateway.capturePhoto(preset, jpegQuality)
    }
}
