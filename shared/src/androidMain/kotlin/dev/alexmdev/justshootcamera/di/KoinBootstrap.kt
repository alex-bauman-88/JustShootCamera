package dev.alexmdev.justshootcamera.di

import android.content.Context
import dev.alexmdev.justshootcamera.domain.gateway.GalleryPhotoSource
import dev.alexmdev.justshootcamera.gallery.MediaStorePhotoSource
import dev.alexmdev.justshootcamera.presentation.gallery.GalleryViewModel
import org.koin.core.context.startKoin
import org.koin.dsl.bind
import org.koin.dsl.module
import org.koin.plugin.module.dsl.single
import org.koin.plugin.module.dsl.viewModel

fun initKoin(context: Context) {
    startKoin {
        modules(cameraModule, androidCameraModule(context), androidGalleryModule)
    }
}

private val androidGalleryModule = module {
    single<MediaStorePhotoSource>() bind GalleryPhotoSource::class
    viewModel<GalleryViewModel>()
}
