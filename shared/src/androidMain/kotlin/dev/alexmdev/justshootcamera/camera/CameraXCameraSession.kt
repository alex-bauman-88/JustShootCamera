package dev.alexmdev.justshootcamera.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.os.Looper
import android.util.Log
import android.util.Rational
import android.util.Size
import android.view.Display
import android.view.OrientationEventListener
import android.view.Surface
import androidx.annotation.MainThread
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.TorchState
import androidx.camera.core.UseCase
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.google.common.util.concurrent.ListenableFuture
import dev.alexmdev.justshootcamera.domain.PhotoResolutionPolicy
import dev.alexmdev.justshootcamera.domain.model.CameraLightingState
import dev.alexmdev.justshootcamera.domain.model.LightingMode
import dev.alexmdev.justshootcamera.domain.model.PhotoResolutionPreset
import dev.alexmdev.justshootcamera.presentation.camera.FocusResult
import dev.alexmdev.justshootcamera.presentation.camera.PreviewPoint
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class CameraXCameraSession(context: Context, lifecycleOwner: LifecycleOwner) {

    private val applicationContext = context.applicationContext
    private val mainExecutor = ContextCompat.getMainExecutor(applicationContext)

    private var lifecycleOwner: LifecycleOwner? = lifecycleOwner
    private var closed = false
    private var useCases: OwnedUseCases? = null
    private var bound = false

    // Serialize camera operations across suspensions, including the final JPEG save.
    private val operationMutex = Mutex()

    private val _lightingState = MutableStateFlow(CameraLightingState.Unavailable)
    val lightingState = _lightingState.asStateFlow()
    private var lightingGeneration = 0
    private var torchEnablePending = false
    private var focusRelease: ListenableFuture<Void>? = null

    internal val cameraState
        @MainThread get() = useCases?.camera?.cameraInfo?.cameraState

    private val _surfaceRequests = MutableStateFlow<SurfaceRequest?>(null)

    val surfaceRequests: StateFlow<SurfaceRequest?> = _surfaceRequests.asStateFlow()

    internal val previewFrameAspectRatio: Float?
        @MainThread get() {
            val info = useCases?.preview?.resolutionInfo ?: return null
            val crop = info.cropRect
            // CameraX measures the crop in sensor coordinates. Swap its dimensions for a
            // quarter turn so Compose sizes the frame in the same orientation as the viewfinder.
            return if (info.rotationDegrees % 180 == 0) {
                crop.width().toFloat() / crop.height()
            } else {
                crop.height().toFloat() / crop.width()
            }
        }

    @get:MainThread
    val imageCapture: ImageCapture?
        get() {
            checkMainThread()
            return if (bound) useCases?.imageCapture else null
        }

    sealed interface InitializationResult {
        // Ready means the use cases are bound, not that hardware has already produced frames.
        data object Ready : InitializationResult
        data object Closed : InitializationResult
        data class PermissionDenied(val cause: Exception?) : InitializationResult
        data class CameraUnavailable(val cause: IllegalArgumentException?) : InitializationResult
        data class Failed(val cause: Exception) : InitializationResult
    }

    @MainThread
    suspend fun initialize(): InitializationResult {
        checkMainThread()
        return operationMutex.withLock {
            currentCoroutineContext().ensureActive()
            if (closed) return@withLock InitializationResult.Closed
            if (bound) return@withLock InitializationResult.Ready
            if (!hasCameraPermission()) {
                return@withLock InitializationResult.PermissionDenied(null)
            }

            try {
                val provider = ProcessCameraProvider.awaitInstance(applicationContext)

                // Waiting does not own the process-wide provider. Cancellation must propagate,
                // and close may have run while we waited: neither case may start a new binding.
                currentCoroutineContext().ensureActive()
                checkMainThread()
                if (closed) return@withLock InitializationResult.Closed
                if (!hasCameraPermission()) {
                    return@withLock InitializationResult.PermissionDenied(null)
                }
                val owner = checkNotNull(lifecycleOwner)
                check(owner.lifecycle.currentState != Lifecycle.State.DESTROYED) {
                    "Cannot bind a camera to a destroyed LifecycleOwner."
                }

                val highLongEdge = PhotoResolutionPolicy.maxLongEdgeFor(PhotoResolutionPreset.HIGH)
                val captureSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(highLongEdge, highLongEdge * 3 / 4),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                        ),
                    )
                    .build()

                val cameras = provider.availableCameraInfos.sortedBy {
                    if (it.lensFacing == CameraSelector.LENS_FACING_BACK) 0 else 1
                }
                var lastBindingFailure: IllegalArgumentException? = null
                for (cameraInfo in cameras) {
                    currentCoroutineContext().ensureActive()
                    val candidate = OwnedUseCases(
                        provider = provider,
                        preview = Preview.Builder().build(),
                        imageCapture = ImageCapture.Builder()
                            .setResolutionSelector(captureSelector)
                            .setJpegQuality(100)
                            .build(),
                    )
                    useCases = candidate
                    connectPreview(candidate)

                    try {
                        currentCoroutineContext().ensureActive()
                        // FIT uses the largest sensor area shared by the two streams, regardless
                        // of the required ratio argument. CameraX applies that area to both
                        // the preview and the JPEG, even if hardware chose different stream sizes.
                        val viewPort = ViewPort.Builder(Rational(1, 1), Surface.ROTATION_0)
                            .setScaleType(ViewPort.FIT)
                            .build()
                        val group = UseCaseGroup.Builder()
                            .setViewPort(viewPort)
                            .addUseCase(candidate.preview)
                            .addUseCase(candidate.imageCapture)
                            .build()
                        candidate.camera = provider.bindToLifecycle(
                            owner,
                            cameraInfo.cameraSelector,
                            group,
                        )
                    } catch (failure: IllegalArgumentException) {
                        // CameraX uses this exception when the selector/use-case combination
                        // cannot be resolved. Lens facing alone does not prove compatibility.
                        // Clear even a partially attached pair before trying the next camera.
                        releaseUseCases()
                        lastBindingFailure = failure
                        continue
                    }

                    // Binding is synchronous, but cancellation can be signalled from another
                    // thread during that call. Roll back instead of publishing a cancelled result.
                    currentCoroutineContext().ensureActive()
                    bound = true
                    if (checkNotNull(candidate.camera).cameraInfo.hasFlashUnit()) {
                        _lightingState.value = CameraLightingState(
                            supportedModes = setOf(LightingMode.FLASH, LightingMode.TORCH),
                            activeMode = LightingMode.OFF,
                        )
                    }
                    return@withLock InitializationResult.Ready
                }
                InitializationResult.CameraUnavailable(lastBindingFailure)
            } catch (cancelled: CancellationException) {
                releaseAfterFailure(cancelled)
                throw cancelled
            } catch (failure: Exception) {
                releaseAfterFailure(failure)
                // Provider initialization can wrap a SecurityException. Preserve its cause chain
                // and distinguish permission failures from hardware or configuration failures.
                val permissionFailure = generateSequence<Throwable>(failure) { it.cause }
                    .any { it is SecurityException }
                if (permissionFailure || !hasCameraPermission()) {
                    InitializationResult.PermissionDenied(failure)
                } else {
                    InitializationResult.Failed(failure)
                }
            }
        }
    }

    // Never hold operationMutex while focusing. The shutter must work during a scan.
    @MainThread
    internal suspend fun requestFocus(point: PreviewPoint, lock: Boolean): FocusResult {
        checkMainThread()
        return try {
            // A new action alone can leave the old exposure lock in place. Wait for the
            // preceding cancellation to restore continuous focus before sending a new target.
            val release = focusRelease
            focusRelease = null
            release?.awaitCameraResult()
            currentCoroutineContext().ensureActive()
            val camera = activeUseCases()?.camera ?: return FocusResult.Failed
            if (!hasCameraPermission()) return FocusResult.Failed

            val target = SurfaceOrientedMeteringPointFactory(1f, 1f).createPoint(point.x, point.y)
            camera.cameraControl.requestFocus(target, lock, camera.cameraInfo.focusCapabilities(target))
        } catch (failure: Exception) {
            currentCoroutineContext().ensureActive()
            Log.w("CameraXCameraSession", "Could not prepare camera focus", failure)
            FocusResult.Failed
        }
    }

    @MainThread
    internal fun cancelFocus() {
        checkMainThread()
        try {
            val camera = useCases?.camera ?: return
            val release = camera.cameraControl.cancelFocusAndMetering()
            focusRelease = release.takeIf {
                activeUseCases() != null && camera.cameraInfo.cameraState.value?.type == CameraState.Type.OPEN
            }
        } catch (failure: Exception) {
            Log.w("CameraXCameraSession", "Camera focus cleanup failed", failure)
        }
    }

    @MainThread
    internal suspend fun setLightingMode(mode: LightingMode): Boolean {
        checkMainThread()
        return operationMutex.withLock {
            currentCoroutineContext().ensureActive()
            val owned = activeUseCases()
            if (owned == null || !hasCameraPermission()) {
                resetLighting()
                return@withLock false
            }
            val state = lightingState.value
            if (mode == state.activeMode) return@withLock true
            if (mode != LightingMode.OFF && mode !in state.supportedModes) return@withLock false

            val camera = checkNotNull(owned.camera)
            val generation = lightingGeneration
            torchEnablePending = mode == LightingMode.TORCH
            try {
                if (torchEnablePending || state.activeMode == LightingMode.TORCH) {
                    camera.cameraControl.enableTorch(torchEnablePending).awaitCameraResult()
                    currentCoroutineContext().ensureActive()
                }
                if (generation != lightingGeneration) return@withLock false
                if (!hasCameraPermission() || activeUseCases() !== owned) {
                    resetLighting()
                    return@withLock false
                }
                owned.imageCapture.flashMode =
                    if (mode == LightingMode.FLASH) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
                _lightingState.value = state.copy(activeMode = mode)
                true
            } catch (failure: Exception) {
                if (generation == lightingGeneration) {
                    if (!currentCoroutineContext().isActive || !hasCameraPermission() || activeUseCases() !== owned) {
                        resetLighting()
                    } else {
                        val actualMode = when {
                            camera.cameraInfo.torchState.value == TorchState.ON -> LightingMode.TORCH
                            owned.imageCapture.flashMode == ImageCapture.FLASH_MODE_ON -> LightingMode.FLASH
                            else -> LightingMode.OFF
                        }
                        _lightingState.value = state.copy(activeMode = actualMode)
                    }
                }
                currentCoroutineContext().ensureActive()
                Log.w("CameraXCameraSession", "Camera lighting change failed", failure)
                false
            } finally {
                if (generation == lightingGeneration) torchEnablePending = false
            }
        }
    }

    @MainThread
    internal fun resetLighting(keepFlash: Boolean = false) {
        checkMainThread()
        lightingGeneration++
        val owned = useCases
        val state = lightingState.value
        val turnTorchOff = torchEnablePending || state.activeMode == LightingMode.TORCH
        torchEnablePending = false
        if (keepFlash && state.activeMode == LightingMode.FLASH && !turnTorchOff) return

        _lightingState.value = state.copy(activeMode = LightingMode.OFF)
        try {
            if (turnTorchOff) owned?.camera?.cameraControl?.enableTorch(false)
            if (state.activeMode == LightingMode.FLASH) owned?.imageCapture?.flashMode = ImageCapture.FLASH_MODE_OFF
        } catch (failure: Exception) {
            // On a stopped or unbound camera, CameraX also resets the torch as it closes.
            Log.w("CameraXCameraSession", "Camera lighting cleanup failed", failure)
        }
    }

    @MainThread
    internal suspend fun trackCaptureRotation(
        currentDisplay: () -> Display?,
        followDeviceOrientation: Boolean,
    ): Nothing {
        checkMainThread()
        val displayManager = applicationContext.getSystemService(DisplayManager::class.java)
        var lastSensorRotation: Int? = null
        val orientationListener = if (followDeviceOrientation) {
            object : OrientationEventListener(applicationContext) {
                override fun onOrientationChanged(orientation: Int) {
                    // A phone held flat has no reliable up direction. Keep the last good reading.
                    if (orientation == ORIENTATION_UNKNOWN) return
                    val rotation = UseCase.snapToSurfaceRotation(orientation)
                    if (lastSensorRotation == rotation) return
                    lastSensorRotation = rotation
                    imageCapture?.targetRotation = rotation
                }
            }.takeIf { it.canDetectOrientation() }
        } else null

        // Use display rotation until a physical reading arrives, or throughout the session on
        // hardware without an orientation sensor. The preview keeps its existing display framing.
        try {
            orientationListener?.enable()
            displayManager.trackDisplayRotation(currentDisplay) { rotation ->
                if (lastSensorRotation == null) imageCapture?.targetRotation = rotation
            }
        } finally {
            orientationListener?.disable()
        }
    }

    // Hold the reservation through CameraX's terminal callback because takePicture cannot be cancelled per request.
    @MainThread
    internal suspend fun <T> withImageCapture(capture: suspend (ImageCapture) -> T): T {
        checkMainThread()
        return operationMutex.withLock {
            currentCoroutineContext().ensureActive()
            if (!hasCameraPermission()) {
                throw SecurityException("Camera permission is required for photo capture.")
            }
            val owned = activeUseCases() ?: throw CameraSessionUnavailableException()
            capture(owned.imageCapture)
        }
    }

    private fun activeUseCases(): OwnedUseCases? {
        val owned = useCases ?: return null
        val owner = lifecycleOwner ?: return null
        return owned.takeIf {
            !closed && bound && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
                owned.provider.isBound(owned.imageCapture)
        }
    }

    @MainThread
    fun close() {
        checkMainThread()
        closed = true
        lifecycleOwner = null
        releaseUseCases()
    }

    @MainThread
    internal fun renewPreviewSurface() {
        val owned = useCases ?: return
        // SurfaceRequest is single-use. Rebuild the preview pipeline while stopped without unbinding the use cases.
        _surfaceRequests.value = null
        connectPreview(owned)
    }

    private fun connectPreview(candidate: OwnedUseCases) {
        val generation = ++candidate.previewProviderGeneration
        candidate.preview.setSurfaceProvider { request ->
            if (closed || useCases !== candidate || generation != candidate.previewProviderGeneration) {
                request.willNotProvideSurface()
            } else {
                _surfaceRequests.value = request
                request.addRequestCancellationListener(mainExecutor) {
                    if (_surfaceRequests.value === request) _surfaceRequests.value = null
                }
            }
        }
    }

    private fun releaseUseCases() {
        val owned = useCases
        resetLighting()
        _lightingState.value = CameraLightingState.Unavailable
        useCases = null
        bound = false
        val request = _surfaceRequests.value
        _surfaceRequests.value = null
        // Decline an unanswered request so CameraX does not wait for a UI that has gone away.
        // If the UI already supplied its surface, CameraX's unbinding handles its release instead.
        request?.willNotProvideSurface()
        if (owned != null) {
            try {
                owned.preview.setSurfaceProvider(null)
            } finally {
                // The provider is process-wide. Unbinding just our pair leaves other consumers'
                // use cases alone; shutting down the provider would break that ownership boundary.
                owned.provider.unbind(owned.preview, owned.imageCapture)
            }
        }
    }

    private fun releaseAfterFailure(failure: Exception) {
        try {
            releaseUseCases()
        } catch (cleanupFailure: Exception) {
            failure.addSuppressed(cleanupFailure)
        }
    }

    private fun hasCameraPermission(): Boolean = ContextCompat.checkSelfPermission(
        applicationContext,
        Manifest.permission.CAMERA,
    ) == PackageManager.PERMISSION_GRANTED

    private fun checkMainThread() {
        check(Looper.myLooper() == Looper.getMainLooper()) {
            "CameraXCameraSession must be used on the Android main thread."
        }
    }

    private class OwnedUseCases(
        val provider: ProcessCameraProvider,
        val preview: Preview,
        val imageCapture: ImageCapture,
    ) {
        var previewProviderGeneration = 0

        var camera: Camera? = null
    }
}

// CameraX calls the listener only after completion, so get() never blocks the UI thread.
// Cancelling this wait alone does not release hardware locks. Use cancelFocusAndMetering for that.
internal suspend fun <T> ListenableFuture<T>.awaitCameraResult(): T = suspendCancellableCoroutine { continuation ->
    addListener({
        try {
            continuation.resume(get())
        } catch (failure: Exception) {
            continuation.resumeWithException(failure)
        }
    }, Executor(Runnable::run))
}

// A 180-degree turn can change display rotation without recreating the Activity.
@MainThread
internal suspend fun DisplayManager.trackDisplayRotation(
    currentDisplay: () -> Display?,
    onRotationChanged: (Int) -> Unit,
): Nothing {
    val listener = object : DisplayManager.DisplayListener {
        override fun onDisplayChanged(displayId: Int) {
            val display = currentDisplay()
            if (display?.displayId == displayId) onRotationChanged(display.rotation)
        }

        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
    }

    registerDisplayListener(listener, null)
    try {
        currentDisplay()?.let { onRotationChanged(it.rotation) }
        awaitCancellation()
    } finally {
        unregisterDisplayListener(listener)
    }
}

internal class CameraSessionUnavailableException :
    IllegalStateException("No usable active camera session is available.")
