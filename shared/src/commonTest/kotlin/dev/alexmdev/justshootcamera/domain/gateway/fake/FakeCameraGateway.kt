package dev.alexmdev.justshootcamera.domain.gateway.fake

import dev.alexmdev.justshootcamera.domain.gateway.CameraGateway
import dev.alexmdev.justshootcamera.domain.model.CameraLightingState
import dev.alexmdev.justshootcamera.domain.model.CapturePhotoResult
import dev.alexmdev.justshootcamera.domain.model.LightingMode
import dev.alexmdev.justshootcamera.domain.model.PhotoResolutionPreset
import kotlinx.coroutines.flow.MutableStateFlow

class FakeCameraGateway(
    var capturePhotoBehavior: suspend (PhotoResolutionPreset) -> CapturePhotoResult,
) : CameraGateway {

    override val lightingState = MutableStateFlow(
        CameraLightingState(supportedModes = emptySet(), activeMode = LightingMode.OFF),
    )

    val requestedLightingModes = mutableListOf<LightingMode>()

    var changeLightingBehavior: suspend (LightingMode) -> Boolean = { mode ->
        lightingState.value = lightingState.value.copy(activeMode = mode)
        true
    }

    override suspend fun setLightingMode(mode: LightingMode): Boolean {
        requestedLightingModes += mode
        return changeLightingBehavior(mode)
    }

    private val _requestedCaptures = mutableListOf<Pair<PhotoResolutionPreset, Int>>()

    val requestedCaptures: List<Pair<PhotoResolutionPreset, Int>>
        get() = _requestedCaptures

    override suspend fun capturePhoto(
        preset: PhotoResolutionPreset,
        jpegQuality: Int,
    ): CapturePhotoResult {
        _requestedCaptures += preset to jpegQuality

        return capturePhotoBehavior(preset)
    }
}
