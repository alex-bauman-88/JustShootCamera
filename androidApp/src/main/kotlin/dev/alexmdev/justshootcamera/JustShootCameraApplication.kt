package dev.alexmdev.justshootcamera

import android.app.Application
import dev.alexmdev.justshootcamera.di.initKoin

class JustShootCameraApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        initKoin(applicationContext)
    }
}
