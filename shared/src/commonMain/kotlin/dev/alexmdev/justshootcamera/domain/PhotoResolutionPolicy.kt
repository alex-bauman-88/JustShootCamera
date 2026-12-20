package dev.alexmdev.justshootcamera.domain

import dev.alexmdev.justshootcamera.domain.model.PhotoResolutionPreset

object PhotoResolutionPolicy {

    fun maxLongEdgeFor(preset: PhotoResolutionPreset): Int = when (preset) {
        PhotoResolutionPreset.LOW -> 1280
        PhotoResolutionPreset.MEDIUM -> 1920
        PhotoResolutionPreset.HIGH -> 2560
    }
}
