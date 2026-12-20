package dev.alexmdev.justshootcamera.ui.camera

import androidx.camera.viewfinder.compose.MutableCoordinateTransformer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.unit.IntSize
import dev.alexmdev.justshootcamera.presentation.camera.PreviewPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PreviewFocusCoordinatesTest {
    private val surface = IntSize(800, 600)

    @Test
    fun landscapeTapNearTheEdgeMetersTheImageButDrawsTheFrameUnderTheFinger() {
        // Fit scales the image by 1.5 and leaves 300 px on either side.
        val preview = IntSize(1_800, 900)
        val transform = MutableCoordinateTransformer(Matrix().apply {
            this[0, 0] = 2f / 3f
            this[1, 1] = 2f / 3f
            this[3, 0] = -200f
        })

        val hit = assertNotNull(transform.previewFocusTarget(Offset(1_470f, 225f), preview, surface))
        assertEquals(PreviewPoint(1_470f / 1_800f, 0.25f), hit.indicatorPoint)
        assertEquals(Offset(780f, 150f), hit.surfacePoint)
        assertNull(transform.previewFocusTarget(Offset(299f, 225f), preview, surface))
        assertNull(transform.previewFocusTarget(Offset(1_501f, 225f), preview, surface))
    }

    @Test
    fun portraitUsesTheViewfinderRotationAndIgnoresTheTopAndBottomMargins() {
        // The rotated image spans y = 200..1000. Its top right is the surface origin.
        val preview = IntSize(600, 1_200)
        val transform = MutableCoordinateTransformer(Matrix().apply {
            this[0, 0] = 0f
            this[1, 0] = 1f
            this[3, 0] = -200f
            this[0, 1] = -1f
            this[1, 1] = 0f
            this[3, 1] = 600f
        })

        val hit = assertNotNull(transform.previewFocusTarget(Offset(570f, 300f), preview, surface))
        assertEquals(PreviewPoint(0.95f, 0.25f), hit.indicatorPoint)
        assertEquals(Offset(100f, 30f), hit.surfacePoint)
        assertNull(transform.previewFocusTarget(Offset(570f, 199f), preview, surface))
        assertNull(transform.previewFocusTarget(Offset(570f, 1_001f), preview, surface))
    }
}
