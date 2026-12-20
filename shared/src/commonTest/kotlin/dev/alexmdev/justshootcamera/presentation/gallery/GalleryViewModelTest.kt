package dev.alexmdev.justshootcamera.presentation.gallery

import androidx.lifecycle.viewModelScope
import dev.alexmdev.justshootcamera.domain.gateway.GalleryPhotoSource
import dev.alexmdev.justshootcamera.domain.model.GalleryPhoto
import dev.alexmdev.justshootcamera.domain.model.PhotoId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

@OptIn(ExperimentalCoroutinesApi::class)
class GalleryViewModelTest {
    private lateinit var viewModel: GalleryViewModel

    @BeforeTest
    fun useControlledMainDispatcher() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @AfterTest
    fun releaseViewModelAndMainDispatcher() {
        if (::viewModel.isInitialized) viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun reopeningTheGalleryFetchesNewShotsAndKeepsExistingShotsNewestFirst() = runTest {
        val existing = GalleryPhoto(PhotoId("existing"), takenAtMillis = 100L)
        val recent = GalleryPhoto(PhotoId("recent"), takenAtMillis = 200L)
        val latest = GalleryPhoto(PhotoId("latest"), takenAtMillis = 300L)
        var savedPhotos = listOf(existing, recent)
        viewModel = GalleryViewModel(GalleryPhotoSource { Result.success(savedPhotos) })

        viewModel.onOpened()
        runCurrent()
        assertEquals(listOf(recent, existing), assertIs<GalleryUiState.Photos>(viewModel.uiState.value).items)

        savedPhotos = listOf(existing, latest, recent)
        viewModel.onOpened()
        runCurrent()
        assertEquals(listOf(latest, recent, existing), assertIs<GalleryUiState.Photos>(viewModel.uiState.value).items)
    }

    @Test
    fun anEmptyAlbumAndAStorageFailureHaveDifferentStates() = runTest {
        var result: Result<List<GalleryPhoto>> = Result.success(emptyList())
        viewModel = GalleryViewModel(GalleryPhotoSource { result })

        viewModel.onOpened()
        runCurrent()
        assertEquals(GalleryUiState.Empty, viewModel.uiState.value)

        result = Result.failure(IllegalStateException("Photo source unavailable"))
        viewModel.onOpened()
        runCurrent()
        assertEquals(GalleryUiState.Error, viewModel.uiState.value)
    }
}
