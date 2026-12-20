package dev.alexmdev.justshootcamera.camera

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class JpegDimensionsTest {

    @Test
    fun landscapeSourceIsReducedProportionally() {
        assertEquals(JpegDimensions(1920, 1440), JpegDimensions(4000, 3000).fitWithin(1920))
    }

    @Test
    fun portraitSourceIsReducedProportionally() {
        assertEquals(JpegDimensions(1440, 1920), JpegDimensions(3000, 4000).fitWithin(1920))
    }

    @Test
    fun sourceAtLimitKeepsOriginalDimensions() {
        assertEquals(JpegDimensions(1280, 960), JpegDimensions(1280, 960).fitWithin(1280))
    }

    @Test
    fun smallerSourceIsNeverUpscaled() {
        assertEquals(JpegDimensions(640, 480), JpegDimensions(640, 480).fitWithin(2560))
    }

    @Test
    fun wideSourceKeepsItsNonStandardAspectRatio() {
        assertEquals(JpegDimensions(1920, 480), JpegDimensions(4000, 1000).fitWithin(1920))
    }

    @Test
    fun tallSourceKeepsItsNonStandardAspectRatio() {
        assertEquals(JpegDimensions(320, 1280), JpegDimensions(1000, 4000).fitWithin(1280))
    }

    @Test
    fun squareSourceKeepsBothEdgesAtTheLimit() {
        assertEquals(JpegDimensions(1280, 1280), JpegDimensions(3000, 3000).fitWithin(1280))
    }

    @Test
    fun fractionalScaleRoundsDownWithoutExceedingMaximum() {
        val fitted = JpegDimensions(4033, 3025).fitWithin(1280)

        assertEquals(JpegDimensions(1280, 960), fitted)
        assertTrue(maxOf(fitted.width, fitted.height) <= 1280)
    }

    @Test
    fun roundingDoesNotTurnANearSquareIntoAnOversizedImage() {
        assertEquals(JpegDimensions(1280, 1279), JpegDimensions(1281, 1280).fitWithin(1280))
        assertEquals(JpegDimensions(1279, 1280), JpegDimensions(1280, 1281).fitWithin(1280))
    }

    @Test
    fun largeIntegerDimensionsDoNotOverflowDuringMultiplication() {
        assertEquals(
            JpegDimensions(2560, 2559),
            JpegDimensions(Int.MAX_VALUE, Int.MAX_VALUE - 1).fitWithin(2560),
        )
    }

    @Test
    fun subpixelShortEdgeStillHasOnePixel() {
        assertEquals(JpegDimensions(1, 1280), JpegDimensions(1, Int.MAX_VALUE).fitWithin(1280))
        assertEquals(JpegDimensions(1280, 1), JpegDimensions(Int.MAX_VALUE, 1).fitWithin(1280))
    }

    @Test
    fun singlePixelTargetProducesPositiveBounds() {
        assertEquals(JpegDimensions(1, 1), JpegDimensions(4000, 3000).fitWithin(1))
    }

    @Test
    fun zeroOrNegativeSourceBoundsAreRejected() {
        assertFailsWith<IllegalArgumentException> { JpegDimensions(0, 100) }
        assertFailsWith<IllegalArgumentException> { JpegDimensions(100, 0) }
        assertFailsWith<IllegalArgumentException> { JpegDimensions(-1, 100) }
        assertFailsWith<IllegalArgumentException> { JpegDimensions(100, -1) }
    }

    @Test
    fun zeroOrNegativeTargetsAreRejected() {
        val source = JpegDimensions(640, 480)
        assertFailsWith<IllegalArgumentException> { source.fitWithin(0) }
        assertFailsWith<IllegalArgumentException> { source.fitWithin(-1) }
    }
}
