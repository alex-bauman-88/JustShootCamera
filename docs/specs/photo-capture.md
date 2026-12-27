# Photo capture

**Status: Existing behavior.** This specification carries forward the Android capture requirements from the [original MVP](../MVP.md).

## Resolution and JPEG quality defaults

| Preset | Maximum long edge | JPEG encoder quality (0–100) |
| --- | ---: | ---: |
| LOW | 1280 px | 50 |
| MEDIUM | 1920 px | 80 |
| HIGH | 2560 px | 98 |

The shared capture use case supplies the encoder setting independently of the pixel limit. The [Android backend](../adr/001-camera-backends.md) selects a supported native resolution with CameraX. Keep one capture mode across presets. Fit the common preview and capture frame inside the viewfinder with black margins. Preserve aspect ratio and never crop, stretch or upscale to meet a preset.

## Photo persistence

Save JPEGs as shared user media through MediaStore under `DCIM/JustShootCamera`. Request legacy write permission on Android 7–9. On Android 10 and later, saving an app-owned photo needs no broad storage grant. See [metadata and geotagging](photo-details.md) and [older photo access](photo-gallery.md).

## Acceptance criteria

| ID | Scenario | Expected behavior | Verification |
| --- | --- | --- | --- |
| CAP-01 | Launch, deny permission or use a device without the preferred camera | Show loading, prefer a compatible rear camera, fall back when possible and show an actionable unavailable state on denial or failure. | Host and phone |
| CAP-02 | Press the preset button repeatedly | Start at MEDIUM and cycle HIGH, LOW, MEDIUM without capturing or changing framing. | Shared and phone |
| CAP-03 | Capture portrait and landscape shots at each preset | Use the specified quality and limit. Check the final JPEG pixel dimensions and proportions, including a smaller source. File size alone is insufficient. | Shared, host, device and phone |
| CAP-04 | Press the shutter repeatedly while saving | Start one capture with the original preset. Show progress and report success only after persistence, or show an error on failure. | Shared and phone |
| CAP-05 | Save on legacy and modern Android | Respect storage grants. The JPEG remains in shared storage independently of the installation. | Phone with disposable test media |
| CAP-06 | Leave Camera, cancel or commit Predictive Back, then recreate the activity | Hardware stops in Gallery and resumes only on a committed return. Dispose the old session on recreation. | Host, device and phone |

## Verification

Compare the preview against a fixed scene at each preset. Inspect saved images and metadata. Exercise backgrounding, permission loss and recovery. See the [coverage audit](../TEST_COVERAGE.md).
