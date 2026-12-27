# JustShootCamera Architecture

Android phones are the current target. iOS support is planned.

## Modules and source sets

| Location | Responsibility |
| --- | --- |
| `:androidApp` | Android startup, app configuration, and optional Google Mobile Ads and consent integration |
| `shared/src/commonMain` | Domain contracts and policies, use cases, ViewModels, Compose screens, and Navigation 3 |
| `shared/src/androidMain` | CameraX sessions and gateway, permissions, location, MediaStore, EXIF, and platform UI hosts |
| `shared/src/commonTest` | Shared domain and presentation tests |
| `shared/src/androidHostTest` | Android implementation tests on the build host |
| `shared/src/androidDeviceTest` | Instrumented Android tests |

## Layer boundaries

Domain code defines semantic resolution presets, capture outcomes, and service contracts such as `CameraGateway` and `GalleryPhotoSource`. Domain and use case code depend on application-owned types. Android SDK, Compose, CameraX, Navigation 3, and Koin stay outside that layer.

ViewModels own immutable screen state exposed via StateFlow and initialize it explicitly. Screens render that state and report user intent through callbacks. The application shell owns the Navigation 3 back stack. Typed routes carry stable IDs for photos. See the [navigation ADR](adr/002-navigation.md).

Platform bindings implement the shared contracts. Keep SDK objects, native surfaces, storage handles, and platform exceptions inside their adapters. Map expected camera and save failures to application-owned outcomes and retain causes for platform diagnostics.

## Android camera and storage

Prefer a compatible rear-facing camera and try other compatible cameras if needed. Handle denied permissions and unavailable hardware in the camera UI.

A screen-owned CameraX session binds preview and capture together. The host retains the binding while the gallery is open and stops the hardware. When the camera route is committed and resumed, the host renews the preview surface request before reopening the camera. Predictive Back keeps the hardware stopped until the route change commits. Activity recreation closes the old session and creates a fresh one.

All presets share the session's capture mode. Apply the selected JPEG quality and long-edge limit to the saved file while preserving the aspect ratio and avoiding upscaling. The saved pixel dimensions determine the output resolution. See the [camera backend ADR](adr/001-camera-backends.md) and [preset defaults](specs/photo-capture.md#resolution-and-jpeg-quality-defaults).

Publish the JPEG through MediaStore in `DCIM/JustShootCamera`. Android 7–9 requires the legacy storage grant for shared writes. On Android 10+, save the app's own photos without broad storage access and use the folder picker when the user requests access to older captures. Location tags require opt-in, a foreground grant, and a recent fix. See the [gallery](specs/photo-gallery.md) and [photo details](specs/photo-details.md) specifications.

## Dependency injection

The Android entry point combines shared and platform modules using Koin with Koin Compiler Plugin. Use explicit bindings and constructor injection. Keep service lookup out of business logic and scope the camera dependencies to the screen owner. See the [dependency injection ADR](adr/003-dependency-injection.md).

## Verification

The maintainer handles verification by default. To conserve tokens, AI agents stop after implementation and run only checks explicitly requested by the user.

Use shared tests for domain rules and ViewModel state. Use Android host and instrumentation tests for adapter behavior. Verify camera capability, capture, and hardware lifecycle on a physical phone. See the [README](../README.md#build-and-test) for commands.
