# Execution: `RELEASE-012`

- **Brief:** [Verify and publish Posato 1.8.0](../specifications/release-012-release-1-8.md)
- **Status:** `in-progress`
- **Review tier:** `high-risk`
- **Implementer:** Claude, under the maintainer's release mandate
- **Reviewer:** independent agents (plan and completed change)
- **Branch:** `release-012-release-1-8`
- **Updated:** 2026-12-08

## Plan

Revision 2, after the plan review. `releasing.md` steps 1 to 8 with the brief's differences:

1. **Open:** brief, this record, draft pull request with milestone `1.8.0`,
   the mirror item In Progress; the plan review before any candidate.
2. **R**, once `DOCS-009` is merged and this branch is rebased on it:
   `MARKETING_VERSION = 1.8.0` and Android `versionName` 1.8.0; tags
   fetched; `./gradlew quality iosSwiftTest` in a clean clone of R, which
   runs `verifyCheckpointReleaseGate`. `CheckpointWritingGate` is not
   touched. Before the tag, open pull requests and the `babysit-pr` queue
   are checked for product changes that could land between R and the
   merge.
3. **Candidates** from one clean clone of R (disk: about 40 GiB free with a
   20 GiB reserve), claimed in `machine-ledger`, used in turn for both
   macOS feeds (build 35), iOS build 11 (archive, export, validate,
   upload), Android digit 1 (APK and AAB, signed and checked), and the
   arm64 MSI in the Windows guest; each output is copied to the outputs
   folder outside the checkout and hashed before the next build. The Intel
   verification candidate (candidate channel, Rosetta switch, throwaway
   key, loopback feed) is built in a second clean clone, which is deleted
   once its DMG is copied out. Both `.deb` files and the x64 MSI come from
   recorded workflow dispatches on R. Host checks of both DMGs, including
   no verification seam key in either `Info.plist`; MSI properties read in
   the guest; `store prepare` for six locales, rerun to `unchanged`; the
   AAB uploaded to Play's internal track with the release notes and the R8
   mapping, and `play status` read back. Before every build in the shared
   clone (arm64, x86-64, iOS, Android, arm64 MSI) its `git rev-parse HEAD`
   equals R and `git status --porcelain` is empty, recorded per build;
   `release-feed/arm64` stays until the x86-64 run. The `releasing.md`
   step 3 checks: each `.deb`'s `.commit` equals R and its `.sha256`
   checks; `apksigner verify --print-certs` with the first release's
   certificate SHA-256; `jarsigner -verify` and the upload certificate;
   `aapt2 dump badging` with `versionCode` 1080001 and no `debuggable` or
   `testOnly`; neither keystore password in the clone, `.gradle`, or
   `~/.gradle`.
4. **Matrix**, keeping at most two guests and never a Linux and a macOS
   clone together; each line cites its run ids:
   - `primary`, arm64 DMG: Gatekeeper, onboarding, update consent, a
     manual pause with `observe`, a schedule that starts and ends with the
     window closed (guest clock moved), **History** opens; `DESIGN-006`
     spot-check (progress and a blocked second press on a session start,
     a failure with its next step).
   - `primary`, upgrade: a fresh clone with the 1.7.0 DMG set up (helper,
     a set with a website, an application, a schedule, update consent),
     `vm install --replace` with the 1.8.0 DMG; data, schedule, and helper
     kept, a pause blocks.
   - `ventura`: Intel DMG Gatekeeper, the Intel notice, nothing after Quit;
     the verification candidate: setup, a blocking pause, a scheduled
     start.
   - Test iPhone: a development build of `v1.7.0` with a set, a website,
     and a schedule, then the development build of R installed over it;
     the data read before and after the first open; the core flow on R;
     `DESIGN-006` spot-check.
   - `DESIGN-006` on every platform means three observations: an action
     shows its progress while it runs, a second press during it is
     ignored (one session, one set, or one exchange results), and one
     failure shows its cause and next step (for example **Sync now** or a
     folder action with the network or the folder taken away).
   - iCloud, development builds of R (a `--verification-seams` package on
     the Mac, a debug build on the iPhone), the test iPhone and one
     `primary` clone at a time, never two Macs, in this order:
     1. Clone M1, local-only: `vm sync-fixture stats` (the zone before; a
        leftover history is cleared first with `delete-zone`).
     2. The iPhone, fresh install, establishes the workspace
        (`onboarding-sync-consent-ios.json`, `launch --system-log`), so
        every later clone can receive its key; M1 links with `flow icloud
        link`, then `pause-sets-notice-desktop.json` and
        `pause-sets-desktop.json`.
     3. `SYNC-027`: with both apps live (the iPhone app in front), at least
        three changes each way, each timed from the sender's commit until
        the receiver shows it (`db query` on the Mac, `find` on the
        iPhone), polling up to 2 minutes; a pause started on the Mac is
        enforced on the iPhone and one started on the iPhone on the Mac.
     4. Long history: M1 imports two pause-set files of 1,000 synthetic
        domains each with `flow import --mode replace` (about 2,000
        accepted operations, under the 1,024-website cap); the iPhone's
        system log then reads `Posato sync checkpoint writing: GATED` (not
        `NOT_AUTHORED`) and `Posato sync local compaction: NOT_DUE`.
     5. M1 writes a checkpoint with `vm sync-fixture checkpoint` (chunks,
        bytes, authors). M1 is destroyed with `--keep-workspace` while the
        iPhone stays linked, so the workspace and its checkpoint outlive it
        (`agent-delegated`: `verify-posato` keeps that flag for a broken
        guest or a protected fixture; here it is the only way to give a
        fresh Mac the same workspace while one Mac line exists, and the
        workspace is removed from the iPhone in step 7).
     6. Fresh clone M2: `vm sync-fixture stats` while local-only (the
        checkpoint is in the zone), then `flow icloud link` in one press,
        joining from the checkpoint: the merged checkpoint in its database,
        the join time against phase 2a's 35.4 s on `main`,
        `sync_checkpoint_writing` without an attempt and
        `select count(*) from sync_replica_base` 0. Then the iPhone is
        reinstalled fresh and joins with `launch --system-log`: the
        checkpoint lookup and chunk lines and the time from press to
        completed against phase 2a's 33.4 s. `SYNC-027` latency again
        between M2 and the iPhone, three changes each way.
     7. `IOS-008`: the iPhone presses **Remove workspace** once on the long
        history; M2 finishes its own removal with `flow icloud remove` and
        is destroyed. `SYNC-022` and `IOS-008` links: the iPhone presses
        **Sync with iCloud** once (its sweep reads the long history) and
        establishes a new workspace; a fresh clone M3 links in one press.
        `SYNC-022` removal: M3 presses **Remove workspace** once (a second
        press is the known `open` residual, recorded, not a defect), the
        iPhone finishes its own, and `vm sync-fixture stats` on M3, now
        local-only, reads the zone after.
     8. Every clone destroyed and the golden stopped, then `vm sync-fixture
        delete-zone`, so no checkpoint chunk or long history stays in the
        test zone; the next link waits for its `nextLinkNotBefore`.
     A stop condition: when a clone waits for the workspace key, the
     recovery of `sync.md` (the iPhone removes, the clone establishes, the
     iPhone joins) is used and the order above is adjusted in this record.
   - Linux clone, arm64 `.deb`: an in-place upgrade from 1.7.0 keeping a
     set, a website, and a schedule; onboarding; four `/etc/hosts` lines
     per website, a chosen application ended, the file restored exactly
     after **End session early**; **History** opens; `DESIGN-006`
     spot-check; it creates the folder workspace.
   - Android emulator `posato-android`, signed APK: an in-place upgrade
     from the 1.7.0 APK keeping a set and a schedule; About shows 1.8.0; a
     pause answering `127.0.0.1` and covering a chosen application, released
     after the end; joins the folder workspace; `DESIGN-006` spot-check.
     The Galaxy is used only if `machine-ledger` shows it free.
   - Windows clone: the 1.7.0 arm64 MSI with a set, a website, and a
     schedule, upgraded in place by the 1.8.0 arm64 MSI with the data
     kept, one Posato in Installed apps, the service on the 1.8.0 binary;
     a pause with an early end; it joins the folder with a code from
     Android and a pause from Android is enforced; `DESIGN-006`
     spot-check; uninstall leaves no service.
   - Folder sync between release builds, the `releasing.md` chain: Linux
     creates, the phone joins, then the Linux clone goes and a Mac clone
     with the arm64 DMG joins with a code from the phone (and Windows
     with another code); a pause started on one device is enforced on the
     others; `SYNC-027` latency between two live folder devices is noted;
     `select count(*) from sync_replica_base` is 0 on the Mac release
     build after its passes (local compaction `NOT_DUE`).
   - After every upgrade from 1.7.0 (iPhone, Mac replacement, Linux,
     Android, Windows), which applies migration 22, the set, the website,
     and the schedule are unchanged.
   - Before publication, a fresh `primary` clone with 1.7.0 set up (helper,
     website, application, schedule, consent) and a schedule shown to
     start on its own, kept for step 7.
5. Completed-change review, then the go (`agent-delegated` under the
   mandate); `PRIVACY.md`'s effective date checked against the
   publication day; merge, and the tag only when `git diff --name-only R
   HEAD` lists nothing outside the paths `releasing.md` step 6 allows; `play listing` and `play promote` to production,
   the GitHub Release with ten assets compared byte for byte, both public
   feeds, the in-app update 1.7.0 to 1.8.0, `store submit` with automatic
   release, public checks, the mirror, and the milestone.
6. The closeout follows at once in a separate pull request.

## Plan review

- **Verdict:** `changes-required` on revision 1 (no Critical); every
  Required finding folded into revision 2: the iPhone joins from the
  checkpoint after M2; the iPhone establishes first so later clones
  receive the key, with the key recovery as a stop condition; about 2,000
  operations instead of 100; a fresh M3 for the Mac link and removal after
  the iPhone's removal; `vm sync-fixture stats` only on local-only clones
  and `delete-zone` with every clone destroyed; local compaction checked
  (`NOT_DUE`, `sync_replica_base` 0, data kept after migration 22);
  `DESIGN-006` on iOS and its three parts on every platform; the rollback
  lines (1.7.0 cannot open a database 1.8.0 opened); `HEAD` and status
  recorded before each build in the shared clean clone. Recommended
  accepted: the step 3 checks listed, the step 6 rules, the Mac join in the
  folder chain, `GATED` after the seed, the `--keep-workspace` rule cited,
  the iPhone in front for latency. Optional declined: no device installs
  from Play's internal track (the Galaxy is held by another project and
  needs a person in the Play Store; the APK and AAB come from one run).
- **Re-check:** `approved` on revision 2 (`49c1e314`), no Required finding.
  Recommended accepted while running: a leftover zone history found on M1
  is cleared by removing the workspace on the iPhone, destroying M1,
  `delete-zone` against the stopped golden, and a new M1 after
  `nextLinkNotBefore`, with the ten-minute check of the first link; the
  1,024-website cap counts every set, so the imported files plus the sets
  of `pause-sets-desktop.json` stay under it; a **Sync with iCloud** press
  refused while CloudKit still shows the old anchor is recorded apart from
  the counted presses.

## Decisions

## Result

- **R** = `f04aec83accdd28187e714c23b648246dde45fc2`, on `main` after
  `DOCS-009` (#271) and #272; `git diff --name-only 1ca9f792 main` lists
  no product path. `./gradlew quality iosSwiftTest` in a clean clone of R
  on 2026-12-08: three `iosSwiftTest` runs stopped with "The test runner
  hung before establishing connection" while the host's load average was
  170 to 220; `iosSwiftTest` on `v1.7.0` passed on the same host
  (252 tests), and the fourth run on R passed after a restart of
  CoreSimulatorService (261 tests, 7 skipped, 0 failures); `quality`
  passed, `verifyCheckpointReleaseGate` included. An environment flake,
  not a product defect (`agent-delegated`).
- **Provenance:** one clean clone of R built, in turn, both macOS feeds,
  the iOS archive, the Android outputs, and the Intel verification
  candidate; before each build `HEAD` was R and `git status --porcelain`
  was empty. It was deleted after its outputs were copied out (disk), and
  a second clean clone of R (the same checks before and after) gave the
  arm64 MSI its package inputs.
- **macOS, build 35** (both published feeds held 34), G2 Developer ID
  `AE452250…D651`:
  - `Posato-1.8.0.dmg` `82a64697170d040a969487d4a6c6d92b5b0c9ddb5c2fc36120a20713dc45f0c4`,
    `appcast.xml` `257e1c48fd226966c296e643ab21e44e11a9256e4bceab32632cd2153d1cab2a`;
  - `Posato-1.8.0-intel.dmg` `cccc9f1ee399a14aa79bf5bfd082554190dc14d8d48ebb7cfd640afa51799edc`,
    `appcast-intel.xml` `9c293b07ad4d9ed611474f33c91b0068ebeef881af89849fa3738a8a4a564fb6`;
  - the two `SHA256SUMS` merged and checked with `shasum -a 256 -c`;
  - host checks of both: 38 Mach-O files each, all of the DMG's
    architecture; one item per feed at build 35, minimum macOS 13.0, arm64
    only in `appcast.xml`; the stable feed per architecture with one
    `SUPublicEDKey`; neither the Rosetta switch (`PosatoAllowsRosetta`)
    nor the verification seam (`PosatoVerificationSeams`); Temurin
    21.0.12.1 in both; app entitlements `automation.apple-events` and
    `cs.allow-jit`, as in 1.7; strict deep `codesign`, `stapler validate`,
    `spctl` (Notarized Developer ID).
- **Intel verification candidate 9801** (never published): candidate
  channel, loopback feed, Rosetta switch, built with
  `notarizeMacOsRelease` and a throwaway Ed25519 public key whose private
  half was never stored (no Keychain item to delete):
  `Posato-1.8.0-9801-intel-test.dmg`
  `cde8dd09af2b85532fde5ebb6383a35322606f14b10cf62cfe793d82f9a3df76`,
  notarized and stapled.
- **iOS 1.8.0 (11):** both bundles signed by Apple Distribution with
  Family Controls and the app group, the app with the Production CloudKit
  container and the keychain group, `get-task-allow` false, privacy
  manifests in both; validated, uploaded, `VALID`. IPA
  `f15e9ce16d83125e492d4a6dd6edd5e65f5ca1b3051a88788d303f383dc3492e`.
- **Store:** `store prepare` created 1.8.0 with build 11, `after-approval`,
  and wrote What's New for the six locales (description, keywords, links,
  and screenshots unchanged); `store status` reports
  `localizationsComplete: true` and `PREPARE_FOR_SUBMISSION`; a rerun of
  all six changed nothing.
- **Android, digit 1** (`versionCode` 1080001):
  - `Posato-1.8.0.apk` `1ca904304fe2f921b612f95305880c57f430d54a60b2e0e7e235f76df10a5410`,
    v2 and v3 signatures, certificate SHA-256 `9d9c67f8…d5b1` as before;
    `aapt2` shows `versionName` 1.8.0 and no `testOnly` or `debuggable`;
  - `Posato-1.8.0-1.aab` `0f38808bf547cbc5483b4c28f9326ecafbdac439ccc1572b1c7df53a6407fc26`,
    "jar verified", upload certificate `03:E0:BD:…:9A:C0`; R8 map
    `a16734ef4dbfec16f2f73dd2590fab043b0e28a8d6028158e04f277db94360c5`;
  - neither password in the clone, `~/.gradle/gradle.properties`,
    `~/.gradle/init.d`, or the build logs;
  - `play upload --track internal` with the six `DOCS-009` notes: Play
    read `versionCode` 1080001 and the bundle's SHA-256 above.
- **Linux:** `Linux packages` run 48168361043 on R; both `.commit` files
  equal R and both `.sha256` check: `posato_1.8.0_arm64.deb`
  `df0d50eb7292265cb482c41ee2e4ba8efc8d91d5e4664f318c6095cff91dd084`,
  `posato_1.8.0_amd64.deb`
  `5778e4e74d574db2183f66d8369e8bc08780fddbc96d7e00076f1e6edce118b8`.
- **Windows:** x64 from `Windows package` run 48168370151 (dispatch on R,
  `.commit` equal to R, `.sha256` checks): `Posato-1.8.0-x64.msi`
  `cdd4b2d078b06e87d1688d942e905b51deb9c5a5505f4ed66b7a717ec870bff6`.
  arm64 built by `posato-control build -t windows` (run
  `20261209-001027-7ed3`) with `POSATO_REPO_ROOT` on a clean clone of R:
  input `posato.jar`
  `cf9702416ea0ff0873333f97cb7587f06bdaded509877edbee74c7d68146f317`,
  `version.txt` (1.8.0)
  `3eb1ef94b5890ca727158b106142685c8733b0ace5bcb4cf3f0ac14f9f0643f4`,
  `Posato-1.8.0-arm64.msi`
  `717515cfb42f8224292da25d662f85c709d4388b2df1d9d05829b9f525875ec3`.
  Both read in the guest (run `20261209-001313-3d9f`, hashes equal to the
  host's): `ProductVersion` 1.8.0, `UpgradeCode`
  `{5BBD64CA-6B87-429A-90A8-0F4FA147E299}`, `ProductCode`
  `{391B25A0-2E5B-3F9F-9CB5-3D0B651C7BD4}` (1.7.0's arm64 was
  `{03E9F99F-7DF0-3CEB-9E8A-517A77D164E8}`); both unsigned.

### Verification matrix (running)

| Target | Check | Result | Runs |
| --- | --- | --- | --- |
| Test iPhone | a development build of `v1.7.0` with the set "Upgrade" (`example.com`) and the schedule "Evening" (21:00-22:00, off), then a development build of `1ca9f792` installed over it (its product tree equals R's but for the version lines, since `DOCS-009` changes no product path): the set, its website, and the schedule read the same after the first open and after a relaunch (migration 22 applied) | pass (2026-12-08) | `20261208-193008-8266` to `-193115-a6a5`; `20261208-193320-0e5c` (build), `-193545-9c9a`, `-193548-db52`, `-193635-3d32`, `-193637-a83e` |
| Android emulator, signed APK | upgrade from the 1.7.0 APK (`adb install -r`): `versionCode` 1080001, the installed `base.apk` equal to the signed APK, both sets and the schedule "Evening" kept; Clock chosen in "My set"; a pause answers `example.com` with 127.0.0.1, covers Clock, reads "Restrictions active." with no **Retry**, and `example.org` loads; after End early Clock opens and `example.com` loads (after about 110 s of `unreachable`, the known emulator gotcha); About "Version 1.8.0" | pass (2026-12-09) | `20261209-003319-d5f8` to `-003450-e7d4`, `-003650-822d`, `-003735-01c4`, `-003814-b15e`, `-003816-88d9`, `-003841-30b7`, `-003905-699f`, `-003951-5261`, `-003952-ab20`, `-004056-8d9e`, `-004110-cc02` |

### Blockers

- 2026-12-08 19:37 CET, resolved 21:40 by the maintainer's disk cleanup:
  `vm create --line primary` refused with `DISK_SPACE_LOW`.
- 2026-12-09 00:16 to 00:40 CET, **open**: the repaired Windows golden VM
  boots and answers, but 22 .NET assemblies in its GAC (among them
  `System.Drawing` and a dependency of `System.Web`) are empty files, so
  the driver's guest scripts fail (`windows check` at `ConvertFrom-Json`,
  `screenshot` at `Add-Type`; runs `20261209-001526-5b19`,
  `20261209-001638-157c`). `sfc /scannow` in a clone could not repair
  them all, and `DISM /RestoreHealth` grew the clone until the host fell
  to 13 GiB free, so the clone was destroyed. The 1.7.0 MSI installed and
  its service ran in that clone (run `20261209-001533-47aa`); no Windows
  matrix line ran on 1.8.0. By the maintainer's decision nothing is
  published while Windows is open.
- 2026-12-09 00:41 CET, **open**: `posato-control linux create` refused
  with `DISK_SPACE_LOW` (22.0 GiB free, this claim 4.7 GiB, reserve
  20 GiB; run `20261209-004119-02b9`).
