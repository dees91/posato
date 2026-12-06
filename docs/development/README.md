# Development Baseline

The accepted [engineering quality contract](engineering-quality-contract.md)
is the standing authority for code quality, tests, review, dependencies,
security and privacy applicability, local verification, CI timing, and the
Definition of Done. Task planning and evidence follow the
[repository task workflow](../tasks/README.md).
Reviewers apply the [review rules](review-rules.md).

PoC tool versions and module boundaries are evidence, not automatic MVP
requirements. The first production build has been scaffolded under the
accepted PR #1 boundaries.

The accepted module, target, Metro, native-helper, extension, deployment, and
generator-import boundaries are in
[ADR 0003](../decisions/0003-mvp-application-architecture-baseline.md). All
seven preparation gates and the ready checkpoint are complete.

## Build from source

Posato 1.0 for Mac is available from GitHub Releases; see
[availability](../product/limits-and-platforms.md#availability). Build from
source for development and evaluation using the steps below. The release
verdict is recorded in the
[release candidate record](../tasks/executions/release-002-release-candidate.md).

Requirements:

- A Mac with Apple silicon, Xcode, and an iOS Simulator runtime that supports
  iPhone 17 (used by the test suite).
- Java 17 or later to launch Gradle, installed system-wide or through
  `JAVA_HOME` so that Xcode build phases can find it; the build downloads the
  JDK 21 it uses.
- Android SDK Platform 36 and Build Tools 36.0.0, with `ANDROID_HOME` pointing
  to the SDK. It is used only for shared Compose previews; Posato is not an
  Android app.

Clone the repository, then run:

```shell
git clone https://github.com/dees91/posato.git
cd posato
./gradlew :desktopApp:run      # run the macOS app
./gradlew qualityLint          # formatting and static analysis only, before a commit
./gradlew iosSwiftTest         # native iOS Swift tests on a throwaway Simulator
./gradlew quality              # formatting, analysis, tests, and packaging checks
```

Build the iOS app for the Simulator:

```shell
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp \
  -sdk iphonesimulator -destination 'generic/platform=iOS Simulator' \
  CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO build
```

These steps need no Apple credentials, and the apps run without blocking or
sync. Blocking, the macOS helper, and iCloud sync need Apple Development signing
with the Posato app identifiers, iCloud container, and App Group, which are
registered to the Posato developer team; building signed variants under another
team currently requires changing those identifiers throughout the project. The
iOS Simulator cannot use Screen Time controls. See
[Foundation local use](#foundation-local-use) and
[Apple development provisioning](apple-provisioning.md).

## First production pull request

`user-confirmed` (2026-08-24): PR #1 is a small production skeleton. It adds:

- fresh KMP application modules independent of the PoC module graph;
- accepted application and target identifiers;
- one minimal shared Compose screen running in the macOS and iOS applications;
- small semantic platform contracts, with test fakes when behavior requires
  them;
- behavior-focused tests when applicable, formatting, static checks, and CI
  for the introduced targets.

Gate 5 defines the required CI outcome but does not configure a pipeline.
`FOUNDATION-001`, `QUALITY-001`, and `CI-001` share one PR #1 brief,
execution record, and completed-change review. CI must complete before PR #1
merges or the first parallel implementation wave begins, whichever happens
first.

`FOUNDATION-001`, `QUALITY-001`, and `CI-001` are complete. The first hosted
GitHub Actions run and the manual Codex review passed, and the foundation was
merged. This section preserves its original boundary; the root
[README](../../README.md#how-it-works) describes today's MVP.

## Foundation local use

The Gradle daemon runs on Eclipse Temurin JDK 21, while the desktop target
emits JVM 17 bytecode. The checked-in daemon JVM criteria takes precedence
over the launcher JVM used by Android Studio, `JAVA_HOME`, or the wrapper and
uses the Foojay resolver to provision Temurin 21 when it is not installed.
The wrapper still needs a Gradle-compatible launcher JVM; Xcode build phases
therefore require Java to be available in their development shell.

Inspect the effective launcher and daemon JVMs with:

```shell
./gradlew --version
```

The `Daemon JVM` line must report Java 21 and Eclipse Temurin. Android Studio
may continue to report its bundled JBR as the `Launcher JVM`.

## Compose previews

The shared module has an Android KMP library target only because common Compose
previews require Android tooling. It is not an Android application or MVP
platform target. Install Android SDK Platform 36 and Build Tools 36.0.0, sync
the project in Android Studio, then open a screen file to inspect its phone and
desktop preview functions. Their shared named cases live in the adjacent
`*PreviewDataProvider.kt` file.

Run the current desktop shell with:

```shell
./gradlew :desktopApp:run
```

Build the credential-free iOS Simulator host with:

```shell
xcodebuild \
  -project iosApp/iosApp.xcodeproj \
  -scheme iosApp \
  -sdk iphonesimulator \
  -destination 'generic/platform=iOS Simulator' \
  CODE_SIGNING_ALLOWED=NO \
  CODE_SIGNING_REQUIRED=NO \
  build
```

The original PR #1 omitted blocking, synchronization, and native helpers.
Later increments added behavior and native foundations; use the
[MVP roadmap](../tasks/mvp-roadmap.md) for the remaining integration work.

## Local quality gate

Run the repository-owned aggregate gate from the repository root:

```shell
./gradlew quality
```

It checks root and module Kotlin formatting with ktlint, analyzes both
application modules with Detekt and Compose Rules, compiles warning-free JVM,
iOS, and preview-only Android source, runs shared JVM/iOS, desktop, tooling,
and native helper tests, and creates and checks the macOS distributable.
It also runs the Swift XCTest suites through `iosSwiftTest` when the branch
changes a file they guard (`user-confirmed` 2026-10-08): anything under
`iosApp/` or `shared/src/iosMain/`, `shared/build.gradle.kts`, the two common
enforcement rules the Swift side mirrors (`ExpiryDisplacement.kt` and
`PauseComposition.kt`), `gradle.properties`, `gradle/libs.versions.toml`,
`tools/quality/ios-swift-test.sh`, or the `IosSwiftTestTrigger` build logic
that makes this choice. The comparison is with the merge base with
`origin/main`, counts uncommitted and untracked files, and lists both paths of
a moved file; when it cannot be made, the suites run. A successful `quality`
prints a "Swift XCTest" line just before the build summary that says whether
they ran and why. A run costs about 145 s, nearly all of it Simulator setup
and the test host's launch, while the suites guard code that few changes
touch. `./gradlew quality iosSwiftTest` always runs them, as every release
commit does. The suites were the only part of `quality` that launched the iOS
app; a change that could break its launch is caught by the application
verification that every app change already requires.
The distributable embeds the pinned Sparkle release, which `downloadSparkle`
keeps in `posato-downloads/<sha256>/` under the Gradle user home (`~/.gradle`
by default) and verifies before every use, so only the first build on a
machine needs github.com. A machine without that access can seed the
directory with the archive whose SHA-256 the task pins.
`quality` and `qualityLint` also run `verifyRoadmapRevision`: when
`docs/tasks/release-roadmap.md` differs from its version at the merge base
with `origin/main` (uncommitted edits included) in any line besides the
`- **Revision:** N` header, the number must rise, typo fixes included. It may
not fall, and it may rise by more than one only when the prose names each
skipped revision, as a pull request that carries two revisions does. Without
a merge base, for example before `origin/main` is fetched, the task prints
that it did not check and passes. GitHub CI does not run `quality`, so the
local gate is where it applies.
Detekt writes Checkstyle, HTML,
Markdown, and SARIF reports under each module's `build/reports/detekt/`;
ktlint writes plain-text and Checkstyle reports under `build/reports/ktlint/`
in each checked project.

Run native Swift tests alone with `./gradlew iosSwiftTest`. This requires an
Apple Silicon Mac, selected Xcode, and an installed iOS Simulator runtime
supporting iPhone 17. The gate creates and deletes its own Simulator without
using the maintainer's existing Simulator or device data. It builds Kotlin
first, then invokes Xcode with the prebuilt framework and Compose resources,
avoiding nested Gradle builds. Every invocation runs tests again. Reports and
`.xcresult` bundles remain under ignored `build/ios-swift-tests.*/`.
Interrupted runs retain their reports; there is no hosted report upload.

`./gradlew iosHostBuildCheck`, also included in `quality`, compiles the unsigned
Debug iOS device host and Release Simulator host. It prepares the matching Kotlin
frameworks first and skips nested Gradle invocation from Xcode. These compile-only
checks need no connected phone or signing credentials. Debug `iphoneos` includes
the real picker/authorization code excluded from Simulator builds; Release covers
the fallback configuration. Logs remain in ignored `build/ios-host-builds.*/`.
The host checks run sequentially after Swift XCTest when both tasks are requested,
with separate derived data from the test runner. They do not install or launch apps.

The shared Xcode scheme includes `iosAppTests`. Native simulator-compatible
mapping-store, CryptoKit, Keychain-boundary, enforcement, and expiry tests run
without signing credentials. Device-only tests keep their existing Simulator
skip conditions; their physical-device checklists remain required for those
capabilities. This is not an automated UI or release-readiness claim.
The scheme's all-tests action is intended for Simulator use. On a physical
iPhone, select only the named cases from the relevant device checklist:
suspended-expiry setup and verification require a human force-quit/wait
interval and must not run back-to-back through a blanket Test action.

The pinned quality set is ktlint Gradle plugin 14.2.0, ktlint 1.8.0, Detekt
2.0.0-alpha.6, and Compose Rules 0.6.4. The Detekt prerelease is the narrow
maintainer-accepted exception recorded in the quality contract and must be
replaced by the first compatible stable Detekt 2 release. Generated Compose
Resources source is excluded from ktlint; repository-owned Kotlin has no lint
baseline.

## Local quality and merge check

`user-confirmed` (2026-09-07): GitHub CI is disabled for now, superseding the
manual-dispatch and required hosted-check policies. The CI workflow is disabled
on GitHub and removed from source; Git history preserves it for a deliberate
future restoration. No automatic restoration date is defined.

`user-confirmed` (2026-10-04): the implementing session owns the full gate;
the merging session reruns it only when its own rebase changed code.

Before marking a pull request ready:

1. Rebase the branch onto the current `main` (a stack: every branch, bottom
   up), then run `./gradlew quality` on its tip after the last correction,
   including native iOS Swift tests when the branch touches what they guard.
   Two changes that each pass can fail
   together, as a method that crossed its length limit did after
   `SCHEDULE-004` met `MACOS-015`. Resolve failures rather than treating
   disabled CI as a waiver. Between corrections, `./gradlew qualityLint` runs
   only formatting and static analysis: ktlint and Detekt for every Gradle
   module, the prototypes included, and swift-format and SwiftLint for the
   native helper and companion, so most findings appear before the full
   gate. Fix Swift formatting in place from the module directory with the
   paths its `swiftFormatCheck` lints, for example in `macosHelper/` or
   `macosSyncCompanion/`:

   ```shell
   xcrun swift format format --in-place --recursive Package.swift Sources Tests
   ```

   In `tools/posato-control/` the paths are `native`,
   `ios-driver/PosatoDriverHost`, and `ios-driver/PosatoDriverUITests`.
   Never pipe a gate's output in a way that drops its exit code: write it to
   a file with `./gradlew quality > quality.log 2>&1; echo $?`, or run
   `set -o pipefail` before piping it.
2. Complete the task's required review and applicable native/device verification.
3. Record the tested revision and result in the PR. Rerun affected checks
   after subsequent changes, following the quality contract.

At merge, rebase again when `main` moved. Rerun `./gradlew quality` only when
that rebase changed code, such as a conflict resolved in source or another
change merged into the same module; a documentation-only conflict needs no
rerun.

`main` still requires a PR, including for administrators; force pushes and
deletion remain disabled. No required status check, strict up-to-date check, or
mandatory GitHub approval count is configured. GitHub cannot enforce a local
test result: the implementing and merging sessions own this checklist. Administrators
can still edit branch protection itself.

## Verification driver

`posato-control` is the agent-facing driver that builds, launches, drives,
inspects, screenshots, and resets the macOS application and the iOS
application on the Simulator and on a connected iPhone. It is a platform-build
and manual-inspection driver, not an automated UI test suite: nothing it
drives runs in `./gradlew quality` or in CI, and the aggregate gate only runs
the module's ktlint, Detekt, unit tests, and Swift format check.

```shell
./gradlew :posato-control:installDist
tools/posato-control/build/install/posato-control/bin/posato-control doctor
```

Every command prints one JSON envelope and takes `--target desktop|simulator|device`.
The desktop target runs only inside a Tart VM (`--vm primary|peer|legacy|ventura`) and never
drives the application on the host Mac, where the installed Posato is the
maintainer's real copy; the physical iPhone needs
`posato.apple.developmentTeam` in the ignored `local.properties` file. Run
evidence lives outside the checkout, in a run directory every worktree
shares (`posato-control artifacts` prints it), and other state under the
ignored `build/verification/` directory. The command
reference, query syntax, scenario format, and per-target notes live in
[`tools/posato-control/README.md`](../../tools/posato-control/README.md).

Verification is unattended and mandatory for every task (`AGENTS.md`): the
desktop app runs inside Tart virtual machines and the iOS app on a dedicated
test iPhone; the one-time setup is in the
[unattended verification guide](unattended-verification.md).

## Apple development provisioning

`posato-provisioning` obtains the Apple development certificate, device
registrations, and provisioning profiles the Posato targets need, so no
developer-portal step blocks an agent. It needs an App Store Connect API team
key the maintainer creates once and keeps outside Git, and like the
verification driver it never runs in CI. Setup, the command reference, the
profile destinations, and the privacy boundary are in
[`apple-provisioning.md`](apple-provisioning.md). Its `play` commands publish the Android app on Google
Play with a service-account key, described in
[`google-play.md`](google-play.md).
