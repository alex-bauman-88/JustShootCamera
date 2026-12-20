package dev.alexmdev.justshootcamera.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Looper
import androidx.camera.core.Camera
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.core.TorchState
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.core.impl.MutableOptionsBundle
import androidx.camera.core.impl.OptionsBundle
import androidx.camera.core.impl.utils.executor.CameraXExecutors
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LiveData
import com.google.common.util.concurrent.ListenableFuture
import dev.alexmdev.justshootcamera.domain.model.LightingMode
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executor
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CameraXLightingTest {

    @BeforeTest
    fun useControlledMainDispatcher() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @AfterTest
    fun releaseMainDispatcherAndMocks() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    @Test
    fun switchingFromTorchToFlashWaitsForTheTorchToTurnOff() = runTest {
        val cameraControl = mockk<CameraControl>()
        val cameraInfo = mockk<CameraInfo>(relaxed = true)
        val torchState = mockk<LiveData<Int>>(relaxed = true)
        var reportedTorchState = TorchState.OFF
        every { cameraInfo.hasFlashUnit() } returns true
        every { cameraInfo.torchState } returns torchState
        every { torchState.value } answers { reportedTorchState }
        val torchEnabled = CompletableFuture.completedFuture<Void>(null).asCameraXFuture()
        every { cameraControl.enableTorch(true) } answers {
            reportedTorchState = TorchState.ON
            torchEnabled
        }
        val context = cameraContext()
        stubCameraXDefaults()
        val imageCapture = mockk<ImageCapture>(relaxed = true)
        val session = createSession(context, cameraInfo, cameraControl, imageCapture)
        try {
            assertEquals(CameraXCameraSession.InitializationResult.Ready, session.initialize())
            val gateway = CameraXCameraGateway(context, session, photoGeotagging = mockk())
            assertTrue(gateway.setLightingMode(LightingMode.TORCH))

            val torchDisabled = CompletableFuture<Void>()
            every { cameraControl.enableTorch(false) } returns torchDisabled.asCameraXFuture()
            val change = async { gateway.setLightingMode(LightingMode.FLASH) }
            runCurrent()

            verify { cameraControl.enableTorch(false) }
            verify(exactly = 0) { imageCapture.flashMode = ImageCapture.FLASH_MODE_ON }
            assertFalse(change.isCompleted)
            assertEquals(LightingMode.TORCH, gateway.lightingState.value.activeMode)

            reportedTorchState = TorchState.OFF
            torchDisabled.complete(null)
            runCurrent()

            assertTrue(change.await())
            assertEquals(LightingMode.FLASH, gateway.lightingState.value.activeMode)
            verify(exactly = 1) { imageCapture.flashMode = ImageCapture.FLASH_MODE_ON }
        } finally {
            session.close()
        }
    }

    @Test
    fun pausingWhileTorchIsTurningOnSendsOffAndDiscardsLateConfirmation() = runTest {
        val context = cameraContext()
        stubCameraXDefaults()
        val cameraControl = mockk<CameraControl>()
        val cameraInfo = mockk<CameraInfo>(relaxed = true)
        every { cameraInfo.hasFlashUnit() } returns true
        val torchEnabled = CompletableFuture<Void>()
        every { cameraControl.enableTorch(true) } returns torchEnabled.asCameraXFuture()
        every { cameraControl.enableTorch(false) } returns
            CompletableFuture.completedFuture<Void>(null).asCameraXFuture()
        val imageCapture = mockk<ImageCapture>(relaxed = true)
        val session = createSession(context, cameraInfo, cameraControl, imageCapture)
        try {
            assertEquals(CameraXCameraSession.InitializationResult.Ready, session.initialize())
            val gateway = CameraXCameraGateway(context, session, photoGeotagging = mockk())
            assertTrue(gateway.setLightingMode(LightingMode.FLASH))
            val change = async { gateway.setLightingMode(LightingMode.TORCH) }
            runCurrent()

            session.resetLighting(keepFlash = true)
            verify { cameraControl.enableTorch(false) }
            assertEquals(LightingMode.OFF, gateway.lightingState.value.activeMode)

            torchEnabled.complete(null)
            assertFalse(change.await())
            assertEquals(LightingMode.OFF, gateway.lightingState.value.activeMode)
        } finally {
            session.close()
        }
    }

    private fun stubCameraXDefaults() {
        // CameraX builds static defaults before the mocked use cases can be created.
        // Stub their config storage and executor because the host Android SDK has no implementations.
        mockkStatic(MutableOptionsBundle::class, OptionsBundle::class, CameraXExecutors::class)
        val options = mockk<MutableOptionsBundle>(relaxed = true)
        every { options.retrieveOption<Any>(any(), any()) } answers { secondArg() }
        every { MutableOptionsBundle.create() } returns options
        every { OptionsBundle.from(any()) } returns OptionsBundle.emptyBundle()
        every { CameraXExecutors.mainThreadExecutor() } returns mockk(relaxed = true)
    }

    private fun CompletableFuture<Void>.asCameraXFuture(): ListenableFuture<Void> = mockk(relaxed = true) {
        val completion = this@asCameraXFuture
        every { isDone } answers { completion.isDone }
        every { get() } answers {
            check(completion.isDone) { "CameraX result requested before completion" }
            completion.get()
        }
        every { addListener(any(), any()) } answers {
            val listener = firstArg<Runnable>()
            val executor = secondArg<Executor>()
            completion.whenComplete { _, _ -> executor.execute(listener) }
        }
    }

    private fun cameraContext(): Context {
        val context = mockk<Context>()
        every { context.applicationContext } returns context
        mockkStatic(ContextCompat::class)
        every { ContextCompat.getMainExecutor(context) } returns Executor { it.run() }
        every { ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) } returns
            PackageManager.PERMISSION_GRANTED

        val mainLooper = mockk<Looper>()
        mockkStatic(Looper::class)
        every { Looper.getMainLooper() } returns mainLooper
        every { Looper.myLooper() } returns mainLooper
        return context
    }

    private fun createSession(
        context: Context,
        cameraInfo: CameraInfo,
        cameraControl: CameraControl,
        imageCapture: ImageCapture,
    ): CameraXCameraSession {
        val owner = mockk<LifecycleOwner>(relaxed = true)
        every { owner.lifecycle.currentState } returns Lifecycle.State.STARTED
        val selector = mockk<CameraSelector>()
        every { cameraInfo.cameraSelector } returns selector
        every { cameraInfo.lensFacing } returns CameraSelector.LENS_FACING_BACK
        val camera = mockk<Camera>()
        every { camera.cameraInfo } returns cameraInfo
        every { camera.cameraControl } returns cameraControl

        val preview = mockk<Preview>(relaxed = true)
        val captureBuilder = mockk<ImageCapture.Builder>()
        mockkConstructor(Preview.Builder::class, ImageCapture.Builder::class)
        every { anyConstructed<Preview.Builder>().build() } returns preview
        every { anyConstructed<ImageCapture.Builder>().setResolutionSelector(any()) } returns captureBuilder
        every { captureBuilder.setJpegQuality(100) } returns captureBuilder
        every { captureBuilder.build() } returns imageCapture

        val provider = mockk<ProcessCameraProvider>(relaxed = true)
        every { provider.availableCameraInfos } returns listOf(cameraInfo)
        every {
            provider.bindToLifecycle(owner, selector, match<UseCaseGroup> {
                it.useCases == listOf(preview, imageCapture) && it.viewPort?.scaleType == ViewPort.FIT
            })
        } returns camera
        every { provider.isBound(imageCapture) } returns true
        mockkStatic("androidx.camera.lifecycle.ProcessCameraProviderExtKt")
        coEvery { ProcessCameraProvider.awaitInstance(context) } returns provider
        return CameraXCameraSession(context, owner)
    }
}
