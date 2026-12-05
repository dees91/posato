# Execution: `RELEASE-011`

- **Brief:** [Verify and publish Posato 1.7.0](../specifications/release-011-release-1-7.md)
- **Status:** `in-progress`
- **Review tier:** `high-risk`
- **Implementer:** Claude, under the maintainer's overnight delegation
- **Reviewer:** independent agents (plan and completed change)
- **Branch:** `release-011-release-1-7`
- **Updated:** 2026-12-05

## Plan

Revision 2, after the plan review. `releasing.md` steps 1 to 9 with the brief's differences:

1. **Open:** brief, this record, draft pull request with milestone `1.7.0`,
   the mirror item In Progress; the plan review before any candidate.
2. **R**, once `DOCS-008` (#248) is merged and this branch is rebased on
   it: `MARKETING_VERSION = 1.7.0` and Android `versionName` 1.7.0;
   `DOCS-008` already added `docs/releases/1.7.0-appcast-notes.txt` and the
   dated `PRIVACY.md`. `./gradlew quality iosSwiftTest` in a clean clone of
   R. `git diff --name-only e15cc7f6 <R>` may list, outside the paths step 6
   allows, only `Version.xcconfig` and `androidApp/build.gradle.kts` with
   their version lines alone, so the iPhone History run on `e15cc7f6`
   counts for R; the output goes into this record. Before the tag, open
   pull requests and the `babysit-pr` queue are checked for product changes
   that could land between R and the merge.
3. **Candidates** from clean clones of R, each claimed in `machine-ledger`:
   both macOS feeds (build 34), the x86-64 verification candidate with a
   throwaway key, host checks; iOS build 10 archived, exported, validated,
   uploaded; `store prepare` for six locales, rerun to `unchanged`; the APK
   and AAB with digit 1, signed and checked; both `.deb` files and the x64
   MSI from recorded workflow dispatches on R; the arm64 MSI in the Windows
   guest from a clean clone of R with its provenance; MSI properties read;
   the AAB uploaded to Play's internal track with the release notes and the
   R8 mapping, and `play status` read back.
4. **Matrix**, in an order that keeps at most two guests and never a Linux
   and a macOS clone together:
   - `primary`, arm64 DMG: Gatekeeper, onboarding, update consent, a manual
     pause with `observe`, a schedule that starts and ends with the window
     closed, `proxy-capacity` during a pause (`MACOS-032`: no
     `closedWithoutAnswer`, 503 while full, 2xx after release), **History**
     opens.
   - `ventura`: Intel DMG Gatekeeper, the Intel notice, nothing after Quit;
     candidate setup, a blocking pause, a scheduled start.
   - Test iPhone with a development build of R, paired through iCloud with
     a `primary` clone running the development build of R
     (`flow icloud link` on both, `pause-sets-notice-desktop.json` then
     `pause-sets-desktop.json` first, `flow icloud remove` at the end): five
     pauses started on the Mac and received on the iPhone, each enforced
     without **Retry**; a schedule created on the Mac starts on the iPhone
     beside a manual pause started on the iPhone, and **End early** on the
     iPhone leaves no session; a pause received from the Mac ends
     while Posato is terminated on the iPhone, and two launches show it
     ended with no **Retry** or notice; **Take a break** answers at once
     and restrictions return; the core flow. The History day-end run on
     `e15cc7f6` comes from the separate overnight run and is cited; the
     development build of R goes onto the iPhone only after that run has
     read 5 December as final, so it does not disturb it.
   - Linux clone, arm64 `.deb`: an in-place upgrade from 1.6.0 keeping a
     set, a website, and a schedule; onboarding; four `/etc/hosts` lines per
     website, the chosen application ended, the file restored exactly after
     **End session early**; **History** opens. It creates the folder
     workspace.
   - Android emulator `posato-android`, signed APK: in-place upgrades from
     the 1.6.0 APK keeping a set and a schedule, and from a 1.6.1 APK
     (rebuilt from `5dae191f` in its own clean clone with digit 3, so
     `versionCode` 1060103 as on Play, release-signed, hash recorded) with
     a linked folder that
     stays linked; About shows 1.7.0;
     a pause answering `127.0.0.1` and covering a chosen application; it
     joins Linux's workspace and receives five pauses from Linux, each
     enforced without **Retry**; a schedule created on Linux starts on the
     phone beside a manual pause started on the phone, and **End early** on
     the phone leaves no session; a pause received from Linux
     ends while Posato is terminated, and two launches show it ended with
     no **Retry** or notice; **History** opens.
   - Windows clone: the 1.6.0 arm64 MSI with a set, a website, and a
     schedule, upgraded in place by the 1.7.0 arm64 MSI with the data
     kept, one Posato in Installed apps, the service on the 1.7.0 binary;
     a pause with an early end; it joins with a code from Android and three
     pauses started on Android are each enforced without **Retry**; **History** opens; uninstall
     leaves no service.
   - Before publication, a fresh `primary` clone with 1.6.0 set up (helper,
     website, application, schedule, consent) and a schedule shown to
     start on its own, kept for step 7.
5. Completed-change review, then the go (`agent-delegated` under the
   mandate), merge, tag, the GitHub Release with ten assets compared byte
   for byte, both public feeds, the in-app update 1.6.0 to 1.7.0,
   `play listing`, `play promote` to production, `store submit` with
   automatic release, public checks, the mirror, and the milestone.
6. Closeout after App Review and Play review in a follow-up pull request.

## Plan review

- **Verdict:** `approved` on revision 2 (`fe9aeb42`), after
  `changes-required` on revision 1, no Critical; every
  Required finding folded into revision 2: the `e15cc7f6` comparison allows
  the two version lines; `DOCS-008` merging before R is a stated difference
  with step 6.1's date check; a rollback per channel; the MSI
  `ProductCode` and upgrade assertions; the early end shaped as the
  `RELEASE-010` defect (schedule from the sender, manual pause and end on
  the phone). Recommended accepted: the iPhone order around the History
  run, the 1.6.1 Android upgrade, Play promotion before the GitHub Release,
  the open pull request check before the tag, three received pauses on
  Windows. Optional accepted: the closeout names the throwaway key, the
  candidate clone, the ledger releases, and copying cited runs out.
  Declined: `bundletool` on the AAB (not installed; Play reads the version
  code on upload and `play status` reports it).

## Decisions

`agent-delegated` (2026-12-05) under the maintainer's overnight mandate:

- Android build digit 1 (`1070001`) for the APK and the AAB of one run, so
  the GitHub and Play builds of 1.7.0 carry one `versionCode`.
- iCloud on development builds of R carries the iPhone's received pauses,
  since the iPhone's folder join needs the Files picker the driver cannot
  drive (`QUALITY-015`).
- The Play upload goes to the internal track first and is promoted to
  production only after the go; there is no device installed from Play,
  because the emulator has no Play Store account and the Galaxy needs a
  person in the Play Store. The APK and the AAB come from one Gradle run.
