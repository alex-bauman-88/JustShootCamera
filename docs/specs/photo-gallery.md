# JustShootCamera Photo Gallery

**Status: Approved.**

On Android phones, users can browse photos taken with JustShootCamera, tap a photo to view it, and, when ads are enabled and permitted, see a small test banner at the bottom of the gallery grid.

## Acceptance criteria

| ID | Scenario | Expected behavior |
| --- | --- | --- |
| GAL-01 | Open Gallery from Camera | Tap the rounded-square preview of the latest accessible JustShootCamera photo at the left edge of the black shutter strip. Until the preview is available, tap the gallery icon in the same spot. Refresh the preview when the camera opens or resumes and after each successful save. Show a scrollable thumbnail grid of JustShootCamera JPEGs, newest first. Include accessible shots saved before this feature shipped. Refresh the list on each visit so new shots appear. |
| GAL-02 | Tap a thumbnail | Open the selected photo in an in-app viewer. Fit the entire image on screen and honor its EXIF orientation. Back returns to the grid at its previous scroll position. Back from the grid returns to a usable camera. |
| GAL-03 | Swipe horizontally in the viewer | Swipe left to see the next photo in grid order and right to see the previous one. Stop at the first or last photo. Swiping up opens the details of the current photo. |
| GAL-04 | No photos or a storage error | Show a clear empty state when there are no photos. If access is denied or loading fails, show an error. A missing or unreadable photo can be dismissed without losing the grid. |
| GAL-05 | Open the grid on a phone | Request an official AdMob test banner when ads are enabled and UMP permits ad requests. Center the 320 × 50 dp banner in a dedicated row above the system navigation inset. The grid scrolls in the space above the row, with every thumbnail reachable. [AdMob test banners](https://developers.google.com/admob/android/banner) · [Fixed banner sizes](https://developers.google.com/admob/android/banner/fixed-size) |
| GAL-06 | Ad request is pending or fails | Reserve the row during loading. If the request fails or the banner does not fit, give the space back to the grid. Photo browsing works offline. |
| GAL-07 | UMP requires access to privacy settings | Show **Privacy options** in the gallery footer even when UMP currently blocks ad requests. Recheck permission after the form closes. |

## Test advertising

The default build runs with ads disabled. To enable the test banner and rewarded ads, set the Gradle property `justShootAdMobAppId` in your user-level Gradle properties. Both placements use Google test ad units. Testing the UMP form requires an AdMob App ID with a published privacy message.

For a local debug build that simulates the EEA, pass `-PumpTestDeviceId=emulator` to the Gradle wrapper. On a physical phone, use the UMP test device hash reported in Logcat as the property value. Use a fresh test install to see the initial consent flow. Keep saved consent when checking how a returning user's choices affect ad requests. [Testing UMP](https://developers.google.com/admob/android/privacy#testing)

## Platform boundaries

- Keep the grid, viewer, UI state, and typed Navigation 3 routes in `commonMain`. Shared routes use app-owned photo IDs. The platform supplies the photo source, image loading, and optional banner content. [Navigation ADR](../adr/002-navigation.md)
- Android reads `DCIM/JustShootCamera` through `MediaStore` and loads thumbnails at display size. On Android 10+, photos owned by the current installation appear immediately. **Show older photos** opens the system folder picker for a one-time read grant to `DCIM/JustShootCamera`. Include older JustShootCamera JPEGs from that folder on every visit, without duplicates or broad media access. Android 7–9 uses its legacy storage permission flow. [Android shared-media access](https://developer.android.com/training/data-storage/shared/media) · [Android folder access](https://developer.android.com/training/data-storage/shared/documents-files#grant-access-directory)
- Show the test banner only on the gallery grid. Android media types and the ads SDK stay in Android code. A future iOS implementation can reuse the screens with its own photo source and optional banner.

Swipe-up details are covered by the [photo details specification](photo-details.md).

## Device verification

Open question for review (GAL-08): if a folder grant is revoked, should the grid keep showing app-owned photos while offering a new grant? Test revocation and re-grant for duplicates before approving a recovery rule.

Verify the camera → grid → viewer → camera flow, photo access on modern and legacy Android, and banner placement on a phone in portrait and landscape, including an offline visit.

See the [coverage audit](../TEST_COVERAGE.md) for existing tests and remaining checks.
