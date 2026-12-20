package dev.alexmdev.justshootcamera.ui.gallery

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import dev.alexmdev.justshootcamera.domain.model.PhotoId
import dev.alexmdev.justshootcamera.presentation.gallery.GalleryUiState

@Composable
internal fun GalleryPhotoPager(
    openedPhoto: PhotoId,
    galleryState: GalleryUiState,
    photoContent: @Composable (PhotoId) -> Unit,
) {
    var selectedId by rememberSaveable(openedPhoto.value) { mutableStateOf(openedPhoto.value) }
    if (galleryState == GalleryUiState.Loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    // Take the order directly from the grid. Hold it for this visit so a late refresh cannot
    // move the boundaries or switch photographs underneath an in-progress swipe.
    val photoIds = remember(openedPhoto) {
        val selected = PhotoId(selectedId)
        val gridIds = (galleryState as? GalleryUiState.Photos)?.items.orEmpty().map { it.id }
        if (selected in gridIds) gridIds else listOf(selected) + gridIds
    }
    // Save the photo ID above, not the numeric page index, because the album can change while
    // the app is closed. The back stack still contains only the one viewer destination.
    val pagerState = remember(photoIds) {
        PagerState(currentPage = photoIds.indexOf(PhotoId(selectedId))) { photoIds.size }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { selectedId = photoIds[it].value }
    }

    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize().testTag("gallery-photo-pager"),
        key = { photoIds[it].value },
        userScrollEnabled = photoIds.size > 1,
    ) { index -> photoContent(photoIds[index]) }
}
