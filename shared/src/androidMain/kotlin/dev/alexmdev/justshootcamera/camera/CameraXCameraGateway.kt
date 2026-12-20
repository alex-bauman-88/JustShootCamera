package dev.alexmdev.justshootcamera.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.core.content.ContextCompat
import dev.alexmdev.justshootcamera.domain.PhotoResolutionPolicy
import dev.alexmdev.justshootcamera.domain.gateway.CameraGateway
import dev.alexmdev.justshootcamera.domain.model.CapturePhotoResult
import dev.alexmdev.justshootcamera.domain.model.LightingMode
import dev.alexmdev.justshootcamera.domain.model.PhotoResolutionPreset
import dev.alexmdev.justshootcamera.domain.usecase.PhotoGeotagging
import java.io.File
import java.util.TimeZone
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

internal class CameraXCameraGateway(
    context: Context,
    private val session: CameraXCameraSession,
    private val photoGeotagging: PhotoGeotagging,
) : CameraGateway {

    private val applicationContext = context.applicationContext

    override val lightingState = session.lightingState

    override suspend fun setLightingMode(mode: LightingMode): Boolean =
        withContext(Dispatchers.Main.immediate) { session.setLightingMode(mode) }

    override suspend fun capturePhoto(
        preset: PhotoResolutionPreset,
        jpegQuality: Int,
    ): CapturePhotoResult =
        withContext(Dispatchers.Main.immediate) {
            var stage = CaptureStage.SESSION
            try {
                requirePermissions()
                val maxLongEdge = PhotoResolutionPolicy.maxLongEdgeFor(preset)

                session.withImageCapture { imageCapture ->
                    withContext(Dispatchers.IO) {
                        stage = CaptureStage.SAVE
                        val captured =
                            File.createTempFile("capture-", ".jpg", applicationContext.cacheDir)
                        var processed: File? = null
                        try {
                            stage = CaptureStage.CAPTURE
                            val capture = withContext(Dispatchers.Main.immediate) {
                                // Snapshot the timestamp and existing location at the shutter, before
                                // JPEG processing or saving can introduce a delay.
                                val metadata = JpegCaptureMetadata(
                                    takenAtMillis = System.currentTimeMillis(),
                                    timeZone = TimeZone.getDefault(),
                                    location = photoGeotagging.locationForCapture(),
                                )
                                captureToFile(imageCapture, captured)
                                metadata
                            }
                            currentCoroutineContext().ensureActive()
                            stage = CaptureStage.SAVE
                            processed =
                                File.createTempFile("output-", ".jpg", applicationContext.cacheDir)
                            val jpeg = prepareJpegForPersistence(captured, processed, maxLongEdge, jpegQuality, capture)
                            requirePermissions()
                            persistJpeg(applicationContext, jpeg, maxLongEdge, capture.takenAtMillis)

                            CapturePhotoResult.Success
                        } finally {
                            deleteWorkingFile(captured)
                            processed?.let(::deleteWorkingFile)
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.e("CameraXCameraGateway", "Photo operation failed during $stage", failure)
                CapturePhotoResult.Failure(
                    mapCaptureFailure(failure, stage, hasRequiredPermissions()),
                )
            }
        }

    private suspend fun captureToFile(imageCapture: ImageCapture, file: File) {
        // CameraX cannot cancel an individual file capture. Keep its reservation and temp file until the terminal callback.
        val finished = CompletableDeferred<Unit>()
        try {
            suspendCancellableCoroutine<Unit> { continuation ->
                // Cancellation can arrive before the callback adapter starts. In that case
                // there is no CameraX writer to drain and no reason to press the shutter.
                if (!continuation.isActive) {
                    finished.complete(Unit)
                    return@suspendCancellableCoroutine
                }
                val callback = object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        finished.complete(Unit)
                        continuation.resume(Unit)
                    }

                    override fun onError(exception: ImageCaptureException) {
                        Log.e("CameraXCameraGateway", "CameraX JPEG capture failed", exception)
                        finished.complete(Unit)
                        continuation.resumeWithException(exception)
                    }
                }
                try {
                    imageCapture.takePicture(
                        ImageCapture.OutputFileOptions.Builder(file).build(),
                        Dispatchers.IO.asExecutor(),
                        callback,
                    )
                } catch (failure: Exception) {
                    finished.complete(Unit)
                    continuation.resumeWithException(failure)
                }
            }
        } finally {
            // Deleting first could race CameraX recreating/writing the file after cancellation.
            // close() can still synchronously unbind the session and terminate camera capture.
            withContext(NonCancellable) { finished.await() }
        }
    }

    private fun requirePermissions() {
        if (!hasRequiredPermissions()) {
            throw SecurityException("Camera or legacy shared-storage permission is missing.")
        }
    }

    private fun hasRequiredPermissions(): Boolean = hasPermission(Manifest.permission.CAMERA) &&
        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ||
            hasPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE))

    private fun hasPermission(permission: String): Boolean = ContextCompat.checkSelfPermission(
        applicationContext,
        permission,
    ) == PackageManager.PERMISSION_GRANTED
}

internal fun deleteWorkingFile(file: File) {
    try {
        if (!file.delete() && file.exists()) {
            Log.w("CameraXCameraGateway", "Could not delete a temporary JPEG.")
        }
    } catch (failure: Exception) {
        Log.w("CameraXCameraGateway", "Temporary JPEG cleanup failed", failure)
    }
}
