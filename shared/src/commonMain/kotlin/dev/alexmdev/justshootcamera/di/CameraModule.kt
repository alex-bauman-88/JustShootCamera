package dev.alexmdev.justshootcamera.di

import dev.alexmdev.justshootcamera.domain.model.PhotoResolutionPreset
import dev.alexmdev.justshootcamera.domain.usecase.CapturePhotoUseCase
import dev.alexmdev.justshootcamera.presentation.camera.CameraViewModel
import org.koin.core.qualifier.named
import org.koin.dsl.module
import org.koin.plugin.module.dsl.factory
import org.koin.plugin.module.dsl.viewModel

val cameraScreenScope = named("camera-screen")

val cameraModule = module {
    single<PhotoResolutionPreset> { PhotoResolutionPreset.MEDIUM }

    scope(cameraScreenScope) {
        factory<CapturePhotoUseCase>()
        viewModel<CameraViewModel>()
    }
}
