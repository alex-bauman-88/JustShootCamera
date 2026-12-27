# Photo Details and Geotagging

**Status: Approved.**

The first release targets Android phones.

1. **Show photo details.** Swipe up on an open photo or use its accessible **Details** action. A dismissible panel shows the capture date and time, file name, album, file size, final pixel dimensions, megapixels, and portrait, landscape, or square orientation. Account for EXIF rotation when reporting dimensions and orientation. Show available camera and lens information, exposure settings, and location coordinates. Load details for the selected photo only. Older photos show the fields available from EXIF and the media index. Back closes the panel before leaving the viewer.
2. **Write capture metadata to the final JPEG.** Save the capture date and time with its UTC offset and preserve EXIF orientation. On phones, use device orientation when available so capture also works with the display rotation locked. Preserve available camera and lens model, focal length, aperture, ISO, shutter speed, exposure compensation, and white balance from the capture. Carry supported tags through re-encoding for `LOW`, `MEDIUM`, and `HIGH`. Read the actual final file size and dimensions when showing details. Omit unavailable camera values.
3. **Save location with permission.** The pin icon at the upper left of the camera screen sits to the left of the lighting button when that button is available. The icon is labeled **Photo location** for accessibility and opens the persistent **Save photo location** setting, off by default. When enabled, request foreground location access and use an available fix at most 60 seconds old at capture time. Write its coordinates to JPEG EXIF. If the setting is off, access is denied, or a recent location is unavailable, save the photo without a geotag. Taking a photo should never wait for a location fix.

Map previews and address lookup are deferred.

## Architecture

Keep the details model, ViewModel, panel, and platform-independent rules in `commonMain`. Use app-owned contracts for metadata access, geotagging preferences, and location. Keep CameraX, EXIF, MediaStore, and Android permission and location APIs in `androidMain`. A future iOS adapter can reuse the shared behavior and UI.

## Acceptance criteria

| ID | Location age at capture with opt-in and permission | Expected result |
| --- | --- | --- |
| GEO-01 | 60,000 ms | Include the available fix. |
| GEO-02 | 60,001 ms | Omit GPS tags and continue capture. |

## Device verification

Device tests cover swipe and Back, the Details action, older JPEGs with partial metadata, portrait and landscape dimensions, reading saved coordinates, and EXIF preservation at all three presets. Shared tests cover location eligibility at the shutter, and a device test checks the capture time, offset, and conditional GPS tags in the output JPEG.

On a physical Android phone, take a photo for each case and inspect both its final JPEG EXIF and its details panel.

| ID | Setup | Expected result |
| --- | --- | --- |
| DETAIL-01 | Fresh install with location services available | **Save photo location** starts off. Taking a photo requests no location permission and saves no GPS tags. |
| DETAIL-02 | Enable the setting and grant location access with a recent fix | The final JPEG contains coordinates that match the available fix. The panel shows those coordinates. After restarting the app, the setting is still enabled. |
| DETAIL-03 | Disable the setting after a successful geotagged capture | The next JPEG contains no GPS tags. The earlier image retains its geotag. |
| DETAIL-04 | Deny foreground location access when enabling the setting | The shutter still saves a JPEG. There are no GPS tags or coordinates in the panel. |
| DETAIL-05 | Leave the setting enabled with permission granted and no usable fix, including when the last fix is stale | Capture saves without waiting for a fix. The JPEG and panel contain no coordinates. |
| DETAIL-06 | Capture vertical and horizontal photos at all three presets | The JPEG contains the capture time and UTC offset. The panel reports the displayed orientation, final dimensions, and file size. |

See the [coverage audit](../TEST_COVERAGE.md) for existing tests and remaining checks.
