package dev.alexmdev.justshootcamera.domain.model

sealed interface CapturePhotoResult {

    // Success is emitted after the final JPEG has been published.
    data object Success : CapturePhotoResult

    data class Failure(
        val error: CapturePhotoError,
    ) : CapturePhotoResult
}
