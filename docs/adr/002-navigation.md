# ADR-002 — Shared Application Navigation

- Status: Accepted
- Date: 2026-09-13

## Decision

Use Compose Multiplatform Navigation 3 in `shared/src/commonMain`. `AppNavigation` owns the back stack and handles push and pop. Composables report navigation intent through callbacks. ViewModels and domain code remain independent of navigation framework types.

## Destinations

`Camera` is the start destination. It opens `Gallery`, which opens `PhotoViewer` with a stable `PhotoId`. Photo details are presented as a sheet owned by the viewer. Back dismisses the sheet before popping the viewer.

## Persistence

Use application-owned, serializable `NavKey` types and explicitly register their serializers for multiplatform back-stack restoration. Persist route identifiers and per-entry state so rotation and process recreation can restore the appropriate screen position.

## Rationale

A shared navigation host owns screen transitions and route state, and can be reused when iOS support is added. Navigation 3 supports typed keys and gives the application direct ownership of the back stack. This shared host is the default for future platforms. Platform-specific navigation requires a concrete platform constraint.

See the [architecture](../ARCHITECTURE.md) and [gallery specification](../specs/photo-gallery.md) for the platform and feature boundaries.
