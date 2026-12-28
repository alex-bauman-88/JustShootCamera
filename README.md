# JustShootCamera

Choose photo quality with one tap. Use a smaller JPEG for a meter reading, a receipt, or a quick reference photo to save space on your phone. Switch to higher quality when the details matter.

**Android phones** · Android 7.0 (API 24) and later · **iOS support planned**

[Download APK and browse all versions](https://github.com/alex-bauman-88/JustShootCamera/releases)

## Features

- Live camera preview, tap to focus, and press and hold to lock focus and exposure (AE/AF). [Focus behavior](docs/specs/camera-tap-to-focus.md)
- Flash for a single shot and continuous torch when supported by the camera. [Lighting modes](docs/specs/camera-flash-and-torch.md)
- Rule-of-thirds composition grid, freely available in the default build. [Grid behavior](docs/specs/rewarded-composition-grid.md)
- On-device gallery for the `DCIM/JustShootCamera` album, with a swipeable viewer and access to older captures through the folder picker. [Gallery](docs/specs/photo-gallery.md)
- Photo details include final dimensions, file size, capture time, and available EXIF data such as lens, exposure, and GPS coordinates. Optional geotagging uses foreground permission and a recent location fix. [Photo details and geotagging](docs/specs/photo-details.md)

### JPEG presets

| Preset | Maximum long edge | JPEG encoder quality |
| --- | ---: | ---: |
| LOW | 1280 px | 50/100 |
| MEDIUM (default) | 1920 px | 80/100 |
| HIGH | 2560 px | 98/100 |

All three presets share the same capture framing. The app scales the JPEG down when needed, preserves its aspect ratio and supported EXIF metadata, and saves it through MediaStore. [Capture requirements](docs/specs/photo-capture.md) · [Capture and storage design](docs/ARCHITECTURE.md#android-camera-and-storage)

## Technology stack

| Area | Technologies and configuration |
| --- | --- |
| Language and UI | Kotlin 2.4.20, Kotlin Multiplatform, Compose Multiplatform 1.11.1, Compose Compiler, Material 3 |
| State and navigation | AndroidX Lifecycle and ViewModel, Kotlin Coroutines and StateFlow, Navigation 3, Kotlinx Serialization |
| Dependency injection | Koin 4.2.2 and Koin Compiler Plugin 1.2.4, with explicit modules and constructor injection |
| Android camera and media | AndroidX Activity Compose, CameraX 1.7.0 with Camera2 and Compose viewfinder, MediaStore, AndroidX ExifInterface, Coil 3, Android location APIs |
| Advertising and consent | Google Mobile Ads SDK with AdMob test banner and rewarded ads, Google User Messaging Platform (UMP) |
| Build | Gradle Wrapper 9.9.4, Kotlin DSL, Version Catalog, AGP 9.5.3, Android KMP library plugin |
| CI/CD | GitHub Actions, automated builds, unit and instrumented tests, Android Lint, CodeQL, release signing, GitHub Releases |
| Testing | Kotlin Test, JUnit 4, kotlinx-coroutines-test, MockK, AndroidX Test, Compose UI Test, Espresso |

[Gradle version catalog](gradle/libs.versions.toml)

## Architecture

- `:androidApp` handles Android startup, app configuration, release signing, and optional ads and consent.
- `:shared` keeps the capture policy, domain contracts, ViewModels, Compose screens, and typed navigation in `commonMain`. Android implementations for CameraX, storage, permissions, location, and EXIF live in `androidMain`.
- ViewModels expose immutable screen state through StateFlow. Compose renders the state and reports user actions. Platform adapters implement application-owned contracts such as `CameraGateway` and `GalleryPhotoSource`.
- The camera screen owns the CameraX session. Opening the gallery stops the camera hardware. Returning via Predictive Back resumes it after the navigation gesture commits.

[Architecture overview](docs/ARCHITECTURE.md) · [Camera backend ADR](docs/adr/001-camera-backends.md) · [Navigation ADR](docs/adr/002-navigation.md) · [Dependency injection ADR](docs/adr/003-dependency-injection.md)

## Build and test

Use JDK 21 and Android SDK Platform 36. The app compiles and targets API 36, supports API 24 and up, and targets JVM 11 bytecode. The Gradle daemon requests Azul JDK 21. The Wrapper checks the Gradle distribution checksum, and local builds enable the Gradle build cache and configuration cache. [Wrapper settings](gradle/wrapper/gradle-wrapper.properties) · [Daemon JVM settings](gradle/gradle-daemon-jvm.properties) · [Gradle properties](gradle.properties) · [Android app configuration](androidApp/build.gradle.kts)

For IDE builds, use an [Android Studio version that supports AGP 9.5](https://developer.android.com/build/releases/about-agp#android_gradle_plugin_and_android_studio_compatibility), such as Rabbit 2 (2026.2.2). Gradle 9.9.4 and AGP 9.5.3 exceed the [fully supported ranges for Kotlin Multiplatform 2.4.20](https://kotlinlang.org/docs/multiplatform/multiplatform-compatibility-guide.html). Check [Koin compiler plugin compatibility](https://github.com/InsertKoinIO/koin-compiler-plugin/releases/tag/1.2.4) before upgrading Kotlin.

From the project root, run the debug build and both local test tasks.

```sh
sh ./gradlew :androidApp:assembleDebug
sh ./gradlew :androidApp:testDebugUnitTest :shared:testAndroidHostTest
```

With an Android device or emulator connected, run the instrumented tests.

```sh
sh ./gradlew :shared:connectedAndroidDeviceTest
```

On Windows PowerShell, replace `sh ./gradlew` with `.\gradlew.bat`.

| Test suite | Examples |
| --- | --- |
| Shared tests (`commonTest`) | Preset limits, geotagging eligibility, camera and gallery ViewModels |
| Android host tests (`androidHostTest`) | Focus coordinates, CameraX lighting, capture errors, JPEG orientation and dimensions, Koin wiring |
| Android app unit tests (`:androidApp`) | Rewarded ad cache |
| Instrumented tests (`androidDeviceTest`) | Gallery and photo details flows, focus gestures, JPEG processing and EXIF preservation |

Verify camera behavior and hardware lifecycle on a physical Android phone. [Contribution and verification guide](CONTRIBUTING.md)

## Android CI

[Android CI](.github/workflows/android-ci.yml) runs on pull requests and again on pushes to `main`, including merges. A newer run for the same PR cancels the older run. Manual runs and pushes to `main` run independently.

| Trigger | Debug build, local tests, app lint and instrumentation APK | API 36 emulator tests |
| --- | --- | --- |
| PR or push to `main` with a change outside the list below | Run | Skip |
| PR or push to `main` with only the listed files changed | Skip | Skip |
| Manual run | Run | Run when selected |

Automatic runs compare the entire PR or push. Only changes confined to `docs/**`, root-level `README.md`, `AGENTS.md`, `CONTRIBUTING.md`, `LICENSE`, `.gitignore` and `.github/PULL_REQUEST_TEMPLATE.md` can skip the build. Detection and the final **CI result** still run. Workflow changes and unknown paths trigger the build.

### Run CI manually

Once the workflow is on the default branch, open **Actions → Android CI → Run workflow** on GitHub. Select the branch, optionally check **Run instrumented tests on the API 36 emulator**, then click **Run workflow**. Manual runs bypass file filtering. There is no weekly schedule.

To run app lint locally, use `sh ./gradlew :androidApp:lintDebug`.

See the [development workflow](docs/DEVELOPMENT_WORKFLOW.md) and [coverage audit](docs/TEST_COVERAGE.md) for acceptance criteria, independent review and hardware checks.

## CodeQL security analysis

The [CodeQL workflow](.github/workflows/codeql.yml) uses GitHub's advanced setup. It runs on pushes to `main` that change Kotlin, Java, Gradle files or GitHub Actions definitions. Documentation-only changes skip the scan. There is no PR trigger or scheduled run.

Two jobs run independently. The Java/Kotlin job analyzes the code compiled by the Android debug build, including shared sources. The Actions job scans workflow definitions without building Android. Neither job uses release signing secrets.

To scan a branch manually, open **Actions → CodeQL → Run workflow**, select the branch and start the run. Check both jobs in **Actions** and review findings under **Security and quality → Code scanning**. CodeQL runs separately from Android CI and does not contribute to the required **CI result**.

## Optional advertising

Ads are disabled by default. The Android app can enable the AdMob test banner and rewarded test ads through Gradle configuration. UMP handles consent, and the grid menu offers a debug mode to compare preloading with loading on tap. [Test advertising setup](docs/specs/photo-gallery.md#test-advertising) · [Debug profiling](docs/specs/rewarded-composition-grid.md#debug-profiling)

## Automated Android releases

Pushing a version tag such as `v1.0.0` starts the **Android release** GitHub Actions workflow. It builds a signed APK and Android App Bundle with JDK 21 and Android SDK 36, checks both signatures, and publishes a GitHub Release with generated notes.

| Release asset | Use |
| --- | --- |
| `JustShootCamera.apk` | Install directly on an Android phone |
| `JustShootCamera.aab` | Upload to Google Play Console |

Signing credentials come from GitHub Actions secrets and the keystore is created temporarily on the runner. The release workflow pins external actions to commit hashes.

[Workflow source](.github/workflows/android-release.yml)
