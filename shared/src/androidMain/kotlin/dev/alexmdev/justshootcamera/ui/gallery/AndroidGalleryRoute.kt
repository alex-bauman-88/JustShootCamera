package dev.alexmdev.justshootcamera.ui.gallery

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.SubcomposeAsyncImage
import coil3.compose.SubcomposeAsyncImageContent
import dev.alexmdev.justshootcamera.App
import dev.alexmdev.justshootcamera.domain.model.PhotoId
import dev.alexmdev.justshootcamera.gallery.AndroidPhotoDetailsSource
import dev.alexmdev.justshootcamera.gallery.canReadGalleryPhotos
import dev.alexmdev.justshootcamera.gallery.androidPhotoUri
import dev.alexmdev.justshootcamera.gallery.galleryAlbumGrant
import dev.alexmdev.justshootcamera.gallery.galleryAlbumPickerStart
import dev.alexmdev.justshootcamera.gallery.grantGalleryAlbum
import dev.alexmdev.justshootcamera.presentation.gallery.GalleryViewModel
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun AndroidGalleryHost(
    cameraDestination: @Composable (onOpenGallery: (() -> Unit)?, isCurrent: Boolean) -> Unit,
    banner: @Composable () -> Unit,
) {
    // Resolve the album above Navigation 3 so the grid and viewer read the same ordered list.
    val viewModel = koinViewModel<GalleryViewModel>()
    App(
        cameraDestination = cameraDestination,
        galleryDestination = { onOpenPhoto -> AndroidGalleryRoute(viewModel, onOpenPhoto, banner) },
        photoViewerDestination = { openedPhoto ->
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            LaunchedEffect(viewModel) { viewModel.loadIfNeeded() }
            GalleryPhotoPager(openedPhoto, state) { photoId -> AndroidPhotoViewerRoute(photoId) }
        },
    )
}

@Composable
private fun AndroidGalleryRoute(
    viewModel: GalleryViewModel,
    onOpenPhoto: (PhotoId) -> Unit,
    banner: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var canReadPhotos by remember { mutableStateOf(context.canReadGalleryPhotos()) }
    var hasFolderAccess by remember { mutableStateOf(context.galleryAlbumGrant() != null) }
    var folderMessage by remember { mutableStateOf<String?>(null) }
    val requestRead = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        canReadPhotos = context.canReadGalleryPhotos()
        viewModel.onOpened()
    }
    val selectAlbum = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) {
            folderMessage = try {
                if (context.grantGalleryAlbum(tree)) {
                    hasFolderAccess = true
                    viewModel.onOpened()
                    null
                } else {
                    "Select DCIM/JustShootCamera to include older shots."
                }
            } catch (_: SecurityException) {
                "Could not keep access to the folder. Try selecting it again."
            }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        canReadPhotos = context.canReadGalleryPhotos()
        hasFolderAccess = context.galleryAlbumGrant() != null
        viewModel.onOpened()
    }
    val allowStorage: (() -> Unit)? = if (canReadPhotos) null else {
        { requestRead.launch(Manifest.permission.READ_EXTERNAL_STORAGE) }
    }

    Column(Modifier.fillMaxSize()) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !hasFolderAccess) {
            TextButton(
                onClick = { selectAlbum.launch(galleryAlbumPickerStart) },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) { Text("Show older photos") }
            folderMessage?.let { Text(it, modifier = Modifier.align(Alignment.CenterHorizontally)) }
        }
        Box(Modifier.weight(1f)) {
            GalleryScreen(
                state = state,
                onPhotoSelected = onOpenPhoto,
                banner = banner,
                onAllowStorage = allowStorage,
                thumbnail = { photo ->
                    AsyncImage(
                        model = remember(photo.id) { photo.id.androidPhotoUri() },
                        contentDescription = "Photo",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                },
            )
        }
    }
}

@Composable
internal fun AndroidPhotoViewerRoute(photoId: PhotoId) {
    val context = LocalContext.current.applicationContext
    val source = remember(context) { AndroidPhotoDetailsSource(context) }
    SubcomposeAsyncImage(
        model = remember(photoId) { photoId.androidPhotoUri() },
        contentDescription = "Photo",
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Fit,
        loading = { PhotoViewerScreen(photoId, source, PhotoViewerState.Loading) {} },
        success = { PhotoViewerScreen(photoId, source, PhotoViewerState.Ready) { SubcomposeAsyncImageContent() } },
        error = { PhotoViewerScreen(photoId, source, PhotoViewerState.Unavailable) {} },
    )
}
