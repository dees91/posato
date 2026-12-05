# `RELEASE-011`: Verify and publish Posato 1.7.0

- **Review tier:** `high-risk`
- **Tier reason:** Signed artifacts, two stable update feeds, an App Store
  submission, the first Google Play update through the API, and the first
  Windows package upgrade cannot be taken back once installations read them.
- **Dependencies:** `SESSION-012`, `SESSION-011`, `HISTORY-002`,
  `SCHEDULE-008`, `MACOS-032`, `ANDROID-004`, and `DOCS-008` (#248) are
  merged. Release 1.7, wave R1.7/W3.
- **Integration group:** `PR-RELEASE-1-7`, milestone `1.7.0`.
- **Authority:** [release roadmap](../release-roadmap.md), row
  `RELEASE-011`; [`releasing.md`](../../development/releasing.md); the
  [`RELEASE-010` record](../executions/release-010-release-1-6.md) (the last
  release, with Windows); the
  [`ANDROID-003` record](../executions/android-003-google-play.md) and
  [Google Play publishing](../../development/google-play.md) (the Play upload
  path); [ADR 0008](../../decisions/0008-macos-update-delivery.md).
- **Record:** [execution record](../executions/release-011-release-1-7.md)

## Outcome

Follow `releasing.md`. Differences for 1.7.0:

- **Mandate:** the maintainer delegated release 1.7 end to end on
  2026-12-05 (`user-confirmed`): the agent gives the go of step 6 itself once
  every check and the completed-change review pass, merges, tags, and
  publishes on every channel. A product defect found here is not shipped as
  a known issue: it is fixed test-first in its own pull request through
  `babysit-pr`, followed by a new R and new candidates and a rerun of the
  affected lines; a fix that needs a maintainer decision stops the release.
  Nothing comments on or closes issues #235 and #236; `Refs #235` and
  `Refs #236` are allowed.
- **Versions:** `MARKETING_VERSION = 1.7.0`; macOS build 34 for both
  architectures (both published feeds hold 33); the iOS build is
  `store status`'s `nextBuildNumber` (10 on 2026-12-05); Android
  `versionName` 1.7.0 with build digit 1, so the APK and the AAB of one
  Gradle run both carry `versionCode` 1070001 (above Play's 1060103 and the
  GitHub APK's 2).
- **Android returns to the cycle:** the signed APK goes to GitHub Releases
  and the upload-signed AAB with its R8 mapping goes to Google Play through
  `play upload --track internal` with the `DOCS-008` release notes
  (`docs/store/<locale>/play/whats-new-1.7.0.txt` copied as `<locale>.txt`),
  then, after the go, `play promote --version-code 1070001 --from internal
  --to production`. `play listing --dir docs/store` writes the 1.7 Play
  description. A rejected or abandoned upload consumes its digit; the next
  takes digit 2.
- **Windows:** as in 1.6, the arm64 MSI is built in the Tart Windows guest
  from a clean clone of R and the x64 MSI by the `Windows package` workflow
  on R; both unsigned, with the SmartScreen line already in the
  `DOCS-008` notes. 1.7.0 is the first MSI that upgrades an installed one,
  so the matrix upgrades 1.6.0 to 1.7.0 in place.
- **Release assets:** ten: the eight of `releasing.md` step 7 plus
  `Posato-1.7.0-arm64.msi` and `Posato-1.7.0-x64.msi`; one `SHA256SUMS`
  covers the other nine.
- **Store:** `store prepare` with the `DOCS-008` text for the six locales
  (no screenshot change expected); release type `after-approval`, so iOS
  1.7.0 goes live on its own after App Review (`user-confirmed`).
- **Reduced matrix**, as in 1.4 to 1.6: no replacement of the 1.6.0 DMG
  before publication and no iPhone upgrade over a 1.6.0 build. Kept:
  `primary` with the fresh arm64 DMG, `ventura` with the Intel DMG and its
  verification candidate, the test iPhone, the Linux clone with the arm64
  `.deb`, Posato's Android emulator with the signed APK, a Windows clone
  with the arm64 MSI, folder sync between release builds, and the in-app
  update from 1.6.0 on a kept `primary` clone after publication. iCloud
  returns, on development builds of R, because the iPhone's row checks
  receive their pauses through it.
- **Row checks**, on the iPhone and Android, which `SESSION-012` and
  `SESSION-011` verified only on the desktops: received pauses enforced
  without **Retry** (several in a row); **End early** on a scheduled pause
  with a manual pause beside it leaves no session running; a pause that
  ends while Posato is terminated, after which the next launch shows no
  **Retry** or notice. On the iPhone a day with a scheduled pause that ran
  becomes **Ran as planned** in **History** across a real midnight, on a
  development build of `e15cc7f6`, whose product paths equal R's.
- **1.7 changes**, one representative run per target: **History** opens
  on each target; **Take a break** answers at once on the iPhone
  (`SCHEDULE-008`); `proxy-capacity` during a pause on `primary`
  (`MACOS-032`); About on Android shows 1.7.0 (`ANDROID-004`).
- **Migrations:** cheap in-place upgrades keeping a set, a website, and a
  schedule: Linux and Android from 1.6.0, Windows from the 1.6.0 MSI; the
  Mac through the in-app update.

## Boundaries

- No new features; a defect found here gets its own fix pull request.
- Public copy is `DOCS-008`'s, already merged; the GitHub release notes come
  from its record.
- Authenticode signing, the Microsoft Store, and staged Play rollouts are
  out of scope.

## Acceptance

- `AC-01`: both DMGs and feeds, the APK, the AAB, both `.deb` files, and
  both MSI packages come from R; the record lists their hashes, the
  consumed build numbers, and the Android digit; the host checks of
  `releasing.md` step 3 pass.
- `AC-02`: the matrix in the record passes, including the row checks, and
  after publication 1.6.0 updates in the app to 1.7.0.
- `AC-03`: tag `v1.7.0` and its GitHub Release exist and are latest; the
  downloaded assets match the verified outputs; both public feeds verify.
- `AC-04`: Google Play's production track holds 1070001 in six languages;
  iOS 1.7.0 is `WAITING_FOR_REVIEW` with automatic release; the site, the
  README, and the limits page show the release; Projects says Done and
  milestone `1.7.0` is closed.

## Verification

<!-- Unattended by default (AGENTS.md): macOS in a Tart VM with --vm, never on the host Mac; iOS on the test iPhone. -->

- The matrix in the record's plan, on the release builds, the Intel
  verification candidate, and development builds of R for iCloud.

## Decisions or blockers

- Decided 2026-12-05 (`user-confirmed`): the overnight mandate above,
  automatic release after App Review, and no comment on #235 or #236.
