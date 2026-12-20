package dev.alexmdev.justshootcamera.ui.camera

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.alexmdev.justshootcamera.camera.AndroidPhotoLocation
import dev.alexmdev.justshootcamera.domain.usecase.PhotoLocationPreferences
import org.koin.compose.koinInject

@Composable
internal fun AndroidPhotoLocationControl(cameraInForeground: Boolean) {
    val preferences = koinInject<PhotoLocationPreferences>()
    val location = koinInject<AndroidPhotoLocation>()
    val enabled by preferences.enabled.collectAsStateWithLifecycle()
    val activity = checkNotNull(LocalActivity.current)
    var hasPermission by remember(cameraInForeground) { mutableStateOf(location.hasPermission()) }
    var requestedPermission by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        hasPermission = location.hasPermission()
    }
    val requestPermission = {
        if (requestedPermission && !ActivityCompat.shouldShowRequestPermissionRationale(
                activity, Manifest.permission.ACCESS_COARSE_LOCATION,
            )
        ) {
            activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", activity.packageName, null)))
        } else {
            requestedPermission = true
            // Android can grant approximate access even when precise access is requested.
            request.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    if (enabled && hasPermission && cameraInForeground) {
        DisposableEffect(location) {
            location.start()
            onDispose { location.stop() }
        }
    }
    PhotoLocationControl(
        enabled = enabled,
        hasPermission = hasPermission,
        onEnabledChange = { selected ->
            preferences.setEnabled(selected)
            if (selected && !location.hasPermission()) requestPermission()
        },
        onRequestPermission = requestPermission,
    )
}
