package dev.alexmdev.justshootcamera.camera

internal data class JpegDimensions(val width: Int, val height: Int) {

    init {
        require(width > 0 && height > 0) { "JPEG dimensions must be positive." }
    }

    fun fitWithin(maxLongEdge: Int): JpegDimensions {
        require(maxLongEdge > 0) { "The maximum long edge must be positive." }
        if (maxOf(width, height) <= maxLongEdge) return this

        // A long-edge limit does not choose an aspect ratio. Set only the longer edge and
        // scale the other proportionally, rounding down so neither edge exceeds the limit.
        // Long arithmetic also avoids overflow when inspecting unusually large source bounds.
        return if (width >= height) {
            JpegDimensions(
                width = maxLongEdge,
                height = (height.toLong() * maxLongEdge / width).toInt().coerceAtLeast(1),
            )
        } else {
            JpegDimensions(
                width = (width.toLong() * maxLongEdge / height).toInt().coerceAtLeast(1),
                height = maxLongEdge,
            )
        }
    }
}
