package dev.alexmdev.justshootcamera.ui.gallery

import android.content.ContentValues
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.exifinterface.media.ExifInterface
import androidx.test.espresso.Espresso.pressBack
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import dev.alexmdev.justshootcamera.App
import dev.alexmdev.justshootcamera.domain.model.GalleryPhoto
import dev.alexmdev.justshootcamera.domain.model.PhotoId
import dev.alexmdev.justshootcamera.presentation.gallery.GalleryUiState
import java.io.File
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
@SdkSuppress(minSdkVersion = 29)
class PhotoDetailsFlowTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun swipeShowsPortraitDimensionsForAnOlderRotatedJpegAndBackDismissesDetailsFirst() {
        withPhoto(ExifInterface.ORIENTATION_ROTATE_90) { name ->
            compose.onNodeWithText(name).assertDoesNotExist()
            compose.onNodeWithContentDescription("Photo").performTouchInput { swipeUp() }
            assertDetails(name, width = 240, height = 320)
            compose.onNodeWithText("Portrait", substring = true, ignoreCase = true).assertIsDisplayed()
            compose.onNodeWithText("Location").assertDoesNotExist()

            pressBack()
            compose.onNodeWithText(name).assertDoesNotExist()
            compose.onNodeWithContentDescription("Photo").assertIsDisplayed()
            pressBack()
            compose.onNodeWithText("Open photo").assertIsDisplayed()
        }
    }

    @Test
    fun accessibleDetailsActionShowsLandscapeDimensionsAndTheSavedLocation() {
        withPhoto(ExifInterface.ORIENTATION_NORMAL, includeLocation = true) { name ->
            val detailsAction = hasText("Details") or hasContentDescription("Details")
            compose.onNode(detailsAction).performClick()
            assertDetails(name, width = 320, height = 240)
            compose.onNodeWithText("Landscape", substring = true, ignoreCase = true).assertIsDisplayed()
            val latitude = hasText("35.25", substring = true) or hasText("35°", substring = true)
            val longitude = hasText("139.5", substring = true) or hasText("139°", substring = true)
            compose.waitUntilAtLeastOneExists(latitude, timeoutMillis = 5_000)
            compose.onNode(latitude).assertIsDisplayed()
            compose.onNode(longitude).assertIsDisplayed()
        }
    }

    @Test
    fun swipingStopsAtBothEndsAndDetailsFollowTheCurrentPhoto() {
        withPublishedPhoto(ExifInterface.ORIENTATION_NORMAL) { first ->
            withPublishedPhoto(ExifInterface.ORIENTATION_ROTATE_90) { last ->
                openViewer(listOf(first, last), first)
                val pager = compose.onNodeWithTag("gallery-photo-pager")

                pager.performTouchInput { swipeRight() }
                pager.performTouchInput { swipeUp() }
                assertDetails(first.name, width = 320, height = 240)
                pressBack()

                pager.performTouchInput { swipeLeft() }
                pager.performTouchInput { swipeLeft() }
                pager.performTouchInput { swipeUp() }
                assertDetails(last.name, width = 240, height = 320)
                pressBack()

                pager.performTouchInput { swipeRight() }
                pager.performTouchInput { swipeUp() }
                assertDetails(first.name, width = 320, height = 240)
                pressBack()
                pressBack()
                compose.onNodeWithText("Open photo").assertIsDisplayed()
            }
        }
    }

    private fun assertDetails(name: String, width: Int, height: Int) {
        compose.waitUntilAtLeastOneExists(hasText(name, substring = true), timeoutMillis = 5_000)
        compose.onNodeWithText(name, substring = true).assertIsDisplayed()
        val dimensions = hasText("$width × $height", substring = true) or
            hasText("$width x $height", substring = true) or
            hasText("${width}x$height", substring = true) or
            hasText("${width}×$height", substring = true)
        compose.onNode(dimensions).assertIsDisplayed()
    }

    private fun withPhoto(
        orientation: Int,
        includeLocation: Boolean = false,
        checkDetails: (String) -> Unit,
    ) = withPublishedPhoto(orientation, includeLocation) { photo ->
        openViewer(listOf(photo), photo)
        checkDetails(photo.name)
    }

    private fun openViewer(photos: List<PhotoFixture>, selected: PhotoFixture) {
        val state = GalleryUiState.Photos(photos.mapIndexed { index, photo ->
            GalleryPhoto(photo.id, takenAtMillis = photos.size.toLong() - index)
        })
        compose.setContent {
            App(
                cameraDestination = { openGallery, _ ->
                    Button(onClick = checkNotNull(openGallery)) { Text("Open gallery") }
                },
                galleryDestination = { openPhoto ->
                    Button(onClick = { openPhoto(selected.id) }) { Text("Open photo") }
                },
                photoViewerDestination = { photoId ->
                    GalleryPhotoPager(photoId, state) { AndroidPhotoViewerRoute(it) }
                },
            )
        }
        compose.onNodeWithText("Open gallery").performClick()
        compose.onNodeWithText("Open photo").performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription("Photo"), timeoutMillis = 5_000)
    }

    private data class PhotoFixture(val id: PhotoId, val name: String)

    private fun withPublishedPhoto(
        orientation: Int,
        includeLocation: Boolean = false,
        checkPhoto: (PhotoFixture) -> Unit,
    ) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = context.contentResolver
        val fixture = File.createTempFile("photo-details-", ".jpg", context.cacheDir)
        var uri: Uri? = null
        try {
            val bitmap = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
            try {
                fixture.outputStream().use {
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it))
                }
            } finally {
                bitmap.recycle()
            }
            ExifInterface(fixture).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
                if (includeLocation) setLatLong(35.25, 139.5)
                saveAttributes()
            }
            val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val item = checkNotNull(resolver.insert(collection, ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fixture.name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/JustShootCamera/")
                put(MediaStore.Images.Media.DATE_TAKEN, 1_787_000_000_000L)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }))
            uri = item
            checkNotNull(resolver.openOutputStream(item)).use { output ->
                fixture.inputStream().use { it.copyTo(output) }
            }
            resolver.update(item, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)

            checkPhoto(PhotoFixture(PhotoId(item.toString()), fixture.name))
        } finally {
            uri?.let { resolver.delete(it, null, null) }
            fixture.delete()
        }
    }
}
