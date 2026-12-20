package dev.alexmdev.justshootcamera.presentation.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alexmdev.justshootcamera.domain.gateway.GalleryPhotoSource
import dev.alexmdev.justshootcamera.domain.model.GalleryPhoto
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal sealed interface GalleryUiState {
    data object Loading : GalleryUiState
    data object Empty : GalleryUiState
    data object Error : GalleryUiState
    data class Photos(val items: List<GalleryPhoto>) : GalleryUiState
}

internal class GalleryViewModel(private val photoSource: GalleryPhotoSource) : ViewModel() {
    private val _uiState = MutableStateFlow<GalleryUiState>(GalleryUiState.Loading)
    val uiState = _uiState.asStateFlow()
    private var refresh: Job? = null

    fun loadIfNeeded() {
        // Android can restore the viewer directly after process death, before the grid resumes.
        if (_uiState.value == GalleryUiState.Loading && refresh?.isActive != true) onOpened()
    }

    fun onOpened() {
        refresh?.cancel()
        refresh = viewModelScope.launch {
            val result = photoSource.listPhotos()
            // A canceled platform query may still complete. Only the current visit may publish it.
            ensureActive()
            _uiState.value = result.fold(
                onSuccess = { photos ->
                    if (photos.isEmpty()) GalleryUiState.Empty
                    else GalleryUiState.Photos(photos.sortedByDescending { it.takenAtMillis })
                },
                onFailure = { GalleryUiState.Error },
            )
        }
    }
}
