# Execution: `RELEASE-013`

- **Brief:** [Verify and publish Posato 1.9.0](../specifications/release-013-release-1-9.md)
- **Status:** `done`
- **Review tier:** `high-risk`
- **Implementer:** Claude, under the maintainer's release mandate
- **Reviewer:** independent agents (plan and completed change)
- **Branch:** `release-013-release-1-9`
- **Updated:** 2026-12-17

## Plan

Revision 3, after the plan review and its re-check. `releasing.md` steps 1 to 8 with the brief's differences:

1. **Open:** brief, this record, draft pull request with milestone `1.9.0`,
   the mirror item In Progress; the plan review before any candidate.
2. **R:** `MARKETING_VERSION = 1.9.0`, Android `versionName` 1.9.0, and
   `docs/releases/1.9.0-appcast-notes.txt` from the `DOCS-010` head
   (`4f511508`); tags fetched; `./gradlew quality iosSwiftTest` in a clean
   clone of R (`verifyCheckpointReleaseGate` included).
3. **Candidates** from one clean clone of R, claimed in `machine-ledger`,
   with `HEAD` equal to R and an empty `git status --porcelain` recorded
   before each build: arm64 and x86-64 feeds (build 36, above 35 and the
   `MACOS-011` release-key test candidates); iOS build 12 (archive,
   export, inspect with `aps-environment` `production`, validate, upload);
   Android digit 1 (APK and AAB signed and checked); the Intel
   verification candidate (candidate channel, Rosetta switch, throwaway
   key, loopback feed). Each output is copied out and hashed before the
   next build. Both `.deb` files and the x64 MSI from workflow dispatches
   on R; the arm64 MSI in the Windows guest from a clean clone of R, its
   MSI properties (version, UpgradeCode, a new ProductCode) read in the
   guest. Host checks of both DMGs (no Rosetta switch, no verification
   seam); `store prepare` for six locales from the `DOCS-010` head with
   What's New, description, keywords, links, and screenshots, rerun to
   `unchanged`; `play upload --track internal` with the notes and map.
4. **CloudKit schema** (`SYNC-017` D1 and D2): the expected schema is the
   Production export plus `PosatoPauseStartedV1` and `PosatoPauseEndedV1`,
   each with the one field `n BYTES` and no index. An index-free import
   into Development (no reset), re-exported and diffed; the iCloud line
   proves the notice on it. No `reset-schema` from then on; if one runs,
   the import and the diff are redone. Right before the deploy Development
   is exported again and must equal the expected schema (no new type or
   field from checkpoints or daily limits). The maintainer deploys in the
   Console after confirming that its preview matches, and in the same
   message reads the App Privacy answers in App Store Connect against the
   push token (the public label reads "Data Not Collected"). A Production
   export then equals the expected schema. The deploy, that export, and
   the App Privacy reading are recorded here before `store submit`. If the
   export before the deploy differs, the index-free import runs again
   (reset and import only as the last resort), then the diff and the
   notice check are redone.
5. **Matrix**, at most two guests, never a Linux and a macOS clone
   together, run ids per line:
   - `primary`, arm64 DMG: Gatekeeper, `vm onboard`, update consent,
     `flow whats-new --expect absent`; Safari chosen through `--process
     PosatoMacOSHelper` (`QUALITY-019`); a manual pause with `observe`
     (the subdomain list of `websites.md`, `TARGETS-014`); `proxy-gap
     --expect no-gap` while the set changes (`MACOS-025`); a schedule that
     starts and ends with the window closed (clock moved); the daily-limit
     scenarios with **Close now** (`TARGETS-015`);
     `website-row-menu-desktop.json` (`DESIGN-007`); `faq.json` and the
     "?" address (`HELP-003`); History.
   - `primary`, replacement: 1.8.0 set up (helper, two sets, Safari, a
     schedule, consent), `vm install --replace` with the 1.9.0 DMG, the
     update-consent alert checked, `flow whats-new --expect shown`, then
     after a relaunch `--expect absent`; database 23 to 25, data, schedule,
     and helper kept; a pause blocks. This clone then joins the folder
     workspace (below) before the `primary` line is used again.
   - `ventura`: Intel DMG Gatekeeper, the Intel notice, nothing after Quit;
     the verification candidate: setup, a blocking pause, a scheduled start.
   - Test iPhone (in the iCloud line): a Debug build of `v1.8.0` with state,
     the Debug build of R installed over it, `flow whats-new --expect shown`
     then `absent`, data kept; then `daily-limit-session-ios.json`,
     `website-row-menu-ios.json`, `website-rule-sheet-ios.json`,
     `faq-ios.json`, the core flow.
   - iCloud, Development builds of R (`--verification-seams` Mac, Debug
     iPhone) and of `v1.8.0` (an iPhone Debug build and a seams package
     built in a detached tag worktree, staged with `ditto`, then `vm sync`),
     the test iPhone and one `primary` clone at a time. Zone `stats` only
     on local-only clones; on linked clones `db query` of
     `sync_checkpoint_writing` and `sync_replica_checkpoint`. Daily-limit
     rule: no limit or window exists in a workspace while a 1.8.0 device
     is in it, because a 1.8 device stops syncing on one.
     1. W1, the Mac writes: clone M1 (R) `stats`, links;
        `pause-sets-notice-desktop.json`, `pause-sets-desktop.json`; set
        `Base`; M1 imports 150 domains and writes by version alone
        (attempt day and horizon); a fresh `v1.8.0` iPhone with a local
        schedule joins from it (`merged=true`) and authors a set.
     2. R installed over that iPhone (the upgrade above), then `SYNC-027`
        latency both ways; `SYNC-028` per `sync.md`: notifications allowed,
        **Pause notices** on, `Posato pause notices registered` in the log,
        then a pause started and ended early on M1 with Posato in the
        background and again with it terminated, each read from the `apsd`
        and SpringBoard lines; `TARGETS-015`: a limit set on the Mac, a
        window opened on one device shows on the other. Removal on both,
        M1 destroyed, `delete-zone`, and `nextLinkNotBefore` awaited.
     3. W2, the iPhone writes, in this order so that every clone receives
        the iPhone's key: the iPhone (R, fresh, `flow whats-new --expect
        absent`) establishes W2; a fresh clone M2 (`v1.8.0` seams) links
        on that key and imports 150 domains (gate closed), then is
        destroyed with `--keep-workspace` (as in 1.8, the only way to give
        the next clone the same workspace); the iPhone receives, authors a
        set (never a limit), and logs `WRITTEN`; a fresh M3 (`v1.8.0`)
        links and joins from it (one merged checkpoint row). Stop
        condition: if a clone still waits for the key, the `sync.md`
        recovery is used and the order used is recorded. Removal on both,
        `stats` on a local-only clone, `delete-zone`.
     The iPhone's daily-limit scenario runs in W1 step 2, after the
     upgrade, never while a 1.8.0 device is linked.
   - Linux clone, arm64 `.deb`: an upgrade from 1.8.0 with two sets and a
     schedule (one `posato 1.9.0`, data kept, `systemctl cat posato-helper`
     shows the `ExecStopPost=` that removes the resolver drop-in), `flow
     whats-new --expect shown`; onboarding of a fresh install with `flow
     whats-new --expect absent`; a pause: four `# posato` lines per website
     in `/etc/hosts`, `linux check routing --expect present` with a
     subdomain, the chosen application ended; a killed helper fails open;
     **End session early**: `--expect absent` and `/etc/hosts` equal to the
     copy taken before; `faq.json`; it creates the folder workspace.
   - Android emulator `posato-android` (booted with `-no-snapshot-load`;
     the Galaxy only if `machine-ledger` shows it free, otherwise recorded),
     signed APK: an upgrade from the 1.8.0 APK with state, `flow whats-new
     --expect shown`; About 1.9.0; a pause answering `127.0.0.1` for a
     website and a subdomain and covering Clock, released after the end;
     the daily limit; joins the folder.
   - Windows clone: the 1.8.0 arm64 MSI with state upgraded in place by
     the 1.9.0 arm64 MSI (one Posato, the service on the new binary, data
     kept), `flow whats-new --expect shown`; a pause with `windows check
     routing --expect present` and `filters --expect present`, a killed
     service fails open, absent after an early end; it joins the folder;
     uninstall leaves nothing.
   - Folder sync between the release builds (`/sdcard/PosatoSync` and the
     relay hub cleared first): a pause and a daily-limit
     window from one device reach the others and are enforced there
     (allowed in the window, blocked after); the replaced Mac joins with a
     code from the phone.
   - Before publication: a fresh `primary` clone with 1.8.0 set up and a
     schedule shown to start on its own, kept for step 7.
6. Completed-change review, then the go (`agent-delegated`); open pull
   requests and the `babysit-pr` queue checked; `DOCS-010` gets only the
   dates (six privacy policies, six blog posts), its appcast notes still
   equal R's, `docs/store` diffed against `4f511508` (a change reruns
   `store prepare`); `gh pr checks --watch` before each merge; `DOCS-010`
   first, then this pull request; the tag rule; Play listing and promote;
   the GitHub Release with ten assets compared byte for byte; both public
   feeds; the in-app update 1.8.0 to 1.9.0 with What's new once; `store
   submit` after the Console deploy; public checks (site, help, blog,
   limits, privacy); the mirror and the milestone.
7. The closeout follows at once in a separate pull request.

## Plan review

- **Verdict:** `changes-required` on revision 1 (no Critical); every
  Required finding folded into revision 2: the expected schema, a
  re-export right before the deploy, no `reset-schema`, and a Production
  export after it; the App Privacy answers read by the maintainer before
  `store submit`; the Linux `/etc/hosts` checks kept beside the resolver;
  the key stop condition and the daily-limit rule for 1.8.0 devices;
  `store prepare` with descriptions and screenshots; `SYNC-028` in the
  background and terminated with the recipe's preconditions. Recommended
  accepted: `stats` only on local-only clones, `delete-zone` between the
  workspaces, the replaced Mac's folder join, the consent alert, the
  step 6 checks, the rollback note, the fail-open checks, the emulator
  boot, the stop hook. Optional accepted: What's new absent on fresh Linux
  and on the fresh R iPhone.
- **Re-check:** `changes-required` on revision 2: W2 had a clone create
  the key that a later clone needs; revision 3 lets the iPhone establish
  W2. Recommended accepted: the App Privacy reading recorded before
  `store submit`, the redo when the pre-deploy export differs, where the
  iPhone's daily-limit scenario runs, the folder cleanup.
- **Second re-check:** `approved` on revision 3 (`3cfdf128`), no
  Critical or Required. Optional accepted: the iPhone's `WRITTEN` line is
  read before the next clone links in W2.

## Decisions

- `user-confirmed` 2026-12-17: the release mandate in the brief.
- `agent-delegated`: the Intel verification candidate is built in the
  shared clean clone of R, after the release outputs are copied out, as in
  1.8, instead of a second clone (disk).
- `agent-delegated`: the clean clone of R and the Windows clone that
  built the arm64 MSI were deleted once their outputs were copied out,
  when a guest command refused with `DISK_SPACE_LOW`; no
  protected item, VM image, or other project was touched.
- `agent-delegated`: "a 1.8.0 device joins from a 1.9 checkpoint" is not
  reachable under the accepted design. A 1.9 writer seals every
  checkpoint with the highest kind it understands (25), and a 1.8 reader
  passes over a checkpoint above its own (22); the `TARGETS-015`
  amendment of ADR 0006 accepts this ("A 1.8 replica passes over a
  checkpoint whose highest understood kind is 25"). So it is not a
  product defect under the mandate. The leg is replaced by two checks: a
  fresh 1.8.0 device joins a workspace that holds a 1.9 checkpoint by
  reading the changes, with all data and no attention state, and a fresh
  1.9.0 device joins from it (`merged=true`). In W2 the last clone is
  therefore a 1.9.0 seams clone. The roadmap rows that promise the 1.8.0
  join are corrected at the closeout, and whether a checkpoint should
  claim only the kinds it holds is a backlog question for the
  maintainer.
- `agent-delegated`: `vm install --replace` opens the replaced
  application once and quits it, and that first open recorded What's new
  as seen. The post-migration state (no `local_whats_new` row) was
  restored with the application quit, and the next launch showed the
  sheet; the in-app update of step 6 shows it on the real path.
- `agent-delegated`: the 1.8.0 states on Android, Windows, and Linux were
  set up with the `v1.8.0` driver, whose flows match that interface;
  Android's access was granted with `appops` when `flow onboard` could
  not grant it on the API 37 image.
- `agent-delegated`: in the folder chain Android created the workspace
  and the replaced Mac, Windows, and Linux each joined it with a code
  from Android, as in 1.8.
- `agent-delegated`: on macOS 13 the schedule used the default set,
  because `flow schedule --set` cannot pick a set there.
- `agent-delegated`: Linux's Calculator was ticked with guest input
  (`xdotool`), because the Swing chooser leaves Posato unreadable on
  AT-SPI, as in 1.8. The first Linux line, an upgrade, closed the chooser
  without a choice, so a second clone with the release `.deb` proved the
  application line.
- `agent-delegated`: in W2 the 1.8.0 Mac linked by taps (the iCloud row,
  **Sync with iCloud**) and imported with the `v1.8.0` driver, because the
  R driver's flows do not match the 1.8 interface. The iPhone wrote W2's
  checkpoint from the 1.8.0 Mac's 110 accepted changes before any other
  change was authored, so no extra set was authored there.
- `agent-delegated`: the Android upgrade, daily-limit, and folder lines
  ran on the `posato-android` emulator, where the folder relay and the
  1.8.0 state were set up; the completed-change review found that no
  fresh setup of the signed APK had run, so that line ran on the wired
  test phone, which `machine-ledger` showed free, and its debug build was
  replaced and Posato removed afterwards.
- `agent-delegated`: the kept 1.8.0 clone's schedule started two minutes
  after it was saved, so the guest clock was not moved for its start.

### Completed-change review

Independent review on 2026-12-17 (general-purpose agent, read-only):
`changes-required`, no Critical. R, every published asset and its hash,
both feeds and their EdDSA signatures against the unchanged
`SUPublicEDKey`, the Developer ID signatures, notarization, and
entitlements against 1.8.0, the APK certificate, the IPA, the `.deb`
fields, and the Production schema held. Required, fixed: the Windows
subdomain block proved on a fresh clone with the release MSI, the signed
APK's fresh setup on the wired test phone, and the run ids of the two
pause-set scenarios in W1. Recommended, done: the Intel no-trace run id,
the W1 cleanup row stated as it happened, host clock times and a host
figure removed. Recommended, for the closeout: `releasing.md` and the
brief's `SYNC-030` text still promise that a 1.8.0 device joins from a
1.9 checkpoint; the closeout corrects them with the roadmap rows.
Re-check on `8d2c4f8f`: `approved`, no Critical or Required. Optional,
declined: naming the installed MSI's version in the Windows subdomain
row, since that clone was created for it and the evidence names the file.

### Go

Given 2026-12-17 (`agent-delegated`, under the release mandate of
2026-12-17): every matrix line passed, the completed-change review
approved, no product defect was found, milestone `1.9.0` has no open
issue, #307 (`DOCS-010`) and this pull request are the only open pull
requests, the Production schema and the App Privacy reading are in place,
and the kept 1.8.0 `primary` clone proved a schedule starting on its own.
Publication falls on 17 December, so the six privacy policies and the
six blog posts carry that date on #307.

### Publication (2026-12-17)

- #307 (`DOCS-010`), rebased onto `main` and dated (the six privacy
  policies effective 17 December 2026, the six blog posts dated
  2026-12-17), was squash-merged as `626a3de6` after its checks; this
  pull request was squash-merged as
  `e811ff8144aacdc41653bec6a5a0937757a1c567` (#311) after its checks.
  `git diff --name-only R e811ff81` lists only allowed paths, and
  `LICENSE`, `NOTICE`, the third-party notices, and `Version.xcconfig`
  equal R. Annotated tag `v1.9.0` on `e811ff81`.
- `play listing` wrote the six listings; `play promote` moved 1090001 from
  the internal track to production, where `play status` read 1.9.0
  [1090001] `completed` with release notes in six languages.
- The GitHub Release, drafted first with the ten assets (`SHA256SUMS` over
  the other nine) downloaded back and compared byte for byte with the
  verified ones, was published as latest with the `DOCS-010` notes (the
  MSI line reads "The MSI packages are not signed yet.").
  `releases/latest/download/appcast.xml` and `appcast-intel.xml` equal
  the verified feeds.
- In-app update on the kept `primary` clone, 1.8.0 (35) to 1.9.0 (36):
  **Check for Updates…**, **Install Update**, **Install and Relaunch**,
  then `launch --adopt`; the bundle reads 1.9.0 (36), What's new shown
  once (daily limit, subdomains), `update-consent` reports `answered:
  false`, database version 25, "Upgrade" with both websites, the schedule,
  Safari, and the enabled helper kept; a pause on "Upgrade" blocks both
  websites and its early end allows, and a default-set pause ends Safari
  (runs `20261217-171233-70d7` to `-171508-496f`).
- `store submit` sent iOS 1.9.0 (12) to App Review with automatic release
  after approval: `WAITING_FOR_REVIEW`.
- `posato.app`: Cloudflare Pages skipped the production build of
  `e811ff81`, because the merge changed no path the project watches, while
  the site reads the current release from `Version.xcconfig`; the site
  kept 1.8 and the 1.9 blog post answered 404. A production deployment of
  `main` created through the Cloudflare API built `e811ff81`. After it the
  site names the 1.9.0 files, the six 1.9 blog posts, the guides, the
  limits page, and the privacy policy (effective 17 December 2026) answer
  200, as do the App Store and Google Play pages.
- The `RELEASE-013` and `DOCS-010` mirror items are Done, and milestone
  `1.9.0` (no open issues) is closed.

### Closeout (2026-12-17)

Closed at once after publication, under the mandate; App Review and
Google's review were still running. This closeout corrects the texts that
promised a 1.8.0 device joining from a 1.9 checkpoint (`releasing.md`
step 2 and the `SYNC-030` roadmap rows; the brief keeps its original
wording as history), and adds the Pages build note to `releasing.md`
step 8. `open` for the maintainer: whether a checkpoint should claim only
the kinds it holds, so that a 1.8 replica could merge one; and backlog rows
for the driver gaps above. The Intel verification candidate, the release
outputs outside the checkout, and the throwaway update key are deleted
after this record merges.

### App Review rejection (2026-12-19)

App Review rejected iOS 1.9.0 (12) under guideline 5.1.1(iv): the
onboarding Screen Time step led to the request with **Allow Screen Time
access** and let the person delay it with **Not now**. The same step had
passed review from 1.5.0 to 1.8.0 (`observed`, tags). Fix (`user-confirmed`,
2026-12-19): on iPhone and iPad the step's one action is **Continue**,
which always opens the system request and moves on after it answers; the
Schedules Screen Time card asks with **Continue** too (`DESIGN.md`). Other
platforms are unchanged, so iOS alone ships it, as 1.9.0 build 13 from the
fix's merge commit. Clearing condition: App Review approves build 13.

## Result

- **R** = `49764846e43122e453a12c7048884ec91023797b`: `Version.xcconfig`
  and `androidApp/build.gradle.kts` at 1.9.0, and
  `docs/releases/1.9.0-appcast-notes.txt` byte-equal to `DOCS-010` at
  `4f511508`. `./gradlew quality iosSwiftTest` in a clean clone of R
  passed (268 Swift tests, 7 skipped, 0 failures), with
  `verifyCheckpointReleaseGate`.
- **Provenance:** one clean clone of R built, in turn, both macOS feeds,
  the iOS archive, the Android outputs, the Intel verification candidate,
  and the arm64 MSI's inputs; before each build `HEAD` was R and
  `git status --porcelain` was empty. It was deleted after its outputs
  were copied out.
- **macOS, build 36** (both published feeds held 35), G2 Developer ID
  `AE452250…D651`:
  - `Posato-1.9.0.dmg` `19cd8f78044ab3a5958f3a91bf82c5a6a152a124feb7170797ab291a04168343`,
    `appcast.xml` `a3edce364b7871ca45716b1be197772d1fcff014fb4081c4e835a598472e03da`;
  - `Posato-1.9.0-intel.dmg` `5daf5f608a39a7190a90c0ab6ab90a673d33922049c78b15f1c42f52869cd7e2`,
    `appcast-intel.xml` `b39439816dda416c234fa6264d6083db2f114d284cd7b283b747fb394c8082e3`;
  - one `SHA256SUMS` for the nine files, checked with `shasum -a 256 -c`;
  - host checks of both: 38 Mach-O files each, all of the DMG's
    architecture; 1.9.0 (36); the feed URL per architecture and one
    `SUPublicEDKey`, equal to 1.8.0's; minimum macOS 13.0; neither
    `PosatoAllowsRosetta` nor `PosatoVerificationSeams`; Temurin
    21.0.12.1; entitlements `automation.apple-events` and `cs.allow-jit`,
    as in 1.8; strict deep `codesign`, `stapler validate`, `spctl`
    (Notarized Developer ID); one item per feed at 36, minimum 13.0, arm64
    only in `appcast.xml`, enclosures under `v1.9.0` with their lengths.
- **Intel verification candidate 9901** (never published): candidate
  channel, loopback feed, Rosetta switch, a throwaway Ed25519 public key
  whose private half was never stored:
  `Posato-1.9.0-9901-intel-test.dmg`
  `a72cbe544850e573b4608e4a03b3d526f999b0263f08b7975e791a8900d42adc`,
  notarized and stapled.
- **iOS 1.9.0 (12):** both bundles signed by Apple Distribution; the app
  carries `aps-environment` production, the Production CloudKit
  container, the keychain group, Family Controls, and the app group, the
  extension Family Controls and the app group, `get-task-allow` false,
  privacy manifests in both; validated, uploaded, `VALID`. IPA
  `f2a1b3cebe4034658108551cde67f000a6b77d27e567cff2349bb459511114f8`.
- **Store:** `store prepare` for the six locales from `DOCS-010`
  (`4f511508`) created 1.9.0 with build 12 and `after-approval`, and wrote
  What's New, the description, and both screenshot sets (keywords
  unchanged); a rerun changed nothing; `store status` reads
  `PREPARE_FOR_SUBMISSION` and `localizationsComplete: true`.
- **Android, digit 1** (`versionCode` 1090001):
  - `Posato-1.9.0.apk` `5db53500286c71c92a1524874e9140507f50b1995b8216d3b78e54268c6fd0b2`,
    v2 and v3 signatures, certificate `9d9c67f8…d5b1` as before,
    `versionName` 1.9.0, no `testOnly` or `debuggable`;
  - `Posato-1.9.0-1.aab` `5dd84bce5e4890e30dcebb27cc4b0f03751ac24fc42985ff8762b7992b241861`,
    "jar verified", upload certificate `03:E0:BD:…:9A:C0`; R8 map
    `fcff2e67c806c3b5fec684fd5bbe9c277ba9dd224a93880569122bae7eb02286`;
  - neither password in the clone, `~/.gradle`, or the build logs;
  - `play upload --track internal` with the six `DOCS-010` notes: Play
    read 1090001.
- **Linux:** `Linux packages` run 50043321571 on R; both `.commit` files
  equal R and both `.sha256` check: `posato_1.9.0_arm64.deb`
  `d26a3119889b2af58f84b3212f573b8e890cceb84f77cfe78ea03f8fe3cb1184`,
  `posato_1.9.0_amd64.deb`
  `1eb5049e90a54226c0b7337ed33690d3e56509675a3e6efb3cf76d1ec51c6d8c`.
- **Windows:** x64 from `Windows package` run 50043327857 on R (`.commit`
  equal to R, `.sha256` checks; both files end lines with CRLF):
  `Posato-1.9.0-x64.msi`
  `18fdcb435d839f960e6f81e8b9731cbc72accd6f6a70b923cc0d99415764e74d`.
  arm64 built by `posato-control build -t windows` from the clean clone
  of R (runs `20261217-133114-9170`, `-133146-25b3`):
  `Posato-1.9.0-arm64.msi`
  `471e70ae04507238094926b17ec2ae3930b5105de87f6ed19b80219d419009e7`.
  Installed in the guest: `ProductVersion` 1.9.0, `UpgradeCode`
  `{5BBD64CA-6B87-429A-90A8-0F4FA147E299}` (as 1.8.0), `ProductCode`
  `{6B9957A4-BB59-3520-A6FE-3997D142D2F1}` (1.8.0's arm64 was
  `{391B25A0-2E5B-3F9F-9CB5-3D0B651C7BD4}`).
- **CloudKit:** the expected schema (Production plus
  `PosatoPauseStartedV1` and `PosatoPauseEndedV1`, field `n BYTES`, no
  index) was imported into Development with `--validate` and no reset;
  the re-export right before the deploy equalled it. The maintainer
  deployed it to Production (two record types created, the
  three roles modified, no index), and the Production export afterwards
  equals the expected schema.
- **App Privacy** (`user-confirmed` 2026-12-17, relayed by the
  coordinator): after the deploy the maintainer read App Store Connect: "Data Not
  Collected", privacy policy `https://posato.app/privacy/`. Both
  prerequisites of `store submit` (the Production deploy and this
  reading) were met before it.

### Verification matrix (2026-12-17)

Runs are `20261217-` prefixed; Mac clones ran in Tart, the iPhone is the
test iPhone, Android the `posato-android` emulator except the row that
names the wired test phone.

| Target | Check | Result | Runs |
| --- | --- | --- | --- |
| `primary`, arm64 DMG | `vm install` (Notarized Developer ID, 1.9.0 (36)); `vm onboard` with schedule consent; update consent allowed; What's new absent after setup | pass | `124004-ba4d`, `124101-3f0d`, `124149-e3dd`, `124317-890b`, `124319-3c69` |
| `primary` (`QUALITY-019`, `TARGETS-014`) | Safari chosen through the helper's picker; a set holding `badssl.com`, `foo.example.com`, and `ample.com`: six subdomain addresses answered by the pause page and Safari ended; `example.com` and `www.example.com` load | pass | `124422-4a8a` to `124443-f727`, `124534-2c88`, `124540-129b`, `124554-1b8d` |
| `primary` (`MACOS-025`) | a website added to the running pause: 946 samples of a paused site during the change, none loaded | pass | `124755-f1ee`, `124819-e93a` |
| `primary` (`TARGETS-015`, `HELP-003`, `DESIGN-007`) | End early; a daily limit of 30 minutes: a 5-minute window and **Close now** (`daily-limit-session-desktop.json`, `daily-limit-close-desktop.json`); "?" opens the Mac guide on `posato.app`; row menu; FAQ with the menu bar note | pass | `125101-380a` to `125111-8af3`, `125202-25bc`, `125211-c915`, `125229-eb09`, `125240-2b86`, `125353-33c4`, `125405-a74a` |
| `primary` | schedule with the window closed: blocked at its start, Safari ended, no dialog; guest clock moved past its end, allowed; History opens | pass | `125431-d322`, `130023-141c`, `130033-d999`, `130038-aaaa`, `130109-3393`, `130129-429c` |
| `primary`, replacement | 1.8.0 DMG set up (helper, Safari, "Base" and "Evening", schedule "Night", consent); `vm install --replace` with the 1.9.0 DMG; no consent alert again (the 1.8.0 choice kept); What's new shown (daily limit, subdomains) after the first-open fix in Decisions, then absent; database 23 to 25, sets, schedule, helper, and Safari kept; a pause blocks, Safari ended in a default-set pause | pass | `143044-8fb8`, `143133-db74`, `143617-be9b`, `144033-99eb`, `144045-2eab`, `144050-4e0e` to `144057-81ce`, `144118-7cec`, `144202-b346` |
| `ventura`, Intel DMG | Gatekeeper accepts; "This version is for Intel Macs" with **Quit** and **Download**; after **Quit** no process, launchd job, or property list | pass | `131556-5899`, `131707-1392`, `131717-0892` |
| `ventura`, candidate 9901 | setup; a pause blocks `example.com`, End early releases it; a schedule starts with the window closed and blocks, no dialog | pass | `131850-30c2`, `131924-f107`, `132141-276a`, `132155-77d3`, `132524-20f7`, `132526-338f` |
| iCloud W1, `SYNC-030` (Mac writes) | M1 (seams R) links an empty zone; `pause-sets-notice-desktop.json` then `pause-sets-desktop.json`; imports 150 websites; after the uploads `sync_checkpoint_writing` holds today's day and a horizon, no switch | pass | `134142-71e4`, `135205-aad2`, `135242-628e`, `135251-a021`, `135410-5742`, `135705-a80e` |
| iCloud W1, 1.8.0 iPhone | a fresh `v1.8.0` debug build joins: `GATED allowed=false ... accepted=188 merged=false` (passes over the 1.9 checkpoint, see Decisions), all sets, no attention state; authors "w1-a" and schedule "Night", which reach M1 | pass | `135805-0b37`, `135810-5b5e`, `140413-da17`, `140426-48a5`, `140440-0437`, `140511-3820` |
| iCloud W1, upgrade | R's debug build installed over it: What's new shown (daily limit, pause notices), then absent; data kept | pass | `141149-275b`, `141158-e3e0`, `141226-34f1`, `141238-bc8e` |
| iPhone (`TARGETS-015`, `DESIGN-007`, `DESIGN-008`, `HELP-003`) | `daily-limit-session-ios.json`; the window shows on M1 ("open until 2:20 PM, 10 minutes left today"); `website-row-menu-ios.json`, `website-rule-sheet-ios.json` (rerun from Session after the previous scenario left a set open), `faq-ios.json`; a pause shows "Website Not Allowed", End early loads it | pass | `141546-08ff`, `141621-6996`, `141820-6365`, `142004-e898`, `141935-a81d`, `142216-f345`, `142246-8e07` |
| iCloud W1, `SYNC-027` | iPhone to Mac 3 s or less, Mac to iPhone 4 s or less, from the sender's flow returning | pass | `141705-7472`, `141752-5c36` |
| iCloud W1, `SYNC-028` | "Posato pause notices registered"; with Posato suspended a pause from M1, and with it terminated an End early from M1, each reach `apsd` (priority 10) and SpringBoard saves the notice with `shouldPresentAlert: YES` | pass | `142302-1c5f`, `142318-a2f7`, `142353-c39e` |
| iCloud W1, `SYNC-029`/`SYNC-030` join | the iPhone reset and joined fresh on R: `merged=true`, 31 accepted after the checkpoint, every set equal to M1's | pass | `142500-9fb3`, `142506-3093`, `142603-eafb`, `142619-74ca` |
| iCloud W1 cleanup | the iPhone's removal: the driver exited without a result, but the row read "The workspace is removed from this device"; M1 already read "not linked"; `stats` 219 changes, 0 live, so both had left; `delete-zone` | pass | `142659-2bb6`, `142839-cde2`, `142916-359a`, `142923-4b88` |
| Android, signed APK | 1.8.0 set up ("Base", "Evening", "Night"), `adb install -r`: 1090001, installed `base.apk` equal to the signed APK, What's new shown then absent, data kept; Clock chosen; a pause answers `example.com` and `m.example.com` with 127.0.0.1 and covers Clock; after End early Clock opens and `example.com` loads (after the known emulator delay) | pass | `144833-7a2a`, `145158-486c`, `145214-9700`, `145233-f55f`, `145420-d9a4`, `145505-af63`, `145556-bc95`, `145614-0e4b` |
| Android, signed APK, wired test phone | the signed APK over a debug build (`install --package --grants settings`): `versionCode` 1090001, not debuggable; onboarding as a person meets it, access allowed without `appops`; What's new absent; a pause answers `example.com` and `m.example.com`, `example.org` loads; after End early `example.com` loads; Posato removed afterwards | pass | `163343-f40c`, `163352-cec7`, `163533-15e7`, `163542-dd41`, `163621-bb1f`, `163621-b227`, `163632-b36d`, `163640-7c0c` |
| Android (`TARGETS-015`) | a 15-minute limit: "15 minutes left today", a 5-minute window "open until 3:03 PM, 10 minutes left today", the rest of the set blocked | pass | `145818-04cb`, `145823-e1ba`, `145830-5fec` |
| Folder: replaced `primary` and Android | Android created the workspace, the Mac joined with its code; Android's pause enforced on the Mac; a window opened on Android after the link reached the Mac in 18 s, allowed there during it and paused again at its end; Android's End early released the Mac in 14 s | pass | `145842-32fb`, `150213-7096`, `150231-567c`, `150245-2610`, `150354-8dd9`, `150838-4c5e`, `150856-d01a` |
| Windows, arm64 MSI | 1.8.0 MSI set up, upgraded in place: one Posato 1.9.0, service running from the new binary, What's new shown then absent, database 25, data kept; a pause: blocked, routing and filters present; a killed service leaves `example.org` reachable (fail-open) until it restarts within 9 s; End early: allowed, routing and filters absent | pass | `150545-8530`, `152338-1f06`, `152426-16cf`, `152442-bd1f`, `152503-9402`, `152548-5bf7` to `152552-9fe8`, `152603-a58e` to `152622-8ad1`, `152640-3e6c` to `152645-d3b7` |
| Windows, arm64 MSI (`TARGETS-014`) | a fresh clone with the release MSI, setup with `badssl.com`; before the pause `http.badssl.com` connects; during it `http.badssl.com` and `a.b.badssl.com` blocked, `example.com` connects, the resolver rule gives the subdomain no address and `example.com` its addresses; after End early `http.badssl.com` connects and resolves, rule absent | pass | `163709-2e56`, `163742-238e`, `163852-4adb`, `163953-0380`, `163959-b247`, `164028-b610`, `164031-d200`, `164034-c5c7`, `164038-77ac`, `164050-b21b`, `164102-d045`, `164107-f6df` |
| Folder: Windows and Android | Windows joined with Android's code; Android's pause blocked on Windows 14 s after the flow returned, released 25 s after End early | pass | `152957-4dd8`, `153718-0cdb`, `153819-9ed0` |
| Windows | uninstall: no product, service, filters, process, folder, or resolver rule | pass | `153935-ef10` to `153953-1e1e` |
| Linux, arm64 `.deb` | 1.8.0 set up, upgraded: one `posato 1.9.0`, `ExecStopPost=` removes the resolver drop-in, What's new shown then absent, database 25, data kept; a pause: four `# posato` lines per website, routing present for a subdomain; a killed helper removes the drop-in at once (fail-open) and it is back within 6 s; End early: `/etc/hosts` equal to the copy taken before, routing absent; `faq.json` | pass | `154225-6169`, `154244-20c9`, `154253-bacd`, `154305-f375`, `154324-ab45`, `154337-143f`, `154353-4a5f`, `154400-0164` |
| Folder: Linux and Android | Linux joined with Android's code; Android's pause reached `/etc/hosts` 14 s after the flow returned, cleared 5 s after End early, file equal to the copy | pass | `155302-78e8`, `155333-e019`, `155434-2278` |
| Linux, fresh setup | `launch --fresh`, onboarding: What's new absent, also after a relaunch | pass | `155456-855d`, `155513-611d`, `155524-250e` |
| Linux, arm64 `.deb` (application) | the release `.deb` on a fresh clone, setup with the pausing service; Calculator chosen (ticked with guest input, see Driver gaps); a pause: four `# posato` lines, Calculator ended; after End early Calculator runs, no `# posato` line | pass | `161522-e329`, `161532-f85b`, `161554-2edd`, `161707-2da6`, `161730-b880`, `161758-7716`, `161805-91e1` |
| iCloud W2, iPhone (R) | a fresh R debug build establishes W2 (`NOT_DUE allowed=true accepted=2`); What's new absent | pass | `155715-58b3`, `155720-e0d9`, `155823-ccbc` |
| iCloud W2, 1.8.0 Mac (`SYNC-030`) | M2 (`v1.8.0` seams) links by taps (the R driver cannot drive the 1.8 link), imports 150 websites with the `v1.8.0` driver; its uploads drain and it writes no checkpoint (no `sync_checkpoint_writing` row); the iPhone accepts them and writes the checkpoint: `WRITTEN allowed=true authored=true seal=ready accepted=110` | pass | `155848-8cf8`, `155933-457f`, `160114-c945`, `160246-7fb3`, `160353-e37f` |
| iCloud W2, 1.9.0 Mac join (`SYNC-029`) | M3 (R seams) links after M2 is gone: one `sync_replica_checkpoint` row merged, no pending upload, the imported set with its 150 websites | pass | `160653-5e45`, `160749-d0f8`, `160953-029d`, `161004-5b1c` |
| iCloud W2 cleanup | removal on M3 and the iPhone; `stats` 160 changes, 0 live; `delete-zone`; Posato uninstalled from the iPhone | pass | `161141-86a2`, `161228-0fb6`, `161425-cf51`, `161431-eecd` |
| `primary`, kept 1.8.0 clone | the 1.8.0 DMG (Notarized Developer ID, 1.8.0 (35)) set up with the helper and schedule consent, update consent allowed, "Upgrade" (`example.com`, `news.example`), Safari in "My set"; schedule "Kept" on "Upgrade" with the window closed: at its start both websites paused, `example.org` loads, no dialog; after its end `example.com` loads; kept for step 7 | pass | `161837-a461`, `161929-b19e`, `162015-4183`, `162204-cc40`, `162207-33c4`, `162315-e0ac` to `162330-c888`, `162345-4cfe`, `162623-198b`, `162626-60db`, `162628-43a5`, `164130-01b9` |

Driver gaps found on 2026-12-17 (no product change): `vm sync-fixture
stats` on a linked clone refuses (`PRECONDITION_NOT_MET`) and quits the
running application, which then had to be relaunched. `vm install
--replace` opens the replaced application once, and that open records
What's new as seen, so the sheet's first show after an upgrade is lost
(see Decisions). The R driver's `flow icloud link`, `flow import`, and
`flow set --make-default` cannot drive the 1.8 interface; the `v1.8.0`
driver needs its own `vm sync`, and its `flow set -t windows` hung and
left an empty set. On Linux the **Choose apps** dialog breaks the AT-SPI
read, as in 1.8. `flow import --file` refuses a host path for a Mac
guest; the file was pushed into the guest first. Android `flow onboard`
cannot grant access on the API 37 image. There is no GNOME Linux golden;
the Linux lines ran on the openbox golden.

### Blockers

- The test iPhone stopped accepting UI automation (XCTest asked for the
  device passcode, `DEVICE_AUTOMATION_LOCKED`) during the iPhone lines;
  the run stopped and was reported, the maintainer unlocked it, and the
  remaining iPhone lines and W2 ran afterwards. No attended step was used.
- `flow icloud link` on the first W1 clone refused with
  `DISK_SPACE_LOW`; space was freed as recorded in Decisions, and the
  link was rerun.
