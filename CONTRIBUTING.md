# Contributing to JustShootCamera

Pull requests are currently limited to repository collaborators. Bug reports, feedback, and feature suggestions are welcome through GitHub Issues and Discussions.

Start with [setup and test commands](README.md#build-and-test). Use a branch from `main` and keep each pull request focused on one change. Follow the [architecture](docs/ARCHITECTURE.md) and [accepted decisions](docs/adr/).

## Choose the workflow

For a small, well-understood change, describe the expected outcome, make the change and inspect the diff. Add a regression test for a reproducible bug where practical. For documentation alone, check links and examples.

For complex changes or risks to user photos, permissions, location, consent, camera lifecycle or concurrency, follow the [staged workflow](docs/DEVELOPMENT_WORKFLOW.md). Start from the relevant [specification](docs/specs/) or [template](docs/specs/TEMPLATE.md). A one-line change to a permission check can warrant the full process.

## Verification before review

The maintainer handles verification by default. To conserve tokens, AI agents stop after the requested edits and perform checks or a separate review only on explicit request. This applies throughout the staged workflow. See [Android CI](README.md#android-ci) for automatic PR and post-merge checks. To run connected tests on GitHub, [start a manual run](README.md#run-ci-manually) on the PR branch with the emulator option enabled.

For code changes run the debug build, both local test tasks and app lint. Run connected tests for changes to Android adapters, JPEG processing, gestures or navigation. Check camera behavior on a physical phone. Include model, Android version, steps and observed results. Record missing evidence and arrange verification before merging affected behavior.

For security-sensitive changes, the maintainer can [run CodeQL manually](README.md#codeql-security-analysis) on the PR branch before merging. A passing Android CI result does not include CodeQL findings.

Use synthetic fixtures. Keep personal captures, precise coordinates, device identifiers, signing material, local settings and build outputs out of patches and logs. Check the [privacy policy](docs/index.md) when changing data practices.

### Build tool upgrades

Sync the project in Android Studio. Run the [local checks](README.md#build-and-test) and app lint, then run the connected suite on API 36. Check that each suite discovered and ran its tests. Repeat the debug build to check configuration cache reuse.

With release signing configured locally, build both artifacts without publishing a release.

```sh
sh ./gradlew --no-configuration-cache :androidApp:assembleRelease :androidApp:bundleRelease
```

Keep the signing properties (`justShootReleaseStoreFile`, `justShootReleaseStorePassword` and `justShootReleaseKeyPassword`) outside the repository. If signing credentials are unavailable, record the release check as skipped.

After merging, check the Gradle dependency submission on the merge commit. Compare the updated dependency graph and open Dependabot alerts with the pre-upgrade baseline. A successful submission confirms that GitHub received a snapshot. Review the resolved versions and dependency paths to determine which alerts were addressed.

## Pull requests and review

Use the [PR template](.github/PULL_REQUEST_TEMPLATE.md). Link the relevant criteria and identify any changes to the verification baseline. Reviewers should compare the requirements, tests and full diff, including Gradle and workflow files. Resolve discrepancies and rerun affected checks before merge.

AI contributors follow [AGENTS.md](AGENTS.md). State which stage an agent owns. Keep approvals with the maintainer. An agent may prepare a diff and report results without permission to commit or publish it.

Merge into `main` with a merge commit by default to preserve the review history. Keep release tags separate from routine contributions.
