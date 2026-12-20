# Contributing

Keep changes focused and update the affected documentation. Follow the [architecture](docs/ARCHITECTURE.md) and [accepted decisions](docs/adr/) when changing platform boundaries, navigation, or dependency injection.

Before submitting a pull request, review the diff and run the Android build and host tests listed in the [README](README.md). Run relevant instrumentation tests with a connected device or emulator. Verify changes to camera behavior on a physical Android phone and include the results in the pull request.

Keep machine-specific configuration, signing material, build outputs, and personal captures out of the contribution. Merge pull requests with a merge commit by default.
