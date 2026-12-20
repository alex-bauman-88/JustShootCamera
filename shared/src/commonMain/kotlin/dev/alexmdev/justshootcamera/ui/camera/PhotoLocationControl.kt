package dev.alexmdev.justshootcamera.ui.camera

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun PhotoLocationControl(
    enabled: Boolean,
    hasPermission: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onRequestPermission: () -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    IconButton(
        onClick = { open = true },
        modifier = Modifier.size(48.dp).semantics { contentDescription = "Photo location" },
        colors = cameraIconColors(),
    ) {
        CameraGlyph(LocationPinGlyph)
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Photo location") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth().toggleable(enabled, role = Role.Switch, onValueChange = onEnabledChange),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Save photo location", Modifier.weight(1f))
                        Switch(checked = enabled, onCheckedChange = null)
                    }
                    Text("When available, the location is saved inside the JPEG and travels with the photo.")
                    if (enabled && !hasPermission) {
                        TextButton(onClick = onRequestPermission) { Text("Allow location") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Done") } },
        )
    }
}

private val LocationPinGlyph = PathParser().parsePathString(
    "M12,2 C8.1,2 5,5.1 5,9 C5,14 12,22 12,22 C12,22 19,14 19,9 C19,5.1 15.9,2 12,2 Z " +
        "M14.5,9 A2.5,2.5 0 1,0 9.5,9 A2.5,2.5 0 1,0 14.5,9 Z",
).toPath().apply { fillType = PathFillType.EvenOdd }
