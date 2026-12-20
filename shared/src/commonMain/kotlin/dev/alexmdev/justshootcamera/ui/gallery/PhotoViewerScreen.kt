package dev.alexmdev.justshootcamera.ui.gallery

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.alexmdev.justshootcamera.domain.gateway.PhotoDetailsSource
import dev.alexmdev.justshootcamera.domain.model.PhotoDetails
import dev.alexmdev.justshootcamera.domain.model.PhotoId
import dev.alexmdev.justshootcamera.domain.model.PhotoWhiteBalance
import dev.alexmdev.justshootcamera.presentation.gallery.PhotoDetailsUiState
import dev.alexmdev.justshootcamera.presentation.gallery.PhotoDetailsViewModel
import kotlin.math.abs
import kotlin.math.roundToLong

internal enum class PhotoViewerState { Loading, Ready, Unavailable }

@Composable
internal fun PhotoViewerScreen(
    photoId: PhotoId,
    source: PhotoDetailsSource,
    state: PhotoViewerState,
    image: @Composable () -> Unit,
) {
    var showDetails by rememberSaveable(photoId.value) { mutableStateOf(false) }
    val swipe = if (state == PhotoViewerState.Ready) Modifier.pointerInput(photoId) {
        val threshold = 48.dp.toPx()
        var distance = 0f
        detectVerticalDragGestures(
            onDragStart = { distance = 0f },
            onDragEnd = { if (distance <= -threshold) showDetails = true },
        ) { _, delta -> distance += delta }
    } else Modifier

    Box(Modifier.fillMaxSize().then(swipe), contentAlignment = Alignment.Center) {
        image()
        when (state) {
            PhotoViewerState.Loading -> CircularProgressIndicator()
            PhotoViewerState.Ready -> {
                TextButton(
                    onClick = { showDetails = true },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
                ) { Text("Details") }
            }
            PhotoViewerState.Unavailable -> GalleryMessage("This photo could not be opened.")
        }
    }
    if (showDetails && state == PhotoViewerState.Ready) {
        PhotoDetailsSheet(photoId, source, onDismiss = { showDetails = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhotoDetailsSheet(photoId: PhotoId, source: PhotoDetailsSource, onDismiss: () -> Unit) {
    val owner = rememberViewModelStoreOwner()
    val viewModel = viewModel(viewModelStoreOwner = owner) { PhotoDetailsViewModel(photoId, source) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // The sheet handles system Back before Navigation 3 pops the viewer entry.
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Photo details", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = onDismiss) { Text("Close") }
            }
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (val current = state) {
                    PhotoDetailsUiState.Loading -> CircularProgressIndicator()
                    PhotoDetailsUiState.Unavailable -> Text("Photo details are unavailable.")
                    is PhotoDetailsUiState.Ready -> PhotoDetailsContent(current.details)
                }
            }
        }
    }
}

@Composable
private fun PhotoDetailsContent(details: PhotoDetails) {
    details.capturedAt?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
    details.fileName?.let { DetailValue(it) }
    details.album?.let { DetailValue(it) }

    val pixels = details.displayedPixels
    if (pixels != null || details.fileSizeBytes != null) {
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        val imageValues = buildList {
            details.fileSizeBytes?.let { add(fileSizeLabel(it)) }
            if (pixels != null) {
                add("${pixels.width} × ${pixels.height}")
                add("${decimalLabel(pixels.megapixels, 2)} MP")
            }
        }
        DetailValue(imageValues.joinToString(" · "))
        if (pixels != null) {
            DetailValue(when {
                pixels.height > pixels.width -> "Portrait"
                pixels.width > pixels.height -> "Landscape"
                else -> "Square"
            })
        }
    }

    val exposureValues = listOfNotNull(
        details.iso?.let { "ISO $it" },
        details.focalLengthMm?.let { "${decimalLabel(it, 2)} mm" },
        details.aperture?.let { "f/${decimalLabel(it, 2)}" },
        details.exposureSeconds?.let(::exposureLabel),
        details.exposureCompensationEv?.let { "${decimalLabel(it, 2)} EV" },
        details.whiteBalance?.let { if (it == PhotoWhiteBalance.AUTO) "Auto WB" else "Manual WB" },
    )
    if (details.camera != null || details.lens != null || exposureValues.isNotEmpty()) {
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        details.camera?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
        details.lens?.let { DetailValue(it) }
        if (exposureValues.isNotEmpty()) DetailValue(exposureValues.joinToString(" · "))
    }

    details.location?.let {
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        Text("Location", style = MaterialTheme.typography.titleMedium)
        DetailValue("${decimalLabel(it.latitude, 5)}°, ${decimalLabel(it.longitude, 5)}°")
    }
}

@Composable
private fun DetailValue(value: String) {
    Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun fileSizeLabel(bytes: Long): String = when {
    bytes >= 1_000_000 -> "${decimalLabel(bytes / 1_000_000.0, 2)} MB"
    bytes >= 1_000 -> "${decimalLabel(bytes / 1_000.0, 2)} kB"
    else -> "$bytes B"
}

private fun exposureLabel(seconds: Double): String {
    val reciprocal = 1 / seconds
    val denominator = reciprocal.roundToLong()
    return if (seconds < 1 && abs(reciprocal - denominator) < 0.02) "1/$denominator s"
    else "${decimalLabel(seconds, 6)} s"
}

private fun decimalLabel(value: Double, digits: Int): String {
    val scale = (1..digits).fold(1L) { result, _ -> result * 10 }
    val rounded = (abs(value) * scale).roundToLong()
    val fraction = (rounded % scale).toString().padStart(digits, '0').trimEnd('0')
    val sign = if (value < 0 && rounded != 0L) "-" else ""
    val whole = "$sign${rounded / scale}"
    return if (fraction.isEmpty()) whole else "$whole.$fraction"
}
