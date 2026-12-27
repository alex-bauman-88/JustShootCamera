# Developing complex or high-risk changes

Use the [risk guidance](../CONTRIBUTING.md#choose-the-workflow) to decide when to use these stages. A maintainer approves transitions. Record evidence in the issue or PR so another contributor can reproduce the work without chat history.

## 1. Agree on behavior

Start with the [spec template](specs/TEMPLATE.md). Describe observable behavior, invariants, failure paths and exclusions. Give each acceptance criterion a stable ID and a verification method. Resolve open questions with the maintainer. Record the approved revision before deriving tests.

## 2. Establish the tests

Use a fresh session with the approved spec, public contracts and existing test utilities. Give it no proposed implementation. Derive tests for each criterion, including boundaries, denials, cancellation and late results where relevant. Prefer real domain logic and controllable fakes at platform boundaries. Document manual checks for hardware effects.

Run the tests against the baseline. For new behavior or a bug fix, record which assertion fails and why (RED). A setup failure proves nothing about behavior. If an API is missing, agree on a minimal contract first. For existing behavior, document why the test already passes and how it detects a regression.

Review the tests for missing cases and duplicated implementation logic. Record the approved spec, tests and test configuration as a revision or reviewed patch. A separate test commit is useful when authorized.

## 3. Implement and verify

Give another session the approved baseline and the production scope. Implement the behavior, run the tests (GREEN), then refactor and repeat the checks. Additional regression tests are welcome. Preserve the baseline, including fixtures, task filters, source sets and CI.

If an approved check appears wrong, isolate the conflict with a reproducer. Request separate review of the proposed correction. Resume affected work after approval and repeat the baseline check. Keep unrelated checks running.

## 4. Review independently

Start a fresh review with the original requirements, approved baseline, complete diff and test results. Leave out implementation chat history. A different model is optional. Check coverage criterion by criterion, including whether an incorrect implementation could pass. Inspect changes to mocks, assertions, test discovery, build scripts and workflows. Report concrete defects and unverified assumptions separately.

## 5. Verify the candidate and merge

Record the revision and the [CI result](../README.md#android-ci) for the candidate. Check which jobs ran. When instrumentation is relevant, record a [manual emulator run](../README.md#run-ci-manually) for the same revision or a connected device run. After merging, check the separate Android CI run on `main` for integration failures. When [CodeQL](../README.md#codeql-security-analysis) runs, confirm both analyses uploaded results for the merged revision and review new code scanning alerts. Verify hardware scenarios on a physical phone. Document unresolved risks in the [PR](../.github/PULL_REQUEST_TEMPLATE.md). The maintainer decides whether the evidence supports merging. Recheck affected stages after changes.

## Repository protections

Fresh sessions reduce shared assumptions. They cannot enforce access controls. The following are maintainer configuration options outside this checkout.

- Protect `main` against direct pushes. In the branch ruleset, require **CI result** and independent review where available. The final job checks detection and all expected jobs, including whether a skip was intentional. Leave the conditional build and emulator jobs optional in the ruleset. Require renewed review after changes.
- Require trusted review for specs, tests, Gradle configuration, the wrapper and workflows. Assign owners only to people who can actually review those paths.
- PR jobs run candidate code. For stronger assurance, verify the exact candidate on an isolated runner using trusted test inputs and a workflow controlled outside the candidate branch. Check test discovery and results against the approved baseline. Keep signing credentials out of verification jobs.
