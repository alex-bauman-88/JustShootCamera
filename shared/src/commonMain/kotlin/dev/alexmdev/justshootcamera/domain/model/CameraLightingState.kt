package dev.alexmdev.justshootcamera.domain.model

enum class LightingMode {
    OFF,
    FLASH,
    TORCH,
}

data class CameraLightingState(
    val supportedModes: Set<LightingMode>,
    val activeMode: LightingMode,
) {
    companion object {
        val Unavailable = CameraLightingState(emptySet(), LightingMode.OFF)
    }
}
