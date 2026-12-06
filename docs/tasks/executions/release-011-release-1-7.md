# Execution: `RELEASE-011`

- **Brief:** [Verify and publish Posato 1.7.0](../specifications/release-011-release-1-7.md)
- **Status:** `done`: Posato 1.7.0 published 2026-12-06; closed out the
  same day without waiting for App Review or Google Play review, by the
  maintainer's decision
- **Review tier:** `high-risk`
- **Implementer:** Claude, under the maintainer's overnight delegation
- **Reviewer:** independent agents (plan and completed change)
- **Branch:** `release-011-release-1-7`
- **Updated:** 2026-12-06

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

## Result

- **R** = `80e43c22aaf46ba9eb1ffef84e5d829476819ab7`, on `main` after
  `DOCS-008` (#248, `da8749fa`); `./gradlew quality iosSwiftTest` passed in
  a clean clone of R on 2026-12-06 (9 min 30 s; Swift suites 28 and 252
  tests, 7 skipped, 0 failures). `git diff --name-only e15cc7f6 R` lists,
  outside the paths `releasing.md` step 6 allows, only `Version.xcconfig`
  (`MARKETING_VERSION` 1.6.0 to 1.7.0) and `androidApp/build.gradle.kts`
  (`versionName` 1.6.1 to 1.7.0), so the iPhone History run on `e15cc7f6`
  tested R's product.
- **macOS, build 34** (both published feeds held 33), G2 Developer ID
  `AE452250…D651`, from a clean clone of R:
  - `Posato-1.7.0.dmg` `2af51bda0e168ba15b3ea59327454417a8dca3f561db78aee878c875ea93ab35`,
    `appcast.xml` `810572c8b9431cb19ff4ad5d81339d95cee0de9ab31b983f1acf30522aebf650`;
  - `Posato-1.7.0-intel.dmg` `e4b0ed58ad19870e8c5e5c15e48d18804657c268fbf00a9276b407fb1c5d6606`,
    `appcast-intel.xml` `2eeb7770d61a0e786caac820fe0a56a71843c0237d51b64d7702fe95df83eece`;
  - the two macOS `SHA256SUMS` merged and checked with `shasum -a 256 -c`;
  - host checks of both: 38 Mach-O files each, all of the DMG's
    architecture; one item per feed at build 34, minimum macOS 13.0, arm64
    only in `appcast.xml`, the stable feed per architecture with one
    `SUPublicEDKey`; no Rosetta switch; Temurin 21.0.12.1 in both; app
    entitlements `automation.apple-events` and `cs.allow-jit`, as in 1.6;
    strict deep `codesign`, `stapler validate`, `spctl` (Notarized
    Developer ID).
- **Intel verification candidate 9701** (never published), throwaway key in
  Keychain account `posato-test-release-011`, loopback feed:
  `Posato-1.7.0-9701-intel-test.dmg`
  `acc6ecfb61dd341b823321ff3938205f350f0b80e9726889bf71de6092d6e933`,
  notarized, stapled, with the Rosetta switch. Deviation: its feed task
  stopped in `generate_appcast` on a Keychain prompt for the new throwaway
  key, which no Always Allow covered; it was ended after the stapled DMG
  had been written. The matrix uses only the DMG.
- **iOS 1.7.0 (10):** archived and exported from a clean clone of R; both
  bundles signed by Apple Distribution with Family Controls and the app
  group, the app with the Production CloudKit container and the keychain
  group, `get-task-allow` false, privacy manifests in both; validated,
  uploaded, `VALID`. IPA `0b7891b79dc204df2aea63a543bfa82fcf78a1c8331bf5fe19e815faa2e59076`.
- **Store:** `store prepare` created 1.7.0 with build 10, `after-approval`,
  and wrote What's New, the description, keywords, and screenshots for
  `en-US`, `pl`, `de-DE`, `fr-FR`, `es-ES`, and `pt-BR`, with the localized
  links; `store status` reports `localizationsComplete: true` and
  `PREPARE_FOR_SUBMISSION`. A rerun of all six reported every item
  `unchanged`.
- **Android, digit 1** (`versionCode` 1070001), one Gradle run in the clean
  clone of R:
  - `Posato-1.7.0.apk` `7516d93e62ada8767ae84978b16d64c0f16242f5473df147bf367a6d4281d84e`,
    `versionName` 1.7.0, v2 and v3 signatures, certificate SHA-256
    `9d9c67f8bfd8cf0c61d10f29c6d6c3c5fa78fb9d666a7bf79484261a2131d5b1`
    as before; `aapt2` shows no `testOnly` or `debuggable`;
  - `Posato-1.7.0-1.aab` `3417ff089056d9bd222a2b9b454c44032e54c523da53c291536cd1620349710a`,
    "jar verified", upload certificate SHA-256 `03:E0:BD:…:9A:C0` equal to
    the registered one; R8 map `262ec10a4888f79c55cc89edc47a710ac0c9ea22f8eaecb2a2bcc6ef5e612484`;
  - neither password in the clone or `~/.gradle`;
  - `play upload --track internal` with the six `DOCS-008` release notes:
    Play read `versionCode` 1070001 and the bundle's SHA-256 above.
  - The 1.6.1 base for the upgrade check, rebuilt from `5dae191f` in its own
    clean clone with digit 3 and the release key:
    `Posato-1.6.1-1060103.apk`
    `1794a299885216b6b7cf2e332425dcf4a7cc24af922a8b940b1d8d70487240b5`
    (never published).
- **Linux:** `Linux packages` run 47580421138 on R; both `.commit` files
  equal R and both `.sha256` check: `posato_1.7.0_arm64.deb`
  `16083d35bf9100ed9d3260b1628788e9a2f428300cf4692d11dc19354880ff03`,
  `posato_1.7.0_amd64.deb`
  `3931ccf31983c83c32a9cc2feff3034f8001b09669b314e544d57268d6c4968b`.
- **Windows:** x64 from `Windows package` run 47580424257 (dispatch on R,
  `.commit` equal to R after stripping carriage returns, `.sha256` checks):
  `Posato-1.7.0-x64.msi`
  `1d58e13e3f563f09296bd6b23872382d6096de180eab8968848c460efa5eb65b`.
  arm64 built by `posato-control build -t windows` (run
  `r011-win-msi-build`) with `POSATO_REPO_ROOT` on a clean clone of R
  (HEAD R, empty `git status`): input `posato.jar`
  `8fda3fb401e6b0944de3d8cbeb9b6395a779ad13fa3926d77424cbb05d204436`,
  `version.txt` (1.7.0)
  `bb7320d831e7a151aa901c35e7326c752fa2ef5024f30768c42319b8bed171ed`,
  `Posato-1.7.0-arm64.msi`
  `dd5a8fa77a507ff04fd2f6fdaa3e9942ec94033e64005da4b057ccbbac1d540d`.
  Both read in the guest (`r011-win-msi-props`, `-props2`):
  `ProductVersion` 1.7.0, `UpgradeCode`
  `{5BBD64CA-6B87-429A-90A8-0F4FA147E299}`, `ProductCode`
  `{03E9F99F-7DF0-3CEB-9E8A-517A77D164E8}` (1.6.0's arm64 was
  `{0752D274-C146-30EC-A458-0A51C9B6B974}`); both unsigned.

### Verification matrix (2026-12-06)

Run directories under `build/verification/runs/` of this worktree; every
line ran on the release builds, except `ventura`'s candidate 9701, the
1.6.x upgrade bases, and the iPhone's development builds.

| Target | Check | Result | Runs |
| --- | --- | --- | --- |
| `primary`, arm64 DMG | Gatekeeper (Notarized Developer ID), onboarding with the schedule consent, update consent | pass; a first install stopped on the Finder drag and the clone was recreated | `r011-pri-install2`, `-onboard`, `-consent` |
| `primary` | manual pause: `example.com` paused, `example.net` loads; early end | pass | `r011-pri-obs-blocked2`, `-obs-allowed`, `-obs-after` |
| `primary` | `proxy-capacity` during the pause (`MACOS-032`): 511 established, 89 answered 503, 0 closed without an answer, 503 while full, 200 after release | pass | `r011-pri-proxy-capacity` |
| `primary` | schedule starts with the window closed, ends after the guest clock moved past its end, no password dialog; History reads | pass | `r011-pri-schedule`, `-sched-blocked`, `-sched-ended`, `-history` |
| `ventura`, Intel DMG | Gatekeeper, "This version is for Intel Macs", nothing left after Quit | pass | `r011-ven-install`, `-notice`, `-quit` |
| `ventura`, 9701 | setup, blocking pause with early end, scheduled start with the window closed | pass | `r011-ven-cand-install`, `-cand-onboard`, `-obs-blocked`, `-obs-after`, `-sched-blocked` |
| Linux, arm64 `.deb` | upgrade from 1.6.0 keeping two sets, a website each, and a schedule; service active; History | pass | `r011-lin-upgrade-install`, `-upgrade-schedules`, `r011-lin-history` |
| Linux | pause: four `/etc/hosts` lines for `example.com`, Calculator ended; after End early the file equals the copy taken before, status `ok - -` | pass | `r011-lin-pause`, `-observe-blocked`, `-observe-allowed` |
| Android emulator, signed APK | upgrade from the 1.6.0 APK keeping the sets and the schedule; History; About "Version 1.7.0" (`ANDROID-004`) | pass | `r011-and-upg-launch`, `-upg-schedules`, `r011-and-about` |
| Android emulator | pause: `example.com` answers 127.0.0.1, Clock covered, "Restrictions active."; early end releases both | pass | `r011-and-obs-site-blocked`, `-obs-app-blocked`, `-pause-session`, `-obs-after-end` |
| Android emulator | upgrade from 1.6.1 (1060103) with a folder workspace it created: still linked and syncing, website kept, About 1.7.0 | pass; the link file is unreadable on a release build, so proven on screen | `r011-and-161-folder-link2`, `-161-upg-session`, `-161-upg-folder`, `-161-upg-about` |
| Galaxy XCover7, signed APK | onboarding, pause blocking a website and the Samsung Clock, early end releases both; Posato removed afterwards | pass | `r011-and-galaxy-onboard`, `-obs-blocked`, `-ended`, `-obs-allowed` |
| Windows, arm64 MSI | upgrade from 1.6.0: one Posato 1.7.0 in Installed apps, `PosatoHelper` running the 1.7.0 binary, sets, websites, and schedule kept; History | pass | `r011-win-upgrade-install`, `-upgrade-check`, `-upgrade-schedules`, `r011-win-history` |
| Windows | pause: `example.org` blocked, `example.net` allowed; End early releases | pass | `r011-win-upgrade-pause2`, `-blocked2`, `-after2` |
| Test iPhone | History: 2026-12-05 becomes **Ran as planned** across a real midnight, on a development build of `e15cc7f6` (schedule 23:04-23:19, blocked with Posato closed, allowed after, `none` before midnight, `kept` after); run directories deleted with that run's worktree, cited as reported | pass | `20261205-230425-29d8`, `20261205-231922-438d`, `20261205-231941-aa05`, `20261206-000544-ba15` |
| `primary`, development build of R | the golden's expired iCloud account renewed without help; iCloud link with the iPhone; the pause-set scenarios on the Mac (11 and 187 steps) | pass | `r011-ios-golden-renew`, `-golden-renew3`, `r011-ios-mac-icloud-link`, `r011-ios-mac-pause-sets-notice-desktop`, `r011-ios-mac-pause-sets-desktop` |
| Test iPhone, development build of R | install, onboarding with iCloud and Screen Time, a pause blocking and ending | pass | `r011-ios-install`, `-onboard`, `-core-pause`, `-core-blocked`, `-core-allowed` |
| Test iPhone | five pauses started on the Mac, received in 57-60 s after **Sync now**, each enforced with no **Retry** or notice and lifted 50-51 s after the Mac's End early | pass | `r011-ios-rx1` to `-rx5` |
| Test iPhone | End early on the Mac's schedule "Shared" running beside a manual pause started on the iPhone: "No session active", both websites load, no **Retry** | pass | `r011-ios-ee-*` |
| Test iPhone | a Mac pause ends while Posato is terminated; two launches show "The session ended at 02:19." with no **Retry** or notice | pass | `r011-ios-term-*` |
| Test iPhone | **Take a break** (`SCHEDULE-008`) answers at once (each step 0.1-1.5 s), allowed with Posato closed, End break blocks again; History opens | pass | `r011-ios-break-*`, `r011-ios-history` |
| `primary`, development build of R | an early end authored on the iPhone reached the Mac only at its next exchange (**Sync now**, menu open, or the 30-minute periodic exchange), the documented limit, not a defect | observed | `r011-ios-macsync-now2` |
| Folder: Windows to Android emulator | five pauses received in 40-62 s, "Restrictions active.", no **Retry**; released 40-47 s after Windows' End early | pass | `r011-fold-a1` to `-a5-*` |
| Folder: Android emulator to Windows | three pauses received in 22-56 s and enforced; released 36-42 s after End early | pass | `r011-fold-b1` to `-b3-*` |
| Folder: Android emulator | End early on Windows' schedule "Fold check" running beside a manual pause started on the phone ends both on every device; Windows shows it within 35 s | pass | `r011-fold-c-*` |
| Folder: Android emulator | a pause from Windows ends while Posato is force-stopped; two launches show "The session ended at 2:17 AM." with no **Retry** or notice | pass | `r011-fold-d-*` |
| Folder: Linux, fresh clone with the arm64 `.deb` | joins Android's workspace; a pause from Windows and one from Android each reach `/etc/hosts` (four lines) within 40 s and leave it identical to the copy taken before after End early | pass | `r011-lin2-install`, `-onboard`, `-win-start`, `-received`, `-blocked`, `-allowed`, `-and-start4`, `-received2`, `-blocked2`, `-allowed2` |
| Windows | uninstall: service, filters, and process absent | pass | `r011-win-uninstall`, `r011-win-uninst-service`, `-filters`, `-process` |

Evidence limits and setup notes: the iPhone History run's directories were
deleted with that run's worktree, so its lines are cited as reported. The
installed APK on the emulator hashed `7516d93e…` (`sha256sum` of the
package's `base.apk` through `adb shell`, after the folder checks) and the
guest's copy of the arm64 MSI hashed `dd5a8fa7…` before installation
(`Get-FileHash` in the guest, not kept in a run). `r011-fold-d-terminate`
names `androidApp-debug.apk` as `appPath`; that is the driver's default
path for `terminate`, not the installed package. Deviation from the plan:
Linux joined Android's workspace instead of creating it, and the five
received pauses on Android came from Windows instead of Linux; the brief's
row checks are met by the rows above. The Windows guest's time
zone was moved from UTC to Central European time to match the emulator
before the folder checks.

Driver gaps found (no product change): `flow folder join -t linux|windows
--path … --code …` typed the code into the **Folder path** field, so those
joins were typed step by step; `flow session -t android` times out when
**Start a session** is scrolled above the screen; Android's End early ids
differ between a scheduled pause (`action_end_early`, `action_end_pause`)
and a manual one (`action_end_session_early`,
`action_confirm_end_session`). They go to the backlog with the closeout
(`QUALITY-016` to `QUALITY-018`).

### Completed-change review

Independent review on 2026-12-06 (general-purpose agent, read-only):
changes-required, no Critical; approved on the re-check of `ecfbdf88`.
Every hash, `SHA256SUMS`, both feeds and their signatures (checked with
openssl against each DMG's `SUPublicEDKey`), DMG entitlements against
1.6.0, the IPA, the APK and AAB certificates, the absence of key material,
the MSI properties, and the tag rule held.

- Required, fixed: the GitHub release notes said Android 1.7 was available
  on Google Play at publication, while Play's review is still pending then.
  The published sentence reads "Posato 1.7 for Mac, Linux, and Windows is
  available now, and for Android as the APK below. On Google Play and the
  App Store, Posato 1.7 for Android and iPhone arrives once Google and
  Apple have reviewed it."
- Recommended, done: the History evidence limit and the installed-file
  hashes above; `play status` read back the internal track with 1070001
  in six languages; the clone holds neither signing password.
- Recommended, at closeout: delete the throwaway key.
- Optional, done: the link to the App Store Connect key in the output
  folder was removed. Optional, left: SmartScreen's "Run anyway" line is
  carried from 1.6 unobserved.

### Go

Given 2026-12-06 at 03:05 (`agent-delegated`, under the maintainer's
overnight mandate of 2026-12-05): every matrix line passed, the
completed-change review approved, no product defect was found, #249 was
the only open pull request in the repository and `babysit-pr` held nothing
for it, and `git diff --name-only R HEAD` listed only this record.
Publication falls on 6 December, so `PRIVACY.md` keeps its date.

### Publication (2026-12-06)

- `play listing` wrote the six listings; `play promote` moved 1070001 from
  the internal track to production, where `play status` read 1.7.0
  [1070001] `completed` with release notes in six languages.
- Squash merge `0af5c0e9aab8091d7694a866ded4ff4aa2dd4665` (#249);
  `git diff R main` listed only this record, and `LICENSE`, `NOTICE`, the
  third-party notices, and `Version.xcconfig` equal R. Annotated tag
  `v1.7.0` on `0af5c0e9`. The GitHub Release, drafted first with ten
  assets downloaded back and compared byte for byte with the verified
  ones, was published as latest at 02:05 UTC with the notes the review
  corrected.
- `releases/latest/download/appcast.xml` and `appcast-intel.xml` equal the
  verified feeds.
- The kept `primary` clone ran 1.6.0 with the helper, update consent, the
  set "Upgrade" with `example.com`, and a schedule that started on its own
  with the window closed (`r011-upd-install`, `-onboard`, `-set`,
  `-schedule2`, `-sched2-blocked`). In-app update on it, 1.6.0 to 1.7.0:
  Check for Updates offered 1.7.0, Install Update and Install and Relaunch, then
  `launch --adopt`; the bundle reads 1.7.0 (34), `update-consent` reports
  `answered: false` (the earlier answer kept), `example.com` and both
  schedules are kept, the helper stays enabled, and a pause started after
  the update blocks and its early end allows (`r011-upd-check`, `-ready`,
  `-adopt`, `-version`, `-pre-db`, `-after-db`, `-after-schedules`,
  `-pause`, `-pause-blocked`, `-pause-after`). On 1.7.0 the application
  picker opens its panel and a schedule then starts on its own with the
  window closed and ends the chosen Calculator (`r011-upd17-*`). The 1.6.0
  picker that seemed to hang during the clone's setup most likely showed
  the same panel outside the window-only capture.
- `store submit` sent iOS 1.7.0 (10) to App Review with automatic release
  after approval: `WAITING_FOR_REVIEW`.
- Public checks: `posato.app` names the 1.7.0 assets, and the limits page,
  the privacy policy (effective 6 December 2026), the Google Play and App
  Store pages, and the latest release answer; the README names Google Play
  and History.
- The `RELEASE-011` mirror item is Done. Issues #235 and #236, fixed in
  1.7.0, got release replies and are closed.

### Closeout (2026-12-06)

- **Decision** (`user-confirmed`, 2026-12-06 morning): 1.7.0 counts as
  released on publication; the closeout does not wait for App Review or
  Google Play review. Store states when this record was written (08:10
  UTC): `store status` reports iOS 1.7.0 (10) `WAITING_FOR_REVIEW` with
  `AFTER_APPROVAL`, so Apple releases it on approval; `play status` reports
  production 1.7.0 [1070001] `completed`, while Play Console showed its
  review pending at 02:40 UTC (the Publishing API does not report review
  progress). A rejection on either store is handled as a new pull request
  under the brief's rollback per channel.
- The `1.7.0` milestone has no open issues and is closed.
- The never-published Intel verification candidate 9701 and the folder of
  candidates, logs, and clean clones outside the checkout are deleted
  (every published asset is on GitHub Releases), with the four clean
  clones' disk claims released. The throwaway key's Keychain account
  `posato-test-release-011` holds no item: the stopped candidate feed task
  never stored one.
- Every run this record cites was copied out before its worktree and clean
  clone were deleted, including `r011-win-msi-build` from the Windows
  clean clone.

### Follow-ups

Backlog rows from the driver gaps above and one met during the update
(roadmap revision 49): `QUALITY-016` (`flow folder join` on Linux and
Windows types the code into **Folder path**), `QUALITY-017` (`flow session
-t android` with **Start a session** scrolled off screen), `QUALITY-018`
(Android End early ids differ between a scheduled and a manual pause), and
`QUALITY-019` (`--process PosatoMacOSHelper` steps refuse on a release
build, where two helper processes run).
