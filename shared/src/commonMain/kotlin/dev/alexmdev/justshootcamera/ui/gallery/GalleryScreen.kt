package dev.alexmdev.justshootcamera.ui.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.alexmdev.justshootcamera.domain.model.GalleryPhoto
import dev.alexmdev.justshootcamera.domain.model.PhotoId
import dev.alexmdev.justshootcamera.presentation.gallery.GalleryUiState

@Composable
internal fun GalleryPage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) { Text("Back") }
            Text(title, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleLarge)
        }
        Box(Modifier.fillMaxWidth().weight(1f)) { content() }
    }
}

@Composable
internal fun GalleryScreen(
    state: GalleryUiState,
    onPhotoSelected: (PhotoId) -> Unit,
    thumbnail: @Composable (GalleryPhoto) -> Unit,
    banner: (@Composable () -> Unit)? = null,
    onAllowStorage: (() -> Unit)? = null,
) {
    val gridState = rememberLazyGridState()
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            when (state) {
                GalleryUiState.Loading -> CircularProgressIndicator()
                GalleryUiState.Empty -> GalleryMessage("No JustShootCamera photos yet.")
                GalleryUiState.Error -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    GalleryMessage("Could not load photos.")
                    if (onAllowStorage != null) {
                        TextButton(onClick = onAllowStorage) { Text("Allow photo storage") }
                    }
                }
                is GalleryUiState.Photos -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 100.dp),
                    modifier = Modifier.fillMaxSize().testTag("gallery-grid"),
                    state = gridState,
                    contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(state.items, key = { it.id.value }) { photo ->
                        Box(
                            Modifier.aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable(role = Role.Button, onClickLabel = "View photo") {
                                    onPhotoSelected(photo.id)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            thumbnail(photo)
                        }
                    }
                }
            }
        }
        if (banner != null) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { banner() }
        }
    }
}

@Composable
internal fun GalleryMessage(message: String) {
    Text(message, modifier = Modifier.padding(16.dp), textAlign = TextAlign.Center)
}
