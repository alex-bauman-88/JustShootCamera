# JustShootCamera

Android phones are supported. iOS support is planned. `:androidApp` owns Android startup and application configuration. `:shared` owns the Kotlin Multiplatform code and Android adapters.

- Follow [architecture](docs/ARCHITECTURE.md) and the accepted [ADRs](docs/adr/). Report conflicts between the code and accepted decisions.
- Keep domain code independent of the Android SDK, CameraX, Compose, Navigation 3, and Koin. Use application-owned contracts at platform boundaries and keep Android code in Android source sets.
- Keep composables focused on rendering state and reporting intent. Initialize the full UI state explicitly in the owning ViewModel.
- Use constructor injection and explicit Koin modules. Keep annotations, KSP, component scanning, and service lookup out of business logic.
- Use the Gradle version catalog. Keep changes focused and preserve dependency versions unless the work requires an update.
- Keep comments that explain non-obvious technical constraints. Update affected docs and verify the Android build and relevant tests with the Gradle Wrapper.
- Preserve local changes. Create branches, commit, or push only when the user asks. Follow [CONTRIBUTING.md](CONTRIBUTING.md) for contributions.
