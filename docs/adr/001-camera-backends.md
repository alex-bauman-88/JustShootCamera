# ADR-001 — Platform Camera Backends

- Status: Accepted
- Date: 2026-09-13

## Context

Android phones are the current target. iOS support is planned. Camera capabilities and available capture modes vary across devices and platforms.

## Decision

Use CameraX on Android. Choose a compatible rear-facing camera when possible and fall back to another compatible camera. Report camera unavailability through application-owned outcomes.

### Shared abstraction

Keep `CameraGateway` in the shared domain. The contract exposes capture requests, lighting capabilities, and application-owned results. SDK types, platform file handles, and exceptions stay inside the adapter. An iOS backend can implement the same contract when support is added.

## Camera preview

The platform UI supplies the viewfinder surface. The Android adapter uses one CameraX session for preview and capture and coordinates their lifecycle without passing the surface through the domain.

## Resolution semantics

Expose `LOW`, `MEDIUM`, and `HIGH` as shared presets. The [product spec](../specs/photo-capture.md#resolution-and-jpeg-quality-defaults) defines the output limits and quality. The platform chooses a supported capture configuration and processes the final JPEG to meet the selected preset. Verify the actual pixel dimensions of the saved image.

## Consequences

The shared application can test capture behavior through its own contract. Compatibility, native resources, and camera lifecycle require verification on the corresponding devices.
