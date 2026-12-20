package dev.alexmdev.justshootcamera.ui.camera

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.asFlow
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.SubcomposeAsyncImage
import dev.alexmdev.justshootcamera.camera.CameraXCameraSession
import dev.alexmdev.justshootcamera.domain.model.CapturePhotoError
import dev.alexmdev.justshootcamera.domain.model.CapturePhotoResult
import dev.alexmdev.justshootcamera.gallery.androidPhotoUri
import dev.alexmdev.justshootcamera.presentation.camera.CameraAvailability
import dev.alexmdev.justshootcamera.presentation.camera.CameraCaptureStatus
import dev.alexmdev.justshootcamera.presentation.camera.CameraViewModel
import dev.alexmdev.justshootcamera.presentation.camera.PreviewFocusController
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.koin.compose.getKoin
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun AndroidCameraHost(
    gridControls: CompositionGridControls? = null,
    content: @Composable (cameraDestination: @Composable (onOpenGallery: (() -> Unit)?, isCurrent: Boolean) -> Unit) -> Unit,
) {
    val koin = getKoin()
    val owner = remember(koin) { AndroidCameraScreenOwner(koin) }
    content { onOpenGallery, isCurrent ->
        AndroidCameraRoute(owner, onOpenGallery, isCurrent, gridControls)
    }
}

@Composable
private fun AndroidCameraRoute(
    owner: AndroidCameraScreenOwner,
    onOpenGallery: (() -> Unit)?,
    isCurrent: Boolean,
    gridControls: CompositionGridControls?,
) {
    var selectedGridName by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedGrid = gridControls?.options?.firstOrNull {
        it.grid.name == selectedGridName && it.access == CompositionGridAccess.Available
    }?.grid
    val context = LocalContext.current

    val activity = checkNotNull(LocalActivity.current)

    // Navigation 3 caps the scene at STARTED during a transition. Wait for RESUMED before
    // opening the camera, and use the committed route to distinguish a predictive preview.
    val entryLifecycleOwner = LocalLifecycleOwner.current
    val entryLifecycleState by entryLifecycleOwner.lifecycle.currentStateFlow.collectAsState()
    val view = LocalView.current
    if (isCurrent) {
        DisposableEffect(activity, view) {
            val bars = WindowCompat.getInsetsController(activity.window, view)
            val lightStatusBar = bars.isAppearanceLightStatusBars
            val lightNavigationBar = bars.isAppearanceLightNavigationBars
            bars.isAppearanceLightStatusBars = false
            bars.isAppearanceLightNavigationBars = false
            onDispose {
                bars.isAppearanceLightStatusBars = lightStatusBar
                bars.isAppearanceLightNavigationBars = lightNavigationBar
            }
        }
    }

    val viewModel = koinViewModel<CameraViewModel>(
        viewModelStoreOwner = owner,
        scope = owner.scope
    )
    val uiState by viewModel.uiState.collectAsStateWithLifecycle(
        lifecycleOwner = entryLifecycleOwner,
    )
    val isGalleryPreviewVisible = onOpenGallery != null && isCurrent && entryLifecycleState == Lifecycle.State.RESUMED
    DisposableEffect(viewModel, isGalleryPreviewVisible) {
        viewModel.onGalleryPreviewVisibilityChanged(isGalleryPreviewVisible)
        onDispose { viewModel.onGalleryPreviewVisibilityChanged(false) }
    }
    val galleryPhotoId by viewModel.galleryPreviewPhotoId.collectAsStateWithLifecycle(
        lifecycleOwner = entryLifecycleOwner,
    )
    val surfaceRequest by owner.session.surfaceRequests.collectAsStateWithLifecycle(
        lifecycleOwner = entryLifecycleOwner,
    )
    val messages = remember(owner) { SnackbarHostState() }
    val focus = remember(owner, viewModel) {
        PreviewFocusController(
            scope = owner.coroutineScope,
            cameraState = viewModel.uiState,
            requestFocus = owner.session::requestFocus,
            cancelFocus = owner.session::cancelFocus,
            showMessage = { messages.showSnackbar(it) },
        )
    }
    DisposableEffect(focus) {
        onDispose { focus.close() }
    }

    var retryVersion by remember { mutableIntStateOf(0) }
    var cameraRequested by rememberSaveable { mutableStateOf(false) }
    var storageRequested by rememberSaveable { mutableStateOf(false) }
    var permissionRequestRunning by rememberSaveable { mutableStateOf(false) }
    var storageGranted by remember { mutableStateOf(context.hasPhotoStoragePermission()) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        permissionRequestRunning = false
        // Permission results refresh availability only. They never replay a shutter action.
        retryVersion++
    }
    val storagePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        permissionRequestRunning = false
        storageGranted = context.hasPhotoStoragePermission()
    }
    val settingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        permissionRequestRunning = false
        storageGranted = context.hasPhotoStoragePermission()
        retryVersion++
    }
    val openSettings = {
        permissionRequestRunning = true
        settingsLauncher.launch(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            ),
        )
    }
    val cameraNeedsSettings =
        cameraRequested && !ActivityCompat.shouldShowRequestPermissionRationale(
            activity, Manifest.permission.CAMERA,
        )
    val storageNeedsSettings = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P && storageRequested &&
            !ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
    val requestCameraPermission = {
        if (!owner.isClosed && !permissionRequestRunning) {
            when {
                context.hasCameraPermission() -> retryVersion++
                cameraNeedsSettings -> openSettings()
                else -> {
                    cameraRequested = true
                    permissionRequestRunning = true
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            }
        }
    }
    val requestStoragePermission = {
        if (!owner.isClosed && !permissionRequestRunning && Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            if (storageNeedsSettings) {
                openSettings()
            } else {
                storageRequested = true
                permissionRequestRunning = true
                storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
    }

    fun updateAvailability(availability: CameraAvailability) {
        when (availability) {
            CameraAvailability.Ready, CameraAvailability.Initializing -> Unit
            CameraAvailability.Paused -> owner.session.resetLighting(keepFlash = true)
            else -> owner.session.resetLighting()
        }
        viewModel.onCameraAvailabilityChanged(availability)
    }

    DisposableEffect(owner, entryLifecycleOwner, isCurrent, retryVersion, view) {
        val initialization = if (isCurrent) owner.coroutineScope.launch {
            entryLifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                try {
                    storageGranted = context.hasPhotoStoragePermission()
                    if (!context.hasCameraPermission()) {
                        updateAvailability(CameraAvailability.PermissionDenied)
                    } else {
                        updateAvailability(CameraAvailability.Initializing)
                        owner.setActive(true)
                        val result = owner.session.initialize()
                        currentCoroutineContext().ensureActive()
                        if (!owner.isClosed) {
                            val availability = if (context.hasCameraPermission()) {
                                result.toCameraAvailability()
                            } else {
                                CameraAvailability.PermissionDenied
                            }
                            if (availability == CameraAvailability.Ready) {
                                launch {
                                    owner.session.trackCaptureRotation(
                                        currentDisplay = { view.display },
                                        followDeviceOrientation = onOpenGallery != null,
                                    )
                                }
                                var wasOpen = false
                                // A bound CameraX use case can temporarily lose the physical camera.
                                // Observe access while started so that interruption also clears the torch.
                                checkNotNull(owner.session.cameraState).asFlow().collect { state ->
                                    if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                                        val cameraAvailability = when {
                                            !context.hasCameraPermission() -> CameraAvailability.PermissionDenied
                                            state.type == CameraState.Type.OPEN && state.error == null -> {
                                                wasOpen = true
                                                CameraAvailability.Ready
                                            }
                                            wasOpen || state.error != null -> CameraAvailability.Unavailable
                                            else -> CameraAvailability.Initializing
                                        }
                                        updateAvailability(cameraAvailability)
                                    }
                                }
                            } else {
                                updateAvailability(availability)
                            }
                        }
                    }
                    awaitCancellation()
                } finally {
                    if (!owner.isClosed) {
                        try {
                            val availability = if (context.hasCameraPermission()) {
                                CameraAvailability.Paused
                            } else {
                                CameraAvailability.PermissionDenied
                            }
                            updateAvailability(availability)
                        } finally {
                            owner.setActive(false)
                        }
                    }
                }
            }
        } else null
        onDispose { initialization?.cancel() }
    }

    LaunchedEffect(owner, isCurrent, uiState.captureStatus) {
        val failure =
            (uiState.captureStatus as? CameraCaptureStatus.Completed)?.result as? CapturePhotoResult.Failure
        if (isCurrent && !owner.isClosed && failure != null) {
            storageGranted = context.hasPhotoStoragePermission()
            val availability = when {
                !context.hasCameraPermission() -> CameraAvailability.PermissionDenied
                !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) -> CameraAvailability.Paused
                failure.error == CapturePhotoError.CAMERA_UNAVAILABLE || owner.session.imageCapture == null ->
                    CameraAvailability.Unavailable

                else -> null
            }
            availability?.let(::updateAvailability)
        }
    }

    fun checkCameraAccess(): Boolean {
        if (!isCurrent || owner.isClosed) return false
        val unavailable = when {
            !context.hasCameraPermission() -> CameraAvailability.PermissionDenied
            !owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) -> CameraAvailability.Paused
            owner.session.imageCapture == null -> CameraAvailability.Unavailable
            else -> return true
        }
        updateAvailability(unavailable)
        return false
    }

    CameraScreen(
        uiState = uiState,
        onPresetCycleRequested = viewModel::onPresetCycleRequested,
        onLightingModeCycleRequested = {
            if (checkCameraAccess()) viewModel.onLightingModeCycleRequested()
        },
        onCaptureRequested = {
            // Recheck the platform at the intent boundary: collected UI state can be one frame old.
            // Storage denial leaves the live preview ready and offers a grant action independently.
            if (viewModel.uiState.value.canOperateCamera && checkCameraAccess()) {
                if (!context.hasPhotoStoragePermission()) {
                    storageGranted = false
                    requestStoragePermission()
                } else {
                    viewModel.onCaptureRequested()
                }
            }
        },
        onPermissionRequested = requestCameraPermission,
        onRetry = { retryVersion++ },
        cameraPermissionActionLabel = if (cameraNeedsSettings) "Open settings" else "Allow camera",
        cameraPermissionMessage = if (cameraNeedsSettings) {
            "Enable Camera permission in app settings, then return here."
        } else {
            "Camera access is needed to show the preview and take photos."
        },
        permissionMessage = if (!storageGranted && uiState.cameraAvailability == CameraAvailability.Ready) {
            "Storage access is needed to save photos on Android 7–9."
        } else {
            null
        },
        permissionActionLabel = if (storageNeedsSettings) "Open storage settings" else "Allow photo storage",
        onPermissionAction = requestStoragePermission,
        onOpenGallery = onOpenGallery?.let { openGallery ->
            {
                if (isCurrent && viewModel.uiState.value.captureStatus != CameraCaptureStatus.InProgress) {
                    viewModel.clearCaptureResult()
                    openGallery()
                }
            }
        },
        galleryThumbnail = galleryPhotoId?.let { id ->
            { fallback ->
                SubcomposeAsyncImage(
                    model = remember(id) { id.androidPhotoUri() },
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    loading = { fallback() },
                    error = { fallback() },
                )
            }
        },
        gridControl = gridControls?.let { controls ->
            { CompositionGridPicker(controls, selectedGrid, onGridSelected = { selectedGridName = it?.name }) }
        },
        showStatus = isCurrent && entryLifecycleState == Lifecycle.State.RESUMED,
        photoLocationControl = if (onOpenGallery != null) {
            { AndroidPhotoLocationControl(isCurrent && entryLifecycleState == Lifecycle.State.RESUMED) }
        } else null,
        previewContent = {
            val request = surfaceRequest
            val availability = uiState.cameraAvailability
            val canSupplySurface = isCurrent && availability != CameraAvailability.Paused &&
                availability != CameraAvailability.PermissionDenied
            if (request != null && canSupplySurface) {
                // CameraX can need this surface to finish opening. Supply it while the
                // lighting controls and shutter are still waiting for the OPEN state.
                val aspectRatio = owner.session.previewFrameAspectRatio
                Box(
                    if (aspectRatio != null) Modifier.aspectRatio(aspectRatio) else Modifier.fillMaxSize(),
                ) {
                    CameraPreview(request, focus, gesturesEnabled = uiState.canOperateCamera)
                    if (availability == CameraAvailability.Ready) {
                        selectedGrid?.let { CompositionGridOverlay(it, Modifier.matchParentSize()) }
                        PreviewFocusFeedback(focus, messages)
                    }
                }
            } else if (availability == CameraAvailability.Ready) {
                Text("Waiting for camera preview…")
            }
        },
    )
}

private fun Context.hasCameraPermission(): Boolean = hasPermission(Manifest.permission.CAMERA)

@Suppress("DEPRECATION")
private fun Context.hasPhotoStoragePermission(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q || hasPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)

private fun Context.hasPermission(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

internal fun CameraXCameraSession.InitializationResult.toCameraAvailability(): CameraAvailability =
    when (this) {
        CameraXCameraSession.InitializationResult.Ready -> CameraAvailability.Ready
        CameraXCameraSession.InitializationResult.Closed -> CameraAvailability.Unavailable
        is CameraXCameraSession.InitializationResult.PermissionDenied -> CameraAvailability.PermissionDenied
        is CameraXCameraSession.InitializationResult.CameraUnavailable -> CameraAvailability.Unavailable
        is CameraXCameraSession.InitializationResult.Failed -> {
            Log.e("AndroidCameraRoute", "Camera initialization failed", cause)
            CameraAvailability.Error
        }
    }
