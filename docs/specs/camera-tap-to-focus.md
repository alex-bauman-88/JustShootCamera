# Tap to Focus and AE/AF Lock in JustShootCamera

**Status: Approved.**

On Android phones, tap a subject to focus on it for a quick shot. Press and hold to lock exposure and focus (AE/AF Lock) while reframing or taking several photos.

## Acceptance criteria

The shutter stays available while focusing, after a failed attempt, and on cameras without autofocus.

| ID | Scenario | Expected behavior |
| --- | --- | --- |
| FOCUS-01 | Open the camera | Continuous autofocus runs where supported. The preview starts unlocked. |
| FOCUS-02 | Tap the live image | The camera uses the tapped area for focus, exposure, and white balance where supported. Each accepted tap starts a new five-second timer immediately. |
| FOCUS-03 | Five seconds elapse | The camera clears the selected area and resumes continuous autofocus where supported. |
| FOCUS-04 | Press and hold the live image | Cancel the tap timer. Focus and meter at the selected point, then lock focus and exposure together. White balance stays automatic. |
| FOCUS-05 | Lift the finger, reframe, or take several photos | The lock persists without a timeout. Lifting the finger triggers no extra tap. |
| FOCUS-06 | Tap or press and hold while locked | Release both locks first. A tap starts a new five-second request. A long press locks the selected point. |
| FOCUS-07 | Touch a control or an empty preview margin | Neither gesture starts a focus request. Controls follow their usual behavior. |
| FOCUS-08 | The camera is opening, capturing, saving, or switching lighting modes | The preview ignores both gestures. |
| FOCUS-09 | The app goes into the background, the screen closes, or camera access is lost | Release the lock, clear the timer and indicators, and ignore late results. |

## Feedback

Show a shrinking white frame at the selected point while focusing. Only the latest accepted gesture can update the indicator.

- **Tap** — green for confirmed autofocus success, orange for a failed attempt. Fade the frame about one second after the result, independently of the five-second timer.
- **Long press** — show a yellow frame and a persistent lock icon with `AE/AF LOCK` only after both locks succeed. If the request fails, release any partial lock and briefly show the orange frame.

Show one Snackbar on the first gesture affected by each limitation per camera session.

| ID | Limitation | Snackbar |
| --- | --- | --- |
| FOCUS-10 | Tap on a camera without autofocus | Autofocus is not supported by this camera. |
| FOCUS-11 | Tap on a camera with autofocus but no point selection | Tap to focus is not supported by this camera. |
| FOCUS-12 | Long press on a camera without combined locking | Focus and exposure lock is not supported by this camera. |

When point autofocus is unavailable, a tap still adjusts exposure where supported. A failed attempt on a supported camera shows only the orange frame.

## Shared and platform responsibilities

- **`commonMain`** owns interaction rules, indicator state, rendering, and Snackbar messages. Indicator coordinates are fractions of the preview bounds from 0 to 1, measured from the top left. A future iOS preview can reuse this UI with AVFoundation.
- **`androidMain`** uses CameraX 1.7.0 with one custom gesture handler for taps and long presses on `CameraXViewfinder`. Android maps preview coordinates, checks hardware support, and controls metering and locking in the existing camera session. [CameraX locking modes](https://developer.android.com/reference/androidx/camera/core/FocusMeteringAction.Builder) · [Preview boundary](../adr/001-camera-backends.md#camera-preview)

## Device verification

On a physical Android phone, alternate between a nearby subject at the edge and a distant one in the center. Check sharpness in the preview and saved JPEGs in both orientations. Compare exposure on bright and dark subjects. Verify rapid taps, the five-second reset, and a lock held across multiple shots beyond five seconds. Check Flash, Torch, and background recovery.

See the [coverage audit](../TEST_COVERAGE.md) for existing tests and remaining checks.
