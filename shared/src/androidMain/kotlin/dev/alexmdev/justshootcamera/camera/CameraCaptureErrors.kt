package dev.alexmdev.justshootcamera.camera

import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import dev.alexmdev.justshootcamera.domain.model.CapturePhotoError
import kotlinx.coroutines.CancellationException

internal enum class CaptureStage { SESSION, CAPTURE, SAVE }

internal fun mapCaptureFailure(
    failure: Exception,
    stage: CaptureStage,
    permissionsGranted: Boolean,
): CapturePhotoError {
    // Inspect wrapped causes because CameraX may wrap a platform error.
    val causes = generateSequence<Throwable>(failure) { it.cause }.toList()
    causes.filterIsInstance<CancellationException>().firstOrNull()?.let { throw it }
    if (!permissionsGranted || causes.any { it is SecurityException }) {
        return CapturePhotoError.PERMISSION_DENIED
    }
    if (causes.any { it is CameraSessionUnavailableException }) {
        return CapturePhotoError.CAMERA_UNAVAILABLE
    }

    val cameraFailure = causes.filterIsInstance<ImageCaptureException>().firstOrNull()
    return when (cameraFailure?.imageCaptureError) {
        ImageCapture.ERROR_CAMERA_CLOSED, ImageCapture.ERROR_INVALID_CAMERA ->
            CapturePhotoError.CAMERA_UNAVAILABLE

        // CameraX writes its initial JPEG to a temporary file, so file I/O can already fail
        // before the later MediaStore step. Both are failures to save the photo successfully.
        ImageCapture.ERROR_FILE_IO -> CapturePhotoError.SAVE_FAILED
        else -> when (stage) {
            CaptureStage.SESSION -> CapturePhotoError.CAMERA_UNAVAILABLE
            CaptureStage.CAPTURE -> CapturePhotoError.CAPTURE_FAILED
            CaptureStage.SAVE -> CapturePhotoError.SAVE_FAILED
        }
    }
}
