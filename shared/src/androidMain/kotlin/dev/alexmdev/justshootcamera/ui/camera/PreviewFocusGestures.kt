package dev.alexmdev.justshootcamera.ui.camera

import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.viewfinder.compose.CoordinateTransformer
import androidx.camera.viewfinder.compose.MutableCoordinateTransformer
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import dev.alexmdev.justshootcamera.presentation.camera.PreviewFocusController
import dev.alexmdev.justshootcamera.presentation.camera.PreviewPoint

internal data class PreviewFocusTarget(val indicatorPoint: PreviewPoint, val surfacePoint: Offset)

internal fun CoordinateTransformer.previewFocusTarget(
    touch: Offset,
    preview: IntSize,
    surface: IntSize,
): PreviewFocusTarget? {
    if (preview.width <= 0 || preview.height <= 0 || surface.width <= 0 || surface.height <= 0) return null
    if (touch.x !in 0f..preview.width.toFloat() || touch.y !in 0f..preview.height.toFloat()) return null

    // CameraX supplies the inverse of its display transform, including rotation and mirroring.
    // With ContentScale.Fit the empty margins map outside the original surface.
    val pixel = touch.transform()
    if (pixel.x !in 0f..surface.width.toFloat() || pixel.y !in 0f..surface.height.toFloat()) return null
    return PreviewFocusTarget(
        indicatorPoint = PreviewPoint(touch.x / preview.width, touch.y / preview.height),
        surfacePoint = pixel,
    )
}

internal fun Modifier.previewFocusGestures(
    onTap: (Offset) -> Unit,
    onLongPress: (Offset) -> Unit,
): Modifier = pointerInput(Unit) {
    // One detector consumes the release after a long press, so it cannot also produce a tap.
    detectTapGestures(onTap = onTap, onLongPress = onLongPress)
}

@Composable
internal fun CameraPreview(
    request: SurfaceRequest,
    focus: PreviewFocusController,
    gesturesEnabled: Boolean,
) {
    val transformer = remember(request) { MutableCoordinateTransformer() }
    var preview by remember(request) { mutableStateOf(IntSize.Zero) }
    var streaming by remember(request) { mutableStateOf(false) }
    val surface = IntSize(request.resolution.width, request.resolution.height)

    fun select(touch: Offset, lock: Boolean) {
        val hit = transformer.previewFocusTarget(touch, preview, surface) ?: return
        val point = PreviewPoint(hit.surfacePoint.x / surface.width, hit.surfacePoint.y / surface.height)
        if (lock) focus.onLongPress(point, hit.indicatorPoint) else focus.onTap(point, hit.indicatorPoint)
    }

    // OPEN can precede the first frame. Detaching the detector while busy also prevents
    // a press started during saving from turning into a tap when the shutter becomes ready.
    val modifier = Modifier.fillMaxSize()
    CameraXViewfinder(
        surfaceRequest = request,
        modifier = if (!streaming || !gesturesEnabled) modifier else modifier
            .onSizeChanged { preview = it }
            .previewFocusGestures(
                onTap = { select(it, lock = false) },
                onLongPress = { select(it, lock = true) },
            ),
        coordinateTransformer = transformer,
        contentScale = ContentScale.Fit,
        isTapToFocusEnabled = false,
        onStreamStateChanged = { streaming = it == Preview.STREAM_STATE_STREAMING },
    )
}
