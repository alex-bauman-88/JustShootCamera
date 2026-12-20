package dev.alexmdev.justshootcamera.ui.camera

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import dev.alexmdev.justshootcamera.presentation.camera.FocusIndicator
import dev.alexmdev.justshootcamera.presentation.camera.PreviewFocusController

private val LockYellow = Color(0xFFFFD740)

@Composable
internal fun PreviewFocusFeedback(focus: PreviewFocusController, messages: SnackbarHostState) {
    val indicator by focus.indicator.collectAsState()
    Box(Modifier.fillMaxSize()) {
        PreviewFocusOverlay(indicator)
        SnackbarHost(messages, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
internal fun PreviewFocusOverlay(indicator: FocusIndicator?) {
    if (indicator == null) return
    val point = indicator.point
    val color = when (indicator) {
        is FocusIndicator.Focusing -> Color.White
        is FocusIndicator.Focused -> Color(0xFF50EC78)
        is FocusIndicator.Failed -> Color(0xFFFF922B)
        is FocusIndicator.Locked -> LockYellow
    }

    // Animate only the drawing. The controller owns the lifetime of each result, so
    // finishing an old animation cannot clear a newer gesture or a persistent lock.
    val scale = remember(indicator) { Animatable(if (indicator is FocusIndicator.Focusing) 1.45f else 1f) }
    val opacity = remember(indicator) { Animatable(1f) }
    LaunchedEffect(indicator) {
        when (indicator) {
            is FocusIndicator.Focusing -> scale.animateTo(1f, tween(250))
            is FocusIndicator.Focused, is FocusIndicator.Failed ->
                opacity.animateTo(0f, tween(durationMillis = 180, delayMillis = 800))
            is FocusIndicator.Locked -> Unit
        }
    }

    Box(Modifier.fillMaxSize().clipToBounds()) {
        Canvas(Modifier.fillMaxSize()) {
            val side = 64.dp.toPx() * scale.value
            val center = Offset(size.width * point.x, size.height * point.y)
            val origin = center - Offset(side / 2, side / 2)
            fun frame(tint: Color, width: Float) = drawRoundRect(
                color = tint,
                topLeft = origin,
                size = Size(side, side),
                cornerRadius = CornerRadius(6.dp.toPx()),
                style = Stroke(width),
                alpha = opacity.value,
            )
            frame(Color.Black.copy(alpha = 0.55f), 4.dp.toPx())
            frame(color, 2.dp.toPx())
        }

        if (indicator is FocusIndicator.Locked) {
            val placement = if (point.y < 0.5f) {
                Modifier.align(Alignment.BottomCenter)
            } else {
                Modifier.align(Alignment.TopCenter).statusBarsPadding()
            }
            Row(
                modifier = placement.padding(12.dp)
                    .background(Color.Black.copy(alpha = 0.78f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Canvas(Modifier.size(16.dp)) {
                    drawRoundRect(
                        color = LockYellow,
                        topLeft = Offset(size.width * 0.28f, size.height * 0.08f),
                        size = Size(size.width * 0.44f, size.height * 0.56f),
                        cornerRadius = CornerRadius(size.width * 0.22f),
                        style = Stroke(2.dp.toPx()),
                    )
                    drawRoundRect(
                        color = LockYellow,
                        topLeft = Offset(size.width * 0.1f, size.height * 0.4f),
                        size = Size(size.width * 0.8f, size.height * 0.6f),
                        cornerRadius = CornerRadius(2.dp.toPx()),
                    )
                }
                Text(
                    text = "AE/AF LOCK",
                    modifier = Modifier.padding(start = 6.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = LockYellow,
                )
            }
        }
    }
}
