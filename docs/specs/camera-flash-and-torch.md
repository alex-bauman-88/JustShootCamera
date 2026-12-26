# Camera Flash and Torch in JustShootCamera

**Status: Approved.**

Users can light the scene for a single photo or turn on continuous light for framing and shooting. The feature targets Android phones. This feature extends the original MVP. [MVP scope](../MVP.md#explicitly-out-of-scope)

## Modes

| ID | Mode | Before and after a photo | During capture |
| --- | --- | --- | --- |
| MODE-01 | Off | The light is off. | The camera takes the photo without added light. |
| MODE-02 | Flash | The light is off. | The camera fires the flash for each photo. |
| MODE-03 | Torch | The light turns on when selected and stays on between photos. | The camera takes the photo with continuous light. |

## Screen behavior

1. Off is selected each time the camera screen opens. The lighting button is in the upper-left group, to the right of the location pin when present. It shows the current mode as a crossed-out lightning bolt, a lightning bolt, or a flashlight. It exposes the mode to assistive technology and works by touch.
2. Each press advances through Off → Flash → Torch → Off, skipping unsupported modes. The button is hidden while the camera is getting ready or when neither lighting mode is available. A ready camera without lighting support can still take photos.
3. When the user selects a different mode, the screen waits for the camera to confirm the change. Both the shutter and the selector are disabled until the change completes. The selector is also disabled while a photo is being taken and saved. When switching from Torch to Flash, the continuous light turns off before the shutter becomes available.
4. If a change fails, the screen shows an error and displays the mode the camera actually kept. If the camera is ready, the user can select a mode again or take a photo. Selecting the active mode again sends no command to the camera.
5. The torch turns off when the user leaves the camera screen, the app goes into the background, or the app loses camera access. When the user returns, Off is selected if the torch was on or turning on when they left. Flash stays selected after backgrounding if the user returns to the same screen with the same camera.
6. The torch requires camera access. On Android 7–9, taking a photo requires storage permission, and the torch can be used without it. Photos in all three modes use the selected preset, the existing JPEG quality rules, and the existing save location. [Photo persistence](photo-capture.md#photo-persistence)

## Shared and platform responsibilities

- **`commonMain`.** `CameraScreen` renders the selector, `CameraViewModel` manages screen state, and the existing `CameraGateway` reports supported modes and the current lighting state and accepts mode changes. The shared code uses application-owned types. [Camera architecture](../adr/001-camera-backends.md#shared-abstraction)
- **Android.** The existing CameraX session checks the bound camera through `hasFlashUnit()`, sets the capture flash through `ImageCapture.flashMode`, and controls the torch through `CameraControl.enableTorch()`. Mode changes and photo capture use the same camera session. [CameraX documentation](https://developer.android.com/media/camera/camerax/configuration#torch)
- **Future iOS.** The `CameraGateway` implementation in `iosMain` will reuse the screen and ViewModel. In AVFoundation, the flash is configured per photo and the torch is controlled on the capture device. Availability is checked separately for each mode. The iOS integration and iPhone verification belong to a later stage. [Apple photo settings](https://developer.apple.com/documentation/avfoundation/avcapturephotosettings) · [Torch availability](https://developer.apple.com/documentation/avfoundation/avcapturedevice/istorchavailable)

## Acceptance criteria

| ID | Scenario | Expected behavior | Verification |
| --- | --- | --- | --- |
| LIGHT-01 | A ready camera supports both lighting modes, either one, or neither | Off is selected by default. Only available options are shown. If neither lighting mode is available, the selector is hidden and the user can still take photos. | `commonTest` and Android without a flash unit |
| LIGHT-02 | The user selects Flash and takes two photos | The flash fires for both photos. The light is off before the first photo and between photos. | Physical Android phone |
| LIGHT-03 | The user selects Torch and takes a photo | The light turns on before the shutter is pressed, stays on during capture, and remains on after the photo is saved. | Physical Android phone |
| LIGHT-04 | The user switches from Torch to Flash | The continuous light turns off before the shutter becomes available. The next photo uses the flash. | Android host test for operation order and a physical Android phone |
| LIGHT-05 | A mode change is awaiting confirmation, or a photo is still being saved | Further mode changes and shutter presses are ignored while a mode change is pending. A mode change requested while a photo is being taken or saved is ignored. | `commonTest` |
| LIGHT-06 | The camera rejects a mode change or the user reselects the active mode | After a rejection, the screen shows the error and the active mode. Reselecting the active mode sends no command to the camera. | `commonTest` |
| LIGHT-07 | The app goes into the background, the screen closes, or camera access is lost while the torch is on or turning on | The light goes out. A late completion cannot make Torch active again. The user can turn it on manually after returning. | `commonTest` for screen state and a physical Android phone for the light |

Build Android and run `:shared:testAndroidHostTest` before completing the implementation. Verify the flash and torch on a physical device.

See the [coverage audit](../TEST_COVERAGE.md) for existing tests and remaining checks.
