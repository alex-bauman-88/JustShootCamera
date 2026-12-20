package dev.alexmdev.justshootcamera.ui.camera

import androidx.compose.foundation.Canvas
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class CompositionGrid(val label: String) {
    RuleOfThirds("3 × 3"),
}

// Draw inside the actual preview frame so the lines also line up on letterboxed devices.
// A Canvas without pointer input lets touch-to-focus work through the overlay.
@Composable
internal fun CompositionGridOverlay(grid: CompositionGrid, modifier: Modifier) {
    Canvas(modifier) {
        when (grid) {
            CompositionGrid.RuleOfThirds -> {
                for (third in 1..2) {
                    val x = size.width * third / 3f
                    val y = size.height * third / 3f
                    val color = Color.White.copy(alpha = 0.72f)
                    drawLine(color, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
                    drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                }
            }
        }
    }
}
