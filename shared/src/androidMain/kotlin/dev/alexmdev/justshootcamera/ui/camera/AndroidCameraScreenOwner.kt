package dev.alexmdev.justshootcamera.ui.camera

import androidx.annotation.MainThread
import androidx.compose.runtime.RememberObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import dev.alexmdev.justshootcamera.camera.CameraXCameraSession
import dev.alexmdev.justshootcamera.di.cameraScreenScope
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.koin.core.Koin

// The Android host keeps this owner above navigation. CameraX follows its separate lifecycle,
// so stopping the camera behind the gallery keeps the use cases bound for the next visit.
internal class AndroidCameraScreenOwner(koin: Koin) :
    LifecycleOwner, ViewModelStoreOwner, RememberObserver {

    override val lifecycle = LifecycleRegistry(this)
    override val viewModelStore = ViewModelStore()

    val scope = koin.createScope(
        scopeId = UUID.randomUUID().toString(),
        qualifier = cameraScreenScope,
        source = this,
    )

    val coroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val session = try {
        scope.get<CameraXCameraSession>()
    } catch (failure: Exception) {
        coroutineScope.cancel()
        viewModelStore.clear()
        scope.close()
        throw failure
    }

    var isClosed = false
        private set

    override fun onRemembered() {
        lifecycle.currentState = Lifecycle.State.CREATED
    }

    // CameraX opens hardware at STARTED and stops it below STARTED without losing the binding.
    @MainThread
    fun setActive(active: Boolean) {
        if (isClosed) return
        val targetState = if (active) Lifecycle.State.STARTED else Lifecycle.State.CREATED
        if (lifecycle.currentState == targetState) return
        if (active) {
            session.renewPreviewSurface()
        }
        lifecycle.currentState = targetState
    }

    override fun onForgotten() = close()

    override fun onAbandoned() = close()

    @MainThread
    fun close() {
        if (isClosed) return
        isClosed = true
        coroutineScope.cancel()
        try {
            // Synchronous cleanup must not depend on launching an already-cancelled coroutine.
            session.close()
        } finally {
            try {
                // An abandoned composition may never have created the lifecycle.
                if (lifecycle.currentState != Lifecycle.State.INITIALIZED) {
                    lifecycle.currentState = Lifecycle.State.DESTROYED
                }
            } finally {
                try {
                    viewModelStore.clear()
                } finally {
                    scope.close()
                }
            }
        }
    }
}
