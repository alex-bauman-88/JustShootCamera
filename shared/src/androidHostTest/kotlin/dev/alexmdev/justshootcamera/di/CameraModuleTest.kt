package dev.alexmdev.justshootcamera.di

import android.content.Context
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import dev.alexmdev.justshootcamera.camera.CameraXCameraGateway
import dev.alexmdev.justshootcamera.camera.CameraXCameraSession
import dev.alexmdev.justshootcamera.domain.gateway.CameraGateway
import dev.alexmdev.justshootcamera.domain.model.PhotoResolutionPreset
import dev.alexmdev.justshootcamera.domain.usecase.CapturePhotoUseCase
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
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.koin.core.error.InstanceCreationException
import org.koin.core.error.NoDefinitionFoundException
import org.koin.core.scope.Scope
import org.koin.dsl.koinApplication
import org.koin.viewmodel.factory.KoinViewModelFactory

@OptIn(ExperimentalCoroutinesApi::class)
class CameraModuleTest {

    private lateinit var context: Context

    @BeforeTest
    fun stubOnlyTheAndroidRuntimeNeededByConstructorsAndClose() {
        Dispatchers.setMain(StandardTestDispatcher())
        // Host tests have Android SDK stubs, so supply their runtime services without
        // replacing any production dependency in the camera graph.
        context = mockk()
        every { context.applicationContext } returns context
        mockkStatic(ContextCompat::class)
        every { ContextCompat.getMainExecutor(context) } returns Executor { it.run() }

        val mainLooper = mockk<Looper>()
        mockkStatic(Looper::class)
        every { Looper.getMainLooper() } returns mainLooper
        every { Looper.myLooper() } returns mainLooper
    }

    @AfterTest
    fun releaseAndroidRuntimeStubs() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    @Test
    fun startupAndCreatingAScreenScopeDoNotCreateACameraSession() {
        val application = testApplication()
        val scope = application.koin.createScope("lazy-screen", cameraScreenScope, TestLifecycleOwner())
        try {
            assertFailsWith<NoDefinitionFoundException> { application.koin.get<CameraGateway>() }
            assertFailsWith<NoDefinitionFoundException> { application.koin.get<CameraXCameraSession>() }
            verify(exactly = 0) { ContextCompat.getMainExecutor(any()) }
        } finally {
            scope.close()
            application.close()
        }
    }

    @Test
    fun resolvingASessionWithoutTheScreenLifecycleOwnerFailsImmediately() {
        val application = testApplication()
        val scope = application.koin.createScope("missing-owner", cameraScreenScope)
        try {
            val failure = assertFailsWith<InstanceCreationException> {
                scope.get<CameraXCameraSession>()
            }
            assertTrue(
                generateSequence<Throwable>(failure) { it.cause }.any {
                    it.message == "Create the camera screen scope with its LifecycleOwner as source."
                },
            )
            verify(exactly = 0) { ContextCompat.getMainExecutor(any()) }
        } finally {
            scope.close()
            application.close()
        }
    }

    @Test
    fun resolvingTheViewModelFirstUsesThePreviewSessionWithoutForwardedParameters() {
        val application = testApplication()
        val owner = TestLifecycleOwner()
        val scope = application.koin.createScope("viewmodel-first", cameraScreenScope, owner)
        val store = ViewModelStore()
        var session: CameraXCameraSession? = null
        try {
            val provider = provider(scope, store)
            val viewModel = provider[CameraViewModel::class]
            session = scope.get<CameraXCameraSession>()

            assertSame(viewModel, provider[CameraViewModel::class])
            assertEquals(PhotoResolutionPreset.MEDIUM, viewModel.uiState.value.selectedPreset)
            assertGraphIdentity(viewModel, scope, session, owner)
            assertNull(session.surfaceRequests.value)
            assertNull(session.imageCapture)
            verify(exactly = 1) { ContextCompat.getMainExecutor(context) }
        } finally {
            session?.close()
            store.clear()
            scope.close()
            application.close()
        }
    }

    @Test
    fun gatewayFirstResolutionAndScreenRecreationKeepOwnershipSeparate() {
        val application = testApplication()
        val firstOwner = TestLifecycleOwner()
        val firstScope = application.koin.createScope("first-screen", cameraScreenScope, firstOwner)
        val firstStore = ViewModelStore()
        var firstSession: CameraXCameraSession? = null
        try {
            val firstGateway = firstScope.get<CameraGateway>()
            firstSession = firstScope.get()
            val firstViewModel = provider(firstScope, firstStore)[CameraViewModel::class]
            assertGraphIdentity(firstViewModel, firstScope, firstSession, firstOwner)

            firstSession.close()
            assertNull(injected<LifecycleOwner?>(firstSession, "lifecycleOwner"))
            firstStore.clear()
            firstScope.close()

            val nextOwner = TestLifecycleOwner()
            val nextScope = application.koin.createScope("recreated-screen", cameraScreenScope, nextOwner)
            val nextStore = ViewModelStore()
            var nextSession: CameraXCameraSession? = null
            try {
                val nextViewModel = provider(nextScope, nextStore)[CameraViewModel::class]
                nextSession = nextScope.get()
                assertNotSame(firstSession, nextSession)
                assertNotSame(firstGateway, nextScope.get<CameraGateway>())
                assertNotSame(firstViewModel, nextViewModel)
                assertEquals(PhotoResolutionPreset.MEDIUM, nextViewModel.uiState.value.selectedPreset)
                assertGraphIdentity(nextViewModel, nextScope, nextSession, nextOwner)
                verify(exactly = 2) { ContextCompat.getMainExecutor(context) }
            } finally {
                nextSession?.close()
                nextStore.clear()
                nextScope.close()
            }
        } finally {
            firstSession?.close()
            firstStore.clear()
            firstScope.close()
            application.close()
        }
    }

    private fun testApplication() = koinApplication {
        modules(cameraModule, androidCameraModule(context))
    }

    private fun provider(scope: Scope, store: ViewModelStore): ViewModelProvider =
        ViewModelProvider.create(store, KoinViewModelFactory(CameraViewModel::class, scope))

    private fun assertGraphIdentity(
        viewModel: CameraViewModel,
        scope: Scope,
        session: CameraXCameraSession,
        owner: LifecycleOwner,
    ) {
        val useCase = injected<CapturePhotoUseCase>(viewModel, "capturePhotoUseCase")
        val gateway = injected<CameraGateway>(useCase, "cameraGateway")
        assertIs<CameraXCameraGateway>(gateway)
        assertSame(gateway, injected<CameraGateway>(viewModel, "cameraGateway"))
        assertSame(gateway, scope.get<CameraGateway>())
        assertSame(gateway, scope.get<CameraXCameraGateway>())
        assertSame(session, injected<CameraXCameraSession>(gateway, "session"))
        assertSame(session, scope.get<CameraXCameraSession>())
        assertSame(owner, injected<LifecycleOwner>(session, "lifecycleOwner"))
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> injected(instance: Any, name: String): T =
        instance.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(instance) as T

    private class TestLifecycleOwner : LifecycleOwner {
        override val lifecycle: Lifecycle = mockk()
    }
}
