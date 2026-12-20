package dev.alexmdev.justshootcamera.ui.camera

import android.content.Context
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.alexmdev.justshootcamera.camera.CameraXCameraGateway
import dev.alexmdev.justshootcamera.camera.CameraXCameraSession
import dev.alexmdev.justshootcamera.di.androidCameraModule
import dev.alexmdev.justshootcamera.di.cameraModule
import dev.alexmdev.justshootcamera.domain.gateway.CameraGateway
import dev.alexmdev.justshootcamera.domain.model.PhotoResolutionPreset
import dev.alexmdev.justshootcamera.domain.usecase.CapturePhotoUseCase
import dev.alexmdev.justshootcamera.presentation.camera.CameraAvailability
import dev.alexmdev.justshootcamera.presentation.camera.CameraViewModel
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import java.util.concurrent.Executor
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.koin.dsl.koinApplication
import org.koin.viewmodel.factory.KoinViewModelFactory

@OptIn(ExperimentalCoroutinesApi::class)
class AndroidCameraScreenOwnerTest {

    private lateinit var context: Context

    @BeforeTest
    fun provideOnlyAndroidRuntimeServicesWithoutOpeningCameraHardware() {
        Dispatchers.setMain(StandardTestDispatcher())
        context = mockk()
        every { context.applicationContext } returns context
        mockkStatic(ContextCompat::class)
        every { ContextCompat.getMainExecutor(context) } returns Executor { it.run() }

        val mainLooper = mockk<Looper>()
        mockkStatic(Looper::class)
        every { Looper.getMainLooper() } returns mainLooper
        every { Looper.myLooper() } returns mainLooper
        every { mainLooper.thread } returns Thread.currentThread()

        mockkStatic(Log::class)
        every { Log.e(any(), any(), any()) } returns 0
    }

    @AfterTest
    fun releaseRuntimeServices() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    @Test
    fun screenStoreResolvesViewModelWhoseGatewayUsesThePreviewSession() {
        val application = testApplication()
        val owner = AndroidCameraScreenOwner(application.koin)
        try {
            val provider = provider(owner)
            val viewModel = provider[CameraViewModel::class]
            val useCase = injected<CapturePhotoUseCase>(viewModel, "capturePhotoUseCase")
            val gateway = injected<CameraGateway>(useCase, "cameraGateway")

            assertSame(viewModel, provider[CameraViewModel::class])
            assertSame(gateway, owner.scope.get<CameraGateway>())
            assertSame(gateway, owner.scope.get<CameraXCameraGateway>())
            assertSame(owner.session, injected<CameraXCameraSession>(gateway, "session"))
            assertSame(owner.session, owner.scope.get<CameraXCameraSession>())
            assertSame(owner, injected<LifecycleOwner>(owner.session, "lifecycleOwner"))
            assertEquals(PhotoResolutionPreset.MEDIUM, viewModel.uiState.value.selectedPreset)
            assertEquals(CameraAvailability.Initializing, viewModel.uiState.value.cameraAvailability)
            assertNull(owner.session.imageCapture)
            assertNull(owner.session.surfaceRequests.value)
            verify(exactly = 1) { ContextCompat.getMainExecutor(context) }
        } finally {
            owner.close()
            application.close()
        }
    }

    @Test
    fun leavingForGalleryStopsCameraLifecycleAndReturningReusesItsGraph() {
        val application = testApplication()
        val owner = AndroidCameraScreenOwner(application.koin)
        try {
            owner.onRemembered()
            val session = owner.session
            val viewModel = provider(owner)[CameraViewModel::class]
            owner.setActive(true)
            assertEquals(Lifecycle.State.STARTED, owner.lifecycle.currentState)

            owner.setActive(false)
            assertEquals(Lifecycle.State.CREATED, owner.lifecycle.currentState)
            assertFalse(owner.scope.closed)
            assertSame(owner, injected<LifecycleOwner>(session, "lifecycleOwner"))

            owner.setActive(true)
            assertEquals(Lifecycle.State.STARTED, owner.lifecycle.currentState)
            assertSame(session, owner.scope.get<CameraXCameraSession>())
            assertSame(viewModel, provider(owner)[CameraViewModel::class])
            verify(exactly = 1) { ContextCompat.getMainExecutor(context) }

            owner.close()
            owner.setActive(true)
            assertEquals(Lifecycle.State.DESTROYED, owner.lifecycle.currentState)
        } finally {
            owner.close()
            application.close()
        }
    }

    @Test
    fun disposalCancelsScreenAndViewModelWorkAndClosesMatchingSessionAndScope() {
        val application = testApplication()
        val owner = AndroidCameraScreenOwner(application.koin)
        try {
            val viewModel = provider(owner)[CameraViewModel::class]
            val screenJob = checkNotNull(owner.coroutineScope.coroutineContext[Job])
            val viewModelJob = checkNotNull(viewModel.viewModelScope.coroutineContext[Job])
            assertFalse(screenJob.isCancelled)
            assertFalse(viewModelJob.isCancelled)

            owner.close()

            assertTrue(owner.isClosed)
            assertTrue(screenJob.isCancelled)
            assertTrue(viewModelJob.isCancelled)
            assertTrue(owner.scope.closed)
            assertNull(injected<LifecycleOwner?>(owner.session, "lifecycleOwner"))
            assertTrue(injected<Boolean>(owner.session, "closed"))
            assertNull(owner.session.imageCapture)
            assertNull(owner.session.surfaceRequests.value)

            owner.close()
            owner.onForgotten()
            verify(exactly = 1) { ContextCompat.getMainExecutor(context) }
        } finally {
            owner.close()
            application.close()
        }
    }

    @Test
    fun recreatedScreenOwnsANewGraphAndStoreWhileOtherScreensRemainUsable() {
        val application = testApplication()
        val first = AndroidCameraScreenOwner(application.koin)
        val next = AndroidCameraScreenOwner(application.koin)
        try {
            val firstViewModel = provider(first)[CameraViewModel::class]
            firstViewModel.onPresetSelected(PhotoResolutionPreset.HIGH)
            val nextViewModel = provider(next)[CameraViewModel::class]

            assertNotEquals(first.scope.id, next.scope.id)
            assertNotSame(first.viewModelStore, next.viewModelStore)
            assertNotSame(first.session, next.session)
            assertNotSame(first.scope.get<CameraGateway>(), next.scope.get<CameraGateway>())
            assertNotSame(firstViewModel, nextViewModel)
            assertEquals(PhotoResolutionPreset.MEDIUM, nextViewModel.uiState.value.selectedPreset)

            first.onForgotten()

            assertTrue(first.isClosed)
            assertFalse(next.isClosed)
            assertFalse(next.scope.closed)
            assertSame(nextViewModel, provider(next)[CameraViewModel::class])
            assertSame(next.session, next.scope.get<CameraXCameraSession>())
            verify(exactly = 2) { ContextCompat.getMainExecutor(context) }
        } finally {
            first.close()
            next.close()
            application.close()
        }
    }

    @Test
    fun abandonedCompositionAlsoReleasesItsScreenOwner() {
        val application = testApplication()
        val owner = AndroidCameraScreenOwner(application.koin)
        try {
            owner.onAbandoned()

            assertTrue(owner.isClosed)
            assertTrue(owner.scope.closed)
            assertTrue(checkNotNull(owner.coroutineScope.coroutineContext[Job]).isCancelled)
            assertNull(injected<LifecycleOwner?>(owner.session, "lifecycleOwner"))
            owner.onAbandoned()
        } finally {
            owner.close()
            application.close()
        }
    }

    @Test
    fun everyInitializationResultMapsToApplicationOwnedAvailability() {
        val failure = IllegalStateException("Camera provider failed")
        val cases = listOf(
            CameraXCameraSession.InitializationResult.Ready to CameraAvailability.Ready,
            CameraXCameraSession.InitializationResult.Closed to CameraAvailability.Unavailable,
            CameraXCameraSession.InitializationResult.PermissionDenied(SecurityException()) to
                CameraAvailability.PermissionDenied,
            CameraXCameraSession.InitializationResult.CameraUnavailable(IllegalArgumentException()) to
                CameraAvailability.Unavailable,
            CameraXCameraSession.InitializationResult.Failed(failure) to CameraAvailability.Error,
        )

        cases.forEach { (result, availability) ->
            assertEquals(availability, result.toCameraAvailability())
        }
        verify(exactly = 1) { Log.e("AndroidCameraRoute", "Camera initialization failed", failure) }
    }

    private fun testApplication() = koinApplication {
        modules(cameraModule, androidCameraModule(context))
    }

    private fun provider(owner: AndroidCameraScreenOwner): ViewModelProvider =
        ViewModelProvider.create(
            owner.viewModelStore,
            KoinViewModelFactory(CameraViewModel::class, owner.scope),
        )

    @Suppress("UNCHECKED_CAST")
    private fun <T> injected(instance: Any, name: String): T =
        instance.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(instance) as T
}
