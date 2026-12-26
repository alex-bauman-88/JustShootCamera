# Acceptance test coverage

This audit maps the existing suites at `d5650df` to the feature criteria. It describes what the tests exercise. Record actual runs and device observations in each PR. Update affected rows when behavior or tests change.

Shared tests run on the host and may also run on Android. Do not add suite totals to estimate unique coverage. Device UI tests can use fakes. They cannot establish optical results or real SDK behavior.

| Criteria | Automated evidence | Remaining verification |
| --- | --- | --- |
| [CAP-01](specs/photo-capture.md) | AndroidCameraScreenOwnerTest maps initialization results. CameraCaptureErrorsTest covers permission and availability errors. | Exercise denied access and actual camera fallback. |
| CAP-02–03 | CameraViewModelTest checks the preset cycle and quality. PhotoResolutionPolicyTest checks limits. JpegDimensionsTest checks proportions, rounding and no upscaling. JpegProcessingTest checks re-encoding. | Compare preview framing and saved JPEGs on a phone. |
| CAP-04–05 | CameraViewModelTest covers rapid presses, delayed completion and failures. | Verify MediaStore publication, legacy permission denial and persistence with disposable media. |
| CAP-06 | CameraModuleTest and AndroidCameraScreenOwnerTest check ownership and disposal. GalleryFlowTest exercises Predictive Back. | Check the physical camera during cancellation, return and recreation. |
| [LIGHT-01, LIGHT-05–07](specs/camera-flash-and-torch.md) | CameraViewModelTest checks mode availability, blocking, retry and late results. CameraXLightingTest checks interruption. | Exercise a device without flash and loss of camera access during activation. |
| LIGHT-02–04 | CameraXLightingTest checks ordering when leaving Torch. | Observe repeated flash, continuous torch and switch timing on hardware. |
| [FOCUS-01–06](specs/camera-tap-to-focus.md) | PreviewFocusControllerTest checks timers, superseded requests and lock lifetime. CameraXFocusTest checks command parameters. | Compare near and far subjects and exposure across shots. |
| FOCUS-07–12 | PreviewFocusCoordinatesTest and PreviewFocusGesturesTest cover margins and controls. PreviewFocusControllerTest covers busy states, stale results and limitations. | Check actual limited-capability cameras and both orientations. |
| [GAL-01–04](specs/photo-gallery.md) | GalleryViewModelTest checks refresh, ordering and errors. GalleryFlowTest checks scroll restoration. PhotoDetailsFlowTest checks swipe boundaries. | Exercise older-folder access, revoked grants, missing files and duplicates. |
| GAL-05–07 | GalleryFlowTest checks banner layout and space recovery. | Verify real UMP choices, offline behavior and ad request gating with test units. |
| [GEO-01–02](specs/photo-details.md) | PhotoGeotaggingTest checks 60,000 and 60,001 ms and bypasses the location source when disabled. | Verify Android permission and provider behavior separately. |
| DETAIL-01–05 | JpegProcessingTest verifies GPS replacement and removal on synthetic JPEGs. PhotoDetailsFlowTest checks displayed coordinates and Back. | Verify fresh install, denial, persisted opt-in, revocation and unavailable fixes end to end. |
| DETAIL-06 | JpegOrientationTest, JpegProcessingTest and PhotoDetailsFlowTest cover indexing, tags, rotation and details. | Capture at each preset with display rotation locked and compare final files. |
| [GRID-02](specs/rewarded-composition-grid.md) | RewardedAdCacheTest uses a 100 ms fixture to check expiry, clearing and single use. | Add a test of the production 55-minute setting in RewardedGridViewModel and permission revocation. Changing the configured duration alone would leave the cache tests green. |
| GRID-01, GRID-03–05 | No dedicated automated coverage identified for the unlock flow. | Exercise free access, reward versus dismissal, retry, cancellation, rotation and overlay exclusion from JPEGs. |

Prioritize permission loss during capture, reward callbacks after cancellation and folder grant recovery when extending coverage. Agree on ambiguous recovery behavior before treating a test as authoritative.
