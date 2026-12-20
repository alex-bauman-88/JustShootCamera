package dev.alexmdev.justshootcamera.ui.camera

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription

enum class CompositionGridAccess {
    Available,
    Loading,
    ReadyToRequest,
    ReadyToUnlock,
    ShowingReward,
    Retry,
    Unavailable,
}

data class CompositionGridOption(val grid: CompositionGrid, val access: CompositionGridAccess)

data class CompositionGridControls(
    val options: List<CompositionGridOption>,
    val onMenuOpened: () -> Unit,
    val onUnlockRequested: (CompositionGrid) -> Unit,
    val onRetryRequested: (CompositionGrid) -> Unit,
    val onMenuClosed: () -> Unit = {},
    val canRequestDuringLoad: Boolean = false,
    val menuFooter: (@Composable (closeMenu: () -> Unit) -> Unit)? = null,
)

@Composable
internal fun CompositionGridPicker(
    controls: CompositionGridControls,
    selectedGrid: CompositionGrid?,
    onGridSelected: (CompositionGrid?) -> Unit,
) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var pendingGridName by rememberSaveable { mutableStateOf<String?>(null) }

    fun dismiss() {
        controls.onMenuClosed()
        menuOpen = false
        pendingGridName = null
    }
    val latestOnMenuClosed by rememberUpdatedState(controls.onMenuClosed)
    if (menuOpen) {
        DisposableEffect(Unit) {
            // Navigation can remove the menu without invoking AlertDialog.onDismissRequest.
            onDispose { latestOnMenuClosed() }
        }
    }

    val earnedGrid = controls.options.firstOrNull {
        it.grid.name == pendingGridName && it.access == CompositionGridAccess.Available
    }?.grid
    LaunchedEffect(earnedGrid) {
        if (earnedGrid != null) {
            onGridSelected(earnedGrid)
            dismiss()
        }
    }

    OutlinedButton(
        onClick = {
            menuOpen = true
            controls.onMenuOpened()
        },
        modifier = Modifier.semantics {
            contentDescription = "Composition grid"
            stateDescription = selectedGrid?.label ?: "Off"
        },
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
    ) {
        Text(selectedGrid?.label ?: "Grid")
    }

    if (!menuOpen) return
    AlertDialog(
        onDismissRequest = ::dismiss,
        title = { Text("Composition grid") },
        text = {
            Column {
                TextButton(onClick = {
                    onGridSelected(null)
                    dismiss()
                }) { Text("Off") }

                controls.options.forEach { (grid, access) ->
                    val canRequestUnlock = access == CompositionGridAccess.ReadyToRequest ||
                        access == CompositionGridAccess.ReadyToUnlock ||
                        (controls.canRequestDuringLoad && access in setOf(
                            CompositionGridAccess.Loading, CompositionGridAccess.Retry,
                        ))
                    when (access) {
                        CompositionGridAccess.Available -> TextButton(onClick = {
                            onGridSelected(grid)
                            dismiss()
                        }) { Text(grid.label) }

                        CompositionGridAccess.ReadyToRequest,
                        CompositionGridAccess.ReadyToUnlock,
                        CompositionGridAccess.Loading,
                        CompositionGridAccess.Retry -> {
                            if (canRequestUnlock) {
                                TextButton(enabled = pendingGridName == null || access == CompositionGridAccess.Retry, onClick = {
                                    pendingGridName = grid.name
                                    controls.onUnlockRequested(grid)
                                }) { Text("Watch test ad to unlock ${grid.label} for this session") }
                            } else if (access == CompositionGridAccess.Retry) {
                                TextButton(onClick = {
                                    pendingGridName = null
                                    controls.onRetryRequested(grid)
                                }) { Text("Load test ad for ${grid.label}") }
                            }
                            if (access == CompositionGridAccess.Loading) {
                                Text("Loading a test ad for ${grid.label}…")
                            }
                        }
                        CompositionGridAccess.ShowingReward -> Text("Waiting for the ad to finish…")
                        CompositionGridAccess.Unavailable -> Text("Test ad for ${grid.label} is unavailable.")
                    }
                }
                controls.menuFooter?.invoke(::dismiss)
            }
        },
        confirmButton = { TextButton(onClick = ::dismiss) { Text("Close") } },
    )
}
