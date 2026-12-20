package dev.alexmdev.justshootcamera.domain.model

internal data class PhotoCoordinates(val latitude: Double, val longitude: Double)

internal data class PhotoPixels(val width: Int, val height: Int) {
    val megapixels: Double get() = width.toLong() * height / 1_000_000.0
}

internal data class PhotoDetails(
    val fileName: String?,
    val album: String?,
    val capturedAt: String?,
    val fileSizeBytes: Long?,
    val storedPixels: PhotoPixels?,
    val rotationDegrees: Int,
    val camera: String?,
    val lens: String?,
    val focalLengthMm: Double?,
    val aperture: Double?,
    val iso: Int?,
    val exposureSeconds: Double?,
    val exposureCompensationEv: Double?,
    val whiteBalance: PhotoWhiteBalance?,
    val location: PhotoCoordinates?,
) {
    // A quarter turn swaps the displayed axes, including for mirrored EXIF orientations.
    val displayedPixels: PhotoPixels?
        get() = storedPixels?.let {
            if (rotationDegrees % 180 == 0) it else PhotoPixels(it.height, it.width)
        }
}

internal enum class PhotoWhiteBalance { AUTO, MANUAL }
