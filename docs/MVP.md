# JustShootCamera MVP

**Status: Historical.** Use the [capture specification](specs/photo-capture.md) for current requirements and [feature specifications](specs/) for subsequent changes. The original exclusions below do not constrain current development.

This document records the original capture MVP for Android phones. The [README](../README.md) lists currently available features. iOS support is planned.

## Core feature

The user can quickly choose one of three photo resolution presets:

- LOW;
- MEDIUM;
- HIGH.

The user can then capture and save a JPEG photo using the selected preset.

## Resolution and JPEG quality defaults

The default selected preset is `MEDIUM`.

| Preset | Maximum long edge | JPEG quality |
| --- | ---: | ---: |
| `LOW` | 1280 px | 50% |
| `MEDIUM` | 1920 px | 80% |
| `HIGH` | 2560 px | 98% |

The pixel limit applies to the longer side of the saved JPEG. JPEG quality is a separate encoder setting on a 0–100 scale. The shared capture use case supplies the default for each shot.

The original image aspect ratio should be preserved. The application must not crop or stretch an image merely to match a preset target.

These values are target maximums rather than guaranteed exact dimensions. Actual saved dimensions may be lower when the camera does not provide sufficient source resolution.

The application must not upscale an image solely to satisfy a preset target.

Platform camera implementations should use an appropriate supported native capture configuration and may downscale the captured image when necessary to produce the selected output-resolution tier.

The semantic presets remain application concepts independent of these default values. Future versions may allow the user to customize the resolution associated with each preset.


## Platform resolution behavior

Android uses CameraX.

The implementation should request an appropriate supported image-capture resolution using modern CameraX resolution-selection APIs.

All presets use the same capture mode during a camera session so switching presets preserves the framing. Scale down the captured JPEG proportionally when it exceeds the selected preset's long-edge limit.

Preview and JPEG use the same largest area shared by the camera's two streams. The viewfinder fits that frame inside the available space and fills the margins with black.

A requested resolution is not assumed to be guaranteed by every camera.

The implementation must handle camera-specific resolution support gracefully.

The actual dimensions of the saved JPEG must be observable and verifiable.

## Main user flow

The expected MVP flow is:

1. launch the application;
2. initialize the camera;
3. display a live preview when a camera is available;
4. select LOW, MEDIUM, or HIGH;
5. press the capture button;
6. capture the photo;
7. save a JPEG;
8. provide visible success or error feedback.

Changing the selected preset should not require navigating to another screen.

## MVP screen

The MVP contains one user-facing screen:

`Camera`

The screen contains at minimum:

- live camera preview;
- LOW / MEDIUM / HIGH resolution selector;
- capture button;
- camera initialization/loading state;
- camera unavailable state;
- capture-in-progress state;
- capture error state;
- successful-capture feedback.

The UI should remain deliberately simple.

Visual polish is secondary to correctness during the MVP.

## MVP screen sketch

The initial Camera screen is approximately:

┌──────────────────────────────────────┐
│ [Light]                    [MEDIUM]  │
│                                      │
│           CAMERA PREVIEW             │
│                                      │
│                                      │
├──────────────────────────────────────┤
│ [Gallery]        ( ○ )               │
└──────────────────────────────────────┘

The bottom strip is black, with the shutter centered across the screen.
Gallery and lighting controls appear where supported, as described in the
[gallery](specs/photo-gallery.md) and [lighting](specs/camera-flash-and-torch.md) specifications.

The preset button in the upper-right corner shows the selected preset.
It starts at MEDIUM. Each press advances one step in the cycle
MEDIUM → HIGH → LOW → MEDIUM.

The primary design goal is to keep capture fast and visually simple:
preview, resolution selection, and shutter control should all be
available on the same screen.

## Navigation

Navigation 3 is established during the MVP even though only the Camera destination exists.

No placeholder screens should be implemented for future features.

See:

`docs/adr/002-navigation.md`

## Camera permissions and availability

### Android

The application must request and handle camera permission correctly.

Permission denial must not crash the application.

The user must receive an understandable state when camera permission is unavailable.

The Android camera implementation should prefer a compatible back-facing camera.

If no compatible back-facing camera is available, it should use another compatible camera exposed by the platform.

If no compatible camera is available, the application must show a stable "camera unavailable" state rather than crash.

## Input methods

The camera must be usable by touch on Android phones.

## Photo persistence

A successful capture must result in a persisted JPEG file.

On Android, captured JPEG files must be saved to shared media storage through Android `MediaStore`.

Captured photos are user media rather than app-private data and should remain available on the device after the application is uninstalled.

Captured JPEG files are stored in the JustShootCamera album under DCIM. On Android 10 (API 29) and newer, the MediaStore relative path is DCIM/JustShootCamera/.

The Android implementation must account for storage behavior across the supported API range. On Android 10 (API 29) and newer, the application can add its own media to MediaStore without requesting broad storage access. On Android 9 (API 28) and older, writing to shared media storage requires the legacy storage-permission flow.

Storage implementation details, Android `Uri` values, and other platform-specific storage types must not leak into the domain model.

A gallery UI is not required for the MVP.

## Architecture requirements

The MVP must use:

- Kotlin;
- Kotlin Multiplatform;
- Compose Multiplatform;
- Coroutines;
- Flow / StateFlow;
- Koin with Koin Compiler Plugin for dependency injection;
- Navigation 3;
- CameraX on Android.

The project follows pragmatic Clean Architecture principles.

High-level application code must depend on application-owned abstractions for platform camera implementations.

See:

- `docs/ARCHITECTURE.md`
- `docs/adr/001-camera-backends.md`
- `docs/adr/003-dependency-injection.md`

## State management

The camera screen should follow unidirectional data flow.

A shared ViewModel owns presentation state.

UI state should include only information needed to render the screen and react to user actions.

The UI must not contain camera framework business logic.

## MVP definition of done

The MVP is complete when all of the following are true.

### Build and startup

- Android phone application builds and launches.
- A clean checkout can be built using documented repository instructions.

### Camera

- Android camera preview works on a real Android phone.
- Android JPEG capture works and persists the captured photo through MediaStore.
- Android camera selection prefers a compatible back-facing camera and falls back to another compatible camera when necessary.
- Camera resources are released correctly.
- Absence of a camera does not crash the application.

### Resolution presets

- LOW, MEDIUM, and HIGH exist as shared application/domain concepts.
- `MEDIUM` is the default selected preset.
- Selecting a preset affects the requested/output resolution policy.
- Saved JPEG dimensions can be inspected.
- Resolution verification uses pixel dimensions (`width x height`).
- JPEG file size alone is not accepted as evidence of image resolution.
- Platform fallback behavior is documented and deliberate.

### UI

- The Camera screen contains preview, preset selection, and capture controls.
- The selected preset is visibly identifiable.
- Loading, unavailable, capturing, success, and error states are handled.
- Android phone controls work with touch.

### Architecture

- Shared code depends on application-owned contracts for platform services.
- Platform camera implementations satisfy an application-owned contract.
- Domain code contains no Compose, Android SDK, or CameraX dependencies.
- Navigation framework types do not leak into domain logic.
- Dependency injection follows `docs/adr/003-dependency-injection.md`.
- Relevant shared/domain logic has unit tests.

### Verification

A target must not be described as working unless it has actually been built and tested.

For camera functionality, real hardware evidence takes precedence over assumptions based only on compilation.

## Explicitly out of scope

The MVP does not include:

- geolocation;
- writing location into EXIF metadata;
- gallery;
- photo map;
- photo detail screen;
- settings screen;
- iOS;
- video recording;
- filters;
- editing;
- accounts;
- cloud synchronization;
- database;
- photo backup;
- advanced camera controls;
- zoom UI;
- flash UI;
- manual exposure controls.

The list records the original MVP scope. Separate specifications cover [flash and torch](specs/camera-flash-and-torch.md), the [photo gallery](specs/photo-gallery.md), and [photo details and geotagging](specs/photo-details.md).
