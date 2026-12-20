package dev.alexmdev.justshootcamera.camera

import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import dev.alexmdev.justshootcamera.domain.model.CapturePhotoError
import kotlinx.coroutines.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class CameraCaptureErrorsTest {

    @Test
    fun revokedRequiredPermissionTakesPrecedenceOverOtherErrors() {
        assertEquals(
            CapturePhotoError.PERMISSION_DENIED,
            mapCaptureFailure(Exception("Capture failed"), CaptureStage.CAPTURE, false),
        )
    }

    @Test
    fun nestedSecurityFailureMapsToPermissionDenied() {
        assertEquals(
            CapturePhotoError.PERMISSION_DENIED,
            mapCaptureFailure(
                Exception("Wrapped platform failure", SecurityException("Access denied")),
                CaptureStage.SAVE,
                true,
            ),
        )
    }

    @Test
    fun cancellationIsPropagatedEvenIfAPermissionWasRevoked() {
        val cancellation = CancellationException("Capture cancelled")
        val propagated = assertFailsWith<CancellationException> {
            mapCaptureFailure(cancellation, CaptureStage.CAPTURE, false)
        }

        assertSame(cancellation, propagated)
    }

    @Test
    fun wrappedCancellationIsAlsoPropagated() {
        val cancellation = CancellationException("Capture cancelled")
        val propagated = assertFailsWith<CancellationException> {
            mapCaptureFailure(Exception("Wrapper", cancellation), CaptureStage.SAVE, true)
        }

        assertSame(cancellation, propagated)
    }

    @Test
    fun unavailableSessionMapsToCameraUnavailable() {
        assertEquals(
            CapturePhotoError.CAMERA_UNAVAILABLE,
            mapCaptureFailure(CameraSessionUnavailableException(), CaptureStage.CAPTURE, true),
        )
    }

    @Test
    fun closedCameraMapsToCameraUnavailable() {
        assertEquals(
            CapturePhotoError.CAMERA_UNAVAILABLE,
            mapCaptureFailure(cameraFailure(ImageCapture.ERROR_CAMERA_CLOSED), CaptureStage.CAPTURE, true),
        )
    }

    @Test
    fun invalidCameraMapsToCameraUnavailable() {
        assertEquals(
            CapturePhotoError.CAMERA_UNAVAILABLE,
            mapCaptureFailure(cameraFailure(ImageCapture.ERROR_INVALID_CAMERA), CaptureStage.CAPTURE, true),
        )
    }

    @Test
    fun cameraTemporaryFileErrorMapsToSaveFailed() {
        assertEquals(
            CapturePhotoError.SAVE_FAILED,
            mapCaptureFailure(cameraFailure(ImageCapture.ERROR_FILE_IO), CaptureStage.CAPTURE, true),
        )
    }

    @Test
    fun cameraCaptureErrorMapsToCaptureFailed() {
        assertEquals(
            CapturePhotoError.CAPTURE_FAILED,
            mapCaptureFailure(cameraFailure(ImageCapture.ERROR_CAPTURE_FAILED), CaptureStage.CAPTURE, true),
        )
    }

    @Test
    fun unexpectedSessionFailureMapsToCameraUnavailable() {
        assertEquals(
            CapturePhotoError.CAMERA_UNAVAILABLE,
            mapCaptureFailure(IllegalStateException("Cannot bind"), CaptureStage.SESSION, true),
        )
    }

    @Test
    fun unexpectedCaptureFailureMapsToCaptureFailed() {
        assertEquals(
            CapturePhotoError.CAPTURE_FAILED,
            mapCaptureFailure(IllegalStateException("Cannot capture"), CaptureStage.CAPTURE, true),
        )
    }

    @Test
    fun processingOrPersistenceFailureMapsToSaveFailed() {
        assertEquals(
            CapturePhotoError.SAVE_FAILED,
            mapCaptureFailure(IllegalStateException("Cannot save JPEG"), CaptureStage.SAVE, true),
        )
    }

    private fun cameraFailure(code: Int) = ImageCaptureException(code, "CameraX failure", null)
}
