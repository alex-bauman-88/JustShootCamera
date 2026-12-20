package dev.alexmdev.justshootcamera.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.alexmdev.justshootcamera.domain.model.CameraLightingState
import dev.alexmdev.justshootcamera.domain.model.CapturePhotoError
import dev.alexmdev.justshootcamera.domain.model.CapturePhotoResult
import dev.alexmdev.justshootcamera.domain.model.LightingMode
import dev.alexmdev.justshootcamera.domain.model.PhotoResolutionPreset
import dev.alexmdev.justshootcamera.presentation.camera.CameraAvailability
import dev.alexmdev.justshootcamera.presentation.camera.CameraCaptureStatus
import dev.alexmdev.justshootcamera.presentation.camera.CameraUiState
import kotlinx.coroutines.delay

@Composable
fun CameraScreen(
    uiState: CameraUiState,
    onPresetCycleRequested: () -> Unit,
    onLightingModeCycleRequested: () -> Unit,
    onCaptureRequested: () -> Unit,
    onPermissionRequested: () -> Unit,
    onRetry: (() -> Unit)?,
    previewContent: @Composable () -> Unit,
    cameraPermissionActionLabel: String = "Allow camera",
    cameraPermissionMessage: String? = null,
    permissionMessage: String? = null,
    permissionActionLabel: String? = null,
    onPermissionAction: () -> Unit = {},
    onOpenGallery: (() -> Unit)? = null,
    gridControl: (@Composable () -> Unit)? = null,
    showStatus: Boolean = true,
    photoLocationControl: (@Composable () -> Unit)? = null,
    galleryThumbnail: (@Composable (fallback: @Composable () -> Unit) -> Unit)? = null,
) {
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
            val compact = maxHeight < 360.dp
            Column(Modifier.fillMaxSize()) {
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    previewContent()

                    // Draw over the viewfinder. Only the buttons consume touches, so other taps
                    // near the top still reach the Android viewfinder's focus handler.
                    Box(
                        Modifier.align(Alignment.TopCenter).fillMaxWidth().background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.72f),
                                0.75f to Color.Black.copy(alpha = 0.62f),
                                1f to Color.Transparent,
                            ),
                        ).windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                        ).padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 16.dp),
                    ) {
                        // Keep the location icon physically left of the lighting control in RTL layouts too.
                        Row(
                            modifier = Modifier.align(AbsoluteAlignment.CenterLeft),
                            horizontalArrangement = Arrangement.Absolute.Left,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            photoLocationControl?.invoke()
                            if (uiState.cameraAvailability == CameraAvailability.Ready &&
                                uiState.lighting.supportedModes.isNotEmpty()
                            ) {
                                CameraLightingButton(
                                    uiState = uiState,
                                    onCycleRequested = onLightingModeCycleRequested,
                                    modifier = Modifier.absoluteOffset(x = -LightingControlInset),
                                )
                            }
                        }
                        TextButton(
                            onClick = onPresetCycleRequested,
                            modifier = Modifier.align(AbsoluteAlignment.CenterRight)
                                .defaultMinSize(minWidth = 88.dp, minHeight = 48.dp)
                                .semantics {
                                    contentDescription = "Photo resolution"
                                    stateDescription = uiState.selectedPreset.name
                                },
                            colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                        ) {
                            Text(uiState.selectedPreset.name)
                        }
                    }

                    if (showStatus) CameraStatus(
                        uiState = uiState,
                        modifier = Modifier.align(
                            if (uiState.cameraAvailability == CameraAvailability.Ready) {
                                Alignment.BottomCenter
                            } else {
                                Alignment.Center
                            },
                        ).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                            .padding(8.dp).heightIn(max = maxHeight * 0.55f),
                        cameraPermissionActionLabel = cameraPermissionActionLabel,
                        cameraPermissionMessage = cameraPermissionMessage,
                        onPermissionRequested = onPermissionRequested,
                        onRetry = onRetry,
                        permissionMessage = permissionMessage,
                        permissionActionLabel = permissionActionLabel,
                        onPermissionAction = onPermissionAction,
                    )
                }

                Box(
                    Modifier.fillMaxWidth().windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom),
                    ).height(if (compact) 80.dp else 112.dp),
                ) {
                    IconButton(
                        onClick = onCaptureRequested,
                        enabled = uiState.canOperateCamera,
                        modifier = Modifier.align(Alignment.Center).size(if (compact) 64.dp else 80.dp)
                            .semantics { contentDescription = "Take photo" },
                        colors = cameraIconColors(),
                    ) {
                        val color = LocalContentColor.current
                        Canvas(Modifier.fillMaxSize().padding(5.dp)) {
                            val ringWidth = 2.dp.toPx()
                            drawCircle(color, radius = size.minDimension / 2 - ringWidth / 2, style = Stroke(ringWidth))
                            drawCircle(color, radius = size.minDimension / 2 - 6.dp.toPx())
                        }
                    }
                    if (onOpenGallery != null) {
                        GalleryButton(
                            onClick = onOpenGallery,
                            enabled = uiState.captureStatus != CameraCaptureStatus.InProgress,
                            thumbnail = galleryThumbnail,
                            modifier = Modifier.align(AbsoluteAlignment.CenterLeft).windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Left),
                            ).padding(start = 16.dp),
                        )
                    }
                    if (gridControl != null) {
                        Box(
                            Modifier.align(AbsoluteAlignment.CenterRight)
                                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Right))
                                .padding(end = 16.dp),
                        ) { gridControl() }
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraLightingButton(
    uiState: CameraUiState,
    onCycleRequested: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mode = uiState.lighting.activeMode
    IconButton(
        onClick = onCycleRequested,
        enabled = uiState.canOperateCamera,
        modifier = modifier.size(48.dp).semantics {
            contentDescription = "Camera light"
            stateDescription = when (mode) {
                LightingMode.OFF -> "Off"
                LightingMode.FLASH -> "Flash"
                LightingMode.TORCH -> "Torch"
            }
        },
        colors = cameraIconColors(),
    ) {
        CameraGlyph(
            when (mode) {
                LightingMode.OFF -> LightOffGlyph
                LightingMode.FLASH -> FlashGlyph
                LightingMode.TORCH -> TorchGlyph
            },
            modifier = Modifier.absolutePadding(right = LightingControlInset * 2),
        )
    }
}

@Composable
private fun CameraStatus(
    uiState: CameraUiState,
    modifier: Modifier,
    cameraPermissionActionLabel: String,
    cameraPermissionMessage: String?,
    onPermissionRequested: () -> Unit,
    onRetry: (() -> Unit)?,
    permissionMessage: String?,
    permissionActionLabel: String?,
    onPermissionAction: () -> Unit,
) {
    val availabilityMessage = when (uiState.cameraAvailability) {
        CameraAvailability.Initializing -> "Preparing camera…"
        CameraAvailability.Ready -> null
        CameraAvailability.PermissionDenied -> cameraPermissionMessage
            ?: "Camera permission is required to show the preview and take photos."
        CameraAvailability.Unavailable -> "No compatible camera is available."
        CameraAvailability.Error -> "The camera could not start. Please try again."
        CameraAvailability.Paused -> "Camera paused. Return to the app to take a photo."
    }
    val status = uiState.captureStatus
    val saved = status == CameraCaptureStatus.Completed(CapturePhotoResult.Success)
    var showSaved by remember(status) { mutableStateOf(saved) }
    LaunchedEffect(status) {
        if (saved) {
            delay(2_000)
            showSaved = false
        }
    }
    val captureMessage = when (status) {
        CameraCaptureStatus.Idle -> null
        CameraCaptureStatus.InProgress -> "Taking and saving photo…"
        is CameraCaptureStatus.Completed -> if (!saved || showSaved) captureResultMessage(status.result) else null
    }
    val lightingMessage = if (uiState.lightingChangeFailed) "Could not change the camera light. Try again." else null
    if (availabilityMessage == null && permissionMessage == null && captureMessage == null && lightingMessage == null) return

    Column(
        modifier = modifier.background(Color.Black.copy(alpha = 0.8f), RoundedCornerShape(12.dp))
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        availabilityMessage?.let { Text(it, textAlign = TextAlign.Center) }
        when (uiState.cameraAvailability) {
            CameraAvailability.PermissionDenied -> CameraStatusAction(cameraPermissionActionLabel, onPermissionRequested)
            CameraAvailability.Unavailable, CameraAvailability.Error -> {
                if (onRetry != null) CameraStatusAction("Retry camera", onRetry)
            }
            else -> Unit
        }
        if (permissionMessage != null) {
            Text(permissionMessage, textAlign = TextAlign.Center)
            if (permissionActionLabel != null) CameraStatusAction(permissionActionLabel, onPermissionAction)
        }
        captureMessage?.let { Text(it, textAlign = TextAlign.Center) }
        lightingMessage?.let { Text(it, textAlign = TextAlign.Center) }
    }
}

@Composable
private fun CameraStatusAction(label: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
    ) { Text(label) }
}

@Composable
internal fun cameraIconColors() = IconButtonDefaults.iconButtonColors(
    contentColor = Color.White,
    disabledContentColor = Color.White.copy(alpha = 0.38f),
)

@Composable
private fun GalleryButton(
    onClick: () -> Unit,
    enabled: Boolean,
    thumbnail: (@Composable (fallback: @Composable () -> Unit) -> Unit)?,
    modifier: Modifier,
) {
    Box(
        modifier.size(48.dp).clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Gallery" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(10.dp))) {
            val fallback: @Composable () -> Unit = {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val color = if (enabled) Color.White else Color.White.copy(alpha = 0.38f)
                    CompositionLocalProvider(LocalContentColor provides color) {
                        CameraGlyph(GalleryGlyph)
                    }
                }
            }
            if (thumbnail == null) fallback() else thumbnail(fallback)
        }
    }
}

@Composable
internal fun CameraGlyph(path: Path, modifier: Modifier = Modifier) {
    val color = LocalContentColor.current
    Canvas(modifier.size(CameraGlyphSize)) {
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) { drawPath(path, color) }
    }
}

private val CameraGlyphSize = 24.dp
private val LightingControlInset = 8.dp

private val FlashGlyph = PathParser().parsePathString("M14,2 L5,14 H11 L10,22 L19,10 H13 Z").toPath()
private val LightOffGlyph = PathParser().parsePathString(
    "M14,2 L10.8,6.3 L13.1,8.6 Z M19,10 H14.5 L17.1,12.6 Z " +
        "M7.3,10.9 L5,14 H11 L10,22 L14.5,15.9 Z M3.7,2.3 L21.7,20.3 L20.3,21.7 L2.3,3.7 Z",
).toPath()
private val TorchGlyph = PathParser().parsePathString(
    "M6,2 H18 V5 H6 Z M6,7 H18 V9 L15,13 V20 Q15,22 13,22 H11 Q9,22 9,20 V13 L6,9 Z",
).toPath()
private val GalleryGlyph = PathParser().parsePathString(
    "M4,2 H20 Q22,2 22,4 V20 Q22,22 20,22 H4 Q2,22 2,20 V4 Q2,2 4,2 Z " +
        "M4,4 V15 L8,11 L13,16 L16,13 L20,17 V4 Z M4,18 V20 H20 L16,16 L13,19 L8,14 Z " +
        "M16,6 A2,2 0 1,0 16,10 A2,2 0 1,0 16,6 Z",
).toPath().apply { fillType = PathFillType.EvenOdd }

private fun captureResultMessage(result: CapturePhotoResult): String = when (result) {
    CapturePhotoResult.Success -> "Photo saved."
    is CapturePhotoResult.Failure -> when (result.error) {
        CapturePhotoError.PERMISSION_DENIED -> "Photo not saved. Required camera or photo storage permission was denied."
        CapturePhotoError.CAMERA_UNAVAILABLE -> "Photo not taken. The camera is no longer available. Try the camera again."
        CapturePhotoError.CAPTURE_FAILED -> "The photo could not be captured. Please try again."
        CapturePhotoError.SAVE_FAILED -> "The photo could not be saved. Check available storage and try again."
    }
}

@Preview(widthDp = 390, heightDp = 780)
@Composable
private fun CameraScreenPreview() {
    MaterialTheme {
        CameraScreen(
            uiState = CameraUiState(
                selectedPreset = PhotoResolutionPreset.MEDIUM,
                cameraAvailability = CameraAvailability.Ready,
                captureStatus = CameraCaptureStatus.Idle,
                lighting = CameraLightingState(setOf(LightingMode.FLASH, LightingMode.TORCH), LightingMode.OFF),
                isChangingLightingMode = false,
                lightingChangeFailed = false,
            ),
            onPresetCycleRequested = {},
            onLightingModeCycleRequested = {},
            onCaptureRequested = {},
            onPermissionRequested = {},
            onRetry = null,
            onOpenGallery = {},
            previewContent = { Text("Camera preview") },
        )
    }
}
