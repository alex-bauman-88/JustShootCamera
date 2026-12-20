package dev.alexmdev.justshootcamera.di

import android.content.Context
import androidx.lifecycle.LifecycleOwner
import dev.alexmdev.justshootcamera.camera.AndroidPhotoLocation
import dev.alexmdev.justshootcamera.camera.AndroidPhotoLocationPreferences
import dev.alexmdev.justshootcamera.camera.CameraXCameraGateway
import dev.alexmdev.justshootcamera.camera.CameraXCameraSession
import dev.alexmdev.justshootcamera.domain.gateway.CameraGateway
import dev.alexmdev.justshootcamera.domain.usecase.PhotoGeotagging
import dev.alexmdev.justshootcamera.domain.usecase.PhotoLocationPreferences
import dev.alexmdev.justshootcamera.domain.usecase.PhotoLocationSource
import org.koin.core.module.Module
import org.koin.dsl.bind
import org.koin.dsl.module
import org.koin.plugin.module.dsl.scoped
import org.koin.plugin.module.dsl.single

fun androidCameraModule(context: Context): Module {
    val applicationContext = context.applicationContext
    return module {
        single<Context> { applicationContext }
        single<AndroidPhotoLocationPreferences>() bind PhotoLocationPreferences::class
        single<AndroidPhotoLocation>() bind PhotoLocationSource::class
        single<PhotoGeotagging>()

        scope(cameraScreenScope) {
            // Resolve the viewfinder and ViewModel from the same scope so they share one CameraX session.
            scoped {
                CameraXCameraSession(
                    context = get(),
                    lifecycleOwner = checkNotNull(getSource<LifecycleOwner>()) {
                        "Create the camera screen scope with its LifecycleOwner as source."
                    },
                )
            }

            scoped<CameraXCameraGateway>() bind CameraGateway::class
        }
    }
}
