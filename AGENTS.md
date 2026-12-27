# JustShootCamera

Android phones are supported. iOS support is planned. `:androidApp` owns Android startup and application configuration. `:shared` owns the Kotlin Multiplatform code and Android adapters.

- Follow [architecture](docs/ARCHITECTURE.md) and the accepted [ADRs](docs/adr/). Report conflicts between the code and accepted decisions.
- Keep domain code independent of the Android SDK, CameraX, Compose, Navigation 3, and Koin. Use application-owned contracts at platform boundaries and keep Android code in Android source sets.
- Keep composables focused on rendering state and reporting intent. Initialize the full UI state explicitly in the owning ViewModel.
- Use constructor injection and explicit Koin modules. Keep annotations, KSP, component scanning, and service lookup out of business logic.
- Use the Gradle version catalog. Keep changes focused and preserve dependency versions unless the work requires an update.
- Explain non-obvious constraints in English comments above the relevant code. Update affected docs.
- Preserve local changes. Work on a feature branch. Create branches, commit, push or merge only on explicit request.

## Find the requirements

- Check [current features and setup](README.md) and read the relevant [feature specifications](docs/specs/). [MVP](docs/MVP.md) is historical.
- Follow [contribution rules](CONTRIBUTING.md). For complex or high-risk work, use the [staged workflow](docs/DEVELOPMENT_WORKFLOW.md) and stay within the assigned role.
- Flag conflicts between the task, approved criteria, accepted ADRs and code. Get a decision before changing disputed behavior.
- During implementation, preserve approved requirements, acceptance tests and verification settings. Report suspected defects separately. Never weaken a check to obtain a pass.

## Verify changes

For implementation tasks, make the requested changes and stop. The maintainer handles verification to conserve tokens. Only run builds, tests, lint, automated checks, manual CI dispatches or a separate diff review when the user explicitly requests them. This applies even when a linked workflow calls for verification. Automatic GitHub Actions runs are unaffected.

When requested, run only the requested Gradle Wrapper tasks from the root. In PowerShell replace `sh ./gradlew` with `.\gradlew.bat`.

- Build: `sh ./gradlew :androidApp:assembleDebug`
- Local tests: `sh ./gradlew :androidApp:testDebugUnitTest :shared:testAndroidHostTest`
- App lint: `sh ./gradlew :androidApp:lintDebug`
- Connected tests: `sh ./gradlew :shared:connectedAndroidDeviceTest`

For an explicit review request, include new files in the diff review. For requested checks, report passes, failures and skips with reasons. Separate emulator evidence from physical phone checks. Compilation alone cannot establish camera behavior.

## Code Review Rules

- Compare the diff and tests with the approved criteria. Flag missing failure cases, stale callbacks, weakened assertions, hidden skips and changes to test discovery.
- Check cancellation, session disposal and hardware access during backgrounding and predictive navigation.
- Check saved JPEG dimensions, orientation and metadata. Flag location writes without valid consent or a recent fix.
- When permissions, data handling or advertising change, check the [privacy policy](docs/index.md) and consent flow.
- Give a concrete trigger, impact and code location for each finding. Identify remaining verification gaps separately.
