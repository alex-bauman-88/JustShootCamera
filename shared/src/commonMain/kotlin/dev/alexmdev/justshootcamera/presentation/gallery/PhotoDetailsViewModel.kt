package dev.alexmdev.justshootcamera.presentation.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.alexmdev.justshootcamera.domain.gateway.PhotoDetailsSource
import dev.alexmdev.justshootcamera.domain.model.PhotoDetails
import dev.alexmdev.justshootcamera.domain.model.PhotoId
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal sealed interface PhotoDetailsUiState {
    data object Loading : PhotoDetailsUiState
    data object Unavailable : PhotoDetailsUiState
    data class Ready(val details: PhotoDetails) : PhotoDetailsUiState
}

internal class PhotoDetailsViewModel(photoId: PhotoId, source: PhotoDetailsSource) : ViewModel() {
    private val _uiState = MutableStateFlow<PhotoDetailsUiState>(PhotoDetailsUiState.Loading)
    val uiState = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val result = source.read(photoId)
            ensureActive()
            _uiState.value = result.fold(PhotoDetailsUiState::Ready) { PhotoDetailsUiState.Unavailable }
        }
    }
}
