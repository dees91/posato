# Execution: `RELEASE-012`

- **Brief:** [Verify and publish Posato 1.8.0](../specifications/release-012-release-1-8.md)
- **Status:** `done`
- **Review tier:** `high-risk`
- **Implementer:** Claude, under the maintainer's release mandate
- **Reviewer:** independent agents (plan and completed change)
- **Branch:** `release-012-release-1-8`
- **Updated:** 2026-12-09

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

- `user-confirmed` 2026-12-08: the release mandate in the brief.
- `user-confirmed` 2026-12-08 (relayed by the coordinator): Windows is
  verified exactly as in 1.7, and nothing is published on any channel
  while the Windows lines are open; the Windows lines passed on
  2026-12-09.
- `agent-delegated`: one clean clone of R for every candidate, a second
  for the arm64 MSI's inputs; the Intel verification candidate built in
  the first with a throwaway public key whose private key was never
  stored.
- `agent-delegated`: iCloud checks run on development builds of R (a
  `--verification-seams` Mac package, a debug iPhone build), because
  release builds use the Production environment.
- `agent-delegated`: `iosSwiftTest` hangs under a host load of 170 to 220
  judged an environment flake after a passing fourth run and a passing
  `v1.7.0` baseline.
- `agent-delegated`: in the folder chain Android created the workspace and
  Windows, Linux, and the replaced Mac each joined it with a code from
  Android, instead of Linux creating it and the phone joining; every
  device still received and enforced pauses from another.
- `agent-delegated`: the `ventura` lines ran with the driver fix of #273
  (text recognition on small frames); Linux's Calculator was ticked with
  guest input because the chooser is unreadable on AT-SPI.
- `agent-delegated`: Linux onboarding ran on the 1.7.0 install before the
  upgrade, not on a fresh 1.8.0 install; the 1.8.0 onboarding page is the
  shared Compose page that the fresh 1.8.0 installs on the Mac, Windows,
  and Android completed.
- `agent-delegated`: `SYNC-027` times are read against about 10 s plus the
  sender's and the receiver's own passes, because the measure ends when
  the receiver has applied the change, which takes its own pass after the
  10-second check; iPhone to Mac took 11.8 to 19.9 s.
- `agent-delegated`: a Mac clone holding only a folder workspace removed
  it with `flow folder remove` before `vm destroy`.

### Completed-change review

Independent review on 2026-12-09 (general-purpose agent, read-only):
changes-required, no Critical; approved with recommendations on the
re-check of `6184d7fc`. The release commit changes exactly the two
version lines; every candidate hash, the record's provenance, and the
tag rule held. Required, fixed: `DESIGN-006` coverage per part (rows and
the shared-interface note), the primary `observe` and Linux onboarding
named, the iCloud line recorded. Recommended, done: the rollback claim
labelled `source-claim`, the Decisions section, the dated Windows
decision, the folder-latency note, the Linux onboarding and `SYNC-027`
bound recorded as `agent-delegated`.

### Go

Given 2026-12-09 at 14:35 (`agent-delegated`, under the release mandate of
2026-12-08): every matrix line passed, the completed-change review
approved, no product defect was found, #270 is the only open pull request
in the repository, and the kept 1.7.0 `primary` clone proved a schedule
starting on its own (runs `20261209-141019-3b2b` to `-141841-99be`).
Publication falls on 9 December, so `PRIVACY.md` keeps its date.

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

### Verification matrix (2026-12-08 and 2026-12-09)

| Target | Check | Result | Runs |
| --- | --- | --- | --- |
| Test iPhone | a development build of `v1.7.0` with the set "Upgrade" (`example.com`) and the schedule "Evening" (21:00-22:00, off), then a development build of `1ca9f792` installed over it (its product tree equals R's but for the version lines, since `DOCS-009` changes no product path): the set, its website, and the schedule read the same after the first open and after a relaunch (migration 22 applied) | pass (2026-12-08) | `20261208-193008-8266` to `-193115-a6a5`; `20261208-193320-0e5c` (build), `-193545-9c9a`, `-193548-db52`, `-193635-3d32`, `-193637-a83e` |
| Android emulator, signed APK | upgrade from the 1.7.0 APK (`adb install -r`): `versionCode` 1080001, the installed `base.apk` equal to the signed APK, both sets and the schedule "Evening" kept; Clock chosen in "My set"; a pause answers `example.com` with 127.0.0.1, covers Clock, reads "Restrictions active." with no **Retry**, and `example.org` loads; after End early Clock opens and `example.com` loads (after about 110 s of `unreachable`, the known emulator gotcha); About "Version 1.8.0" | pass (2026-12-09) | `20261209-003319-d5f8` to `-003450-e7d4`, `-003650-822d`, `-003735-01c4`, `-003814-b15e`, `-003816-88d9`, `-003841-30b7`, `-003905-699f`, `-003951-5261`, `-003952-ab20`, `-004056-8d9e`, `-004110-cc02` |
| `primary`, arm64 DMG | `vm install` (Notarized Developer ID, 1.8.0 (35)); the first install's wait for "Are you sure" timed out with the app already copied, so the clone was recreated; `vm onboard` with schedule consent; update consent allowed | pass | `20261209-093407-ba73`, `-093459-eb37`, `-093652-5d23` |
| `primary` | Safari chosen (the picker is a second `PosatoMacOSHelper`, so its process id was passed); a manual pause, checked with `observe`: `example.com` answered by the pause page and Safari ended, `example.net` loads; End early (a second **End session** press found no button); `ended_early` 1; both allowed after | pass | `20261209-093906-719f`, `-094005-bbe0`, `-094015-eaa0`, `-094024-90ab`, `-094026-4668`, `-094039-6875` |
| `primary` | schedule 09:45-10:00 with the window closed: blocked at its start with no dialog; guest clock to 10:02, allowed, no dialog; History opens | pass | `20261209-094101-62d7`, `-094616-0075`, `-094627-ad7a`, `-094735-08ba`, `-094832-5b35` |
| `primary`, replacement | 1.7.0 DMG (build 34) set up with the helper, `example.com` and Safari in "My set", "Upgrade" (`example.org`), "Evening" (21:00-22:00, off), update consent; `vm install --replace` with the 1.8.0 DMG: database version 18 to 23, both sets, both websites, Safari, and the schedule kept, `sync_replica_base` empty, automatic checks still on (no consent alert), helper running from the new bundle; a pause blocks `example.com` and Safari | pass | `20261209-105308-3054`, `-105358-430e`, `-105539-c778`, `-105822-820d`, `-105948-4cf4`, `-110015-ae8d`, `-110020-f69c` |
| `ventura`, Intel DMG | Gatekeeper accepts (Notarized Developer ID, 1.8.0 (35)); "This version is for Intel Macs" with **Quit** and **Download**; after **Quit** no Posato process, launchd job, or property list | pass, with the driver fix below | `20261209-112255-9b68`, `-112459-4603`, `-112503-194a`, `-112509-607a`, `-112804-ff2f` |
| `ventura`, candidate 9801 | Gatekeeper accepts; `vm onboard` with schedule consent; a pause blocks `example.com` and End early releases it; a schedule starts with the window closed and blocks, no dialog | pass | `20261209-112810-bec0`, `-112847-60ee`, `-113108-2251`, `-113120-f01f`, `-113125-4053`, `-113531-0e84` |
| Windows, arm64 MSI | the 1.7.0 arm64 MSI with "My set" (`example.org`), "Upgrade" (`example.com`), "Evening" (off), upgraded in place by the 1.8.0 arm64 MSI: one Posato 1.8.0 in Installed apps (`{391B25A0-…}`), `PosatoHelper` running the 1.8.0 binary and restarted by the upgrade, both sets and the schedule kept; History opens | pass | `20261209-094933-ee95`, `-095041-9bbf`, `-095134-1c2e`, `-095210-881a`, `-095444-4acf`, `-095517-a664`, `-095519-603f`, `-095604-a99d`, `-095610-f78d`, `-095725-52ce` |
| Windows | a pause: `example.org` blocked, `example.net` allowed, filters present; End early (a second press found no button): allowed, filters absent | pass | `20261209-095618-ef5d`, `-095642-2b30`, `-095647-9e45`, `-095651-865c`, `-095702-c364`, `-095711-5b85`, `-095716-290d` |
| Folder: Windows (fresh clone, 1.8.0 MSI) and Android emulator | Android created the workspace; Windows linked and joined with Android's code; a pause from Android blocked `example.com` on Windows about 64 s after the press, "Restrictions active." with no **Retry**, released 26 s after Android's End early; a pause from Windows reached Android at once after its six-minute flow and its End early ended Android's ("The session ended early.") | pass | `20261209-095823-c786`, `-101357-f62f`, `-101446-ee1d`, `-101507-b9f3`, `-101848-bb52`, `-101952-1d65`, `-102007-3b28`, `-102034-ded9`, `-102054-0d7e`, `-102640-5c4b`, `-103221-a659` |
| Windows, `DESIGN-006` failure | the shared folder taken away: **Sync now** reads "Sync needs attention. The workspace in this folder is missing or was replaced. Check the folder, or remove the workspace on this device and link again."; restored, **Sync now** completes | pass | `20261209-103259-d872`, `-103337-5562` |
| Windows | uninstall: no product registered, service, filters, and process absent | pass | `20261209-103351-826b`, `-103359-c4fe`, `-103401-17c0`, `-103404-3955` |
| Linux, arm64 `.deb` | onboarding of the 1.7.0 install (`launch --fresh`, setup with the helper and `example.com`), then an upgrade from the 1.7.0 `.deb` with "My set" (`example.com`), "Upgrade" (`example.net`), "Evening" (off): one `posato 1.8.0`, service active and restarted, sets and schedule kept; **Choose apps** shows its progress indicator while the chooser is open (`DESIGN-006`); History opens | pass | `20261209-103511-abcb`, `-103540-102e`, `-103601-f4e5`, `-103623-18cf`, `-103729-c1fd`, `-103736-2f86`, `-103749-8caa`, `-103752-c313`, `-103900-2cff`, `-104532-38e7` |
| Linux | Calculator chosen (ticked with guest input, see the driver gaps); a pause: four `# posato` lines for `example.com`, Calculator ended, `example.net` loads, "Restrictions active." with no **Retry**; after End early `/etc/hosts` equals the copy taken before, status `ok - -`, Calculator runs | pass | `20261209-104429-418f`, `-104439-d97f`, `-104456-d39e`, `-104457-de75`, `-104507-059f`, `-104508-006c`, `-104515-4e87`, `-104517-3bcd`, `-104517-3746` |
| Folder: Linux and Android emulator | Linux joined Android's workspace with its code; a pause from Android reached `/etc/hosts` (eight lines, the merged set) within about 60 s of the press; Android's End early cleared it in 17 s, identical to the copy before | pass | `20261209-104607-c2d3`, `-104645-91c8`, `-105000-5b84`, `-105025-0936`, `-105127-e747`, `-105200-99b8` |
| Folder: `primary` (replaced 1.8.0) and Android emulator | the Mac joined Android's workspace with its code; a pause from Android blocked `example.com` on the Mac (18 s after the flow returned) with no **Retry**, released 22 s after End early; a pause from the Mac reached Android in 11 s and its End early ended Android's in 22 s (`SYNC-027` on live folder devices); `sync_replica_base` 0 on the Mac release build | pass | `20261209-110129-6635`, `-110207-7367`, `-110656-cbe3`, `-110844-1b40`, `-110851-ce4f`, `-110927-b03d`, `-110950-a0a7`, `-111022-74be` |
| Android emulator, `DESIGN-006` failure | the folder taken away: "Sync needs attention" with "Posato needs your permission to open this folder again. Choose the same folder to keep syncing." and **Choose the folder again**; choosing it links again | pass | `20261209-115236-f2fc`, `-115256-9f2f` |
| Android emulator, `DESIGN-006` progress | a fresh 1.8.0 APK, a new folder: during **Create workspace** the row reads "Folder sync, Syncing" and "Sync with the folder is running.", **Sync now** and **Remove workspace** are disabled, and a second press finds no **Create workspace** (one workspace); then "Latest sync attempt completed"; the workspace removed and the APK uninstalled | pass | `20261209-123135-e587`, `-123138-1ad7`, `-123812-05b4`, `-123836-0b52`, `-123906-3984` |
| `primary` (development build of R, iCloud), `DESIGN-006` progress | **Sync now** with about 2,800 changes waiting: the row reads "iCloud, Syncing", the button reads **Syncing…** and is disabled with **Remove workspace**, and a second press finds no **Sync now** | pass | `20261209-122946-34c4`, `-122949-18d2`, `-122953-9bbe`, `-122954-5e66` |
| Test iPhone (development build of R, iCloud), `DESIGN-006` progress | **Sync now**: "iCloud, Syncing", **Syncing…** disabled with **Remove workspace**, the second press finds no **Sync now**; then "This device finished syncing just now." | pass | `20261209-122214-e488` |
| iCloud: test iPhone and `primary` (M1), development builds of R | the iPhone, reinstalled fresh, establishes the workspace with one **Sync with iCloud** (its log: `checkpoint writing: GATED allowed=false`, `local compaction: NOT_DUE`); M1 links in one press (34 s); the pause-set scenarios pass on M1 | pass | `20261209-120839-d1d8`, `-120845-129f`, `-120842-13dd`, `-120957-22ea`, `-121129-f1d3`, `-121211-2ea4`, `-121220-7241` |
| iCloud, `SYNC-027` (both live, the iPhone in front; from the sender's command returning to the receiver's state) | Mac to iPhone: a website 6.3 s, a pause 7.4 s (enforced: an app and a website shielded), End early 13.6 s ("The session ended early.", unblocked); iPhone to Mac: a pause 17.6 s (`example.com` paused, "Restrictions active." with no **Retry**), End early 17.3 s and 11.8 s (allowed after); within about 10 s plus the sender's and the receiver's own passes. The first timed pause waited for the wrong marker text and timed out at 120 s with the pause already enforced | pass | `20261209-121413-2e3b`, `-121425-236e`, `-121439-1dc6`, `-121554-d118` to `-121808-12c2`, `-121836-eba6`, `-121850-6059`, `-121900-121c`, `-121910-f9f9`, `-121916-cbf6`, `-121934-260b`, `-121956-75b8`, `-122006-6f3b`, `-122058-28eb`, `-122101-9277`, `-122115-30d7` |
| iCloud, `SYNC-029` seed and checkpoint | M1 imports two 1,000-website files with **Replace** (3,044 accepted locally) and uploads them in about 50 minutes with its window open (about one change a second); the iPhone receives them (`NOT_AUTHORED allowed=false`, `local compaction: NOT_DUE`); `vm sync-fixture checkpoint` on M1 seals 5 chunks, 263,354 bytes, 8 authors; M1's `sync_checkpoint_writing` is empty and `sync_replica_base` 0; M1 destroyed keeping the workspace | pass | `20261209-122201-2b87`, `-122221-5345`, `-131454-9562`, `-131502-1540`, `-131543-b303` |
| iCloud, `SYNC-029` checkpoint join | fresh M2: `stats` 3,052 changes; one **Sync with iCloud** press links in 36 s (phase 2a: 35.4 s) with all 1,000 websites, 2 accepted bundles instead of 3,044, one merged checkpoint row, no `sync_checkpoint_writing` attempt, `sync_replica_base` 0; the iPhone reinstalled fresh joins 8.2 s after its consent press (phase 2a: 33.4 s), log `GATED allowed=false … merged=true`, `NOT_DUE`; then a pause from M2 reaches the iPhone in 8.6 s and the iPhone's End early reaches M2 in 19.9 s | pass | `20261209-131553-67d8`, `-131921-42dc`, `-131950-730e`, `-132107-1c76`, `-132113-bb1c`, `-132231-5987`, `-132237-9217`, `-132250-5f82` |
| iCloud, `IOS-008` | on the 3,052-change zone the iPhone removes with one **Remove workspace** press and its confirmation: "Removing workspace…" with **Sync now** and **Remove workspace** disabled for about 3 minutes, then "The workspace is removed from this device."; M2 then reads "Sync needs attention" and removes in one press (47 s) | pass | `20261209-132325-c126`, `-132346-5194`, `-132706-ede5`, `-132723-3e2a` |
| iCloud, re-establish and `SYNC-022` | the iPhone establishes again with one press ("Connecting to iCloud…" while it runs); fresh M3 links in one press (63 s) while the iPhone still uploads its 1,000 websites; with 589 accepted bundles M3 removes in one press in about 3 minutes ("An older workspace can take a few minutes."); the still-linked iPhone then waits for the workspace key (the documented peer state) and removes in one press in 32 s; M3's `stats`: 3,697 changes, none live | pass | `20261209-133349-9cfa`, `-133912-7d04`, `-134157-4755`, `-140203-18dc`, `-140444-327b`, `-140530-f5d7` |
| iCloud cleanup | M3 destroyed; `delete-zone` on a fresh clone: zone deleted | pass | `20261209-140621-74cc`, `-140918-50f6`, `-140933-0960` |

Folder times on Windows and Linux include `posato-control relay`
copying between the host hub and each guest share, so they are not
`SYNC-027` measures; the Mac and Android folder times (11 to 22 s from the
sender's flow returning, both devices live) are, and they fit about 10 s
plus both devices' own passes. `DESIGN-006` coverage by user interface:
the desktop interface (Mac, Windows, Linux) shows progress and an ignored
second press on the Mac and a failure with its next step on Windows, plus
the Linux chooser's progress; Android shows all three; the iPhone shows
progress and an ignored second press; its failure state was not reached
(after the Mac's removal it showed the documented wait for the workspace
key, with **Remove workspace** as the way on). Every platform renders the
same shared Compose sync section, so each part is proven on at least one
platform (`agent-delegated`).

Driver gaps found on 2026-12-09 (no product change): the host's text
recognition (macOS 27.0.1) read nothing on the `ventura` golden's
1440 x 900 frames, so `vm install` timed out there twice; the fix doubles
frames narrower than 2000 pixels before recognition (commit `1eec0f52` on
`fix-ocr-small-frames`, its own pull request) and the `ventura` lines ran
with it. On Linux the Swing **Choose apps** dialog leaves Posato unreadable
on AT-SPI ("Posato is not on the accessibility bus"), so Calculator was
ticked with `xdotool` in the guest. `vm destroy` refuses a Mac with a
folder workspace and names it an iCloud workspace. A release Mac with its
helper runs two `PosatoMacOSHelper` processes, so the picker needs its
process id. The Windows golden's admin password must not expire
(`setup-guest.ps1`). My own setup error, no product effect: the first
Windows clone and runs before 10:08 were started with the main checkout as
the working directory, so that clone shared the main checkout's folder
while the relay used this worktree's; Windows created a workspace alone and
that clone was destroyed and redone.

### Blockers

- 2026-12-08 19:37 CET, resolved 21:40 by the maintainer's disk cleanup:
  `vm create --line primary` refused with `DISK_SPACE_LOW`.
- 2026-12-09 00:16 to 00:40 CET, resolved 09:45 by a repaired golden (another agent replayed the NTFS log from the untouched backup): the repaired Windows golden VM
  boots and answers, but 22 .NET assemblies in its GAC (among them
  `System.Drawing` and a dependency of `System.Web`) are empty files, so
  the driver's guest scripts fail (`windows check` at `ConvertFrom-Json`,
  `screenshot` at `Add-Type`; runs `20261209-001526-5b19`,
  `20261209-001638-157c`). `sfc /scannow` in a clone could not repair
  them all, and `DISM /RestoreHealth` grew the clone until the host fell
  to 13 GiB free, so the clone was destroyed. The 1.7.0 MSI installed and
  its service ran in that clone (run `20261209-001533-47aa`); no Windows
  matrix line ran on 1.8.0. By the maintainer's decision
  (`user-confirmed` 2026-12-09) nothing was to be published while Windows
  was open.
- 2026-12-09 00:41 CET, resolved 09:25 by the maintainer's disk cleanup: `posato-control linux create` refused
  with `DISK_SPACE_LOW` (22.0 GiB free, this claim 4.7 GiB, reserve
  20 GiB; run `20261209-004119-02b9`).
- 2026-12-09 11:40 CET, resolved 12:06 by the maintainer, who entered
  the passcode (`doctor` run `20261209-120635-7fa1`): the iCloud line cannot start on the
  test iPhone. `posato-control run -t device --udid <test iPhone>
  --scenario tools/posato-control/fixtures/scenarios/onboarding-sync-consent-ios.json`
  stops with `DEVICE_AUTOMATION_LOCKED` (run `20261209-114019-8d49`), and
  `doctor -t device` reports that `xcodebuild` did not finish within 60 s:
  the phone is unlocked but shows "Enter iPhone Passcode for XCTest /
  Enable UI Automation", which needs a person. `SYNC-029`, `SYNC-027`
  (iCloud), `IOS-008`, `SYNC-022`, and the iPhone's `DESIGN-006` wait for
  it; the zone was read empty first (run `20261209-113913-7eff`).

### Publication (2026-12-09)

- `play listing` wrote the six listings; `play promote` moved 1080001 from
  the internal track to production, where `play status` read 1.8.0
  [1080001] `completed` with release notes in six languages.
- Squash merge `91c14bf1b4105e1c490095c1548b0e70be891814` (#270), after a
  rebase onto `main` that brought in #273; `git diff --name-only R
  91c14bf1` lists only this record, the brief, `docs/wiki/log.md`, and
  `tools/posato-control/native/macos/PosatoAxBridge.swift`, and
  `LICENSE`, `NOTICE`, the third-party notices, and `Version.xcconfig`
  equal R. Annotated tag `v1.8.0` on `91c14bf1`.
- The GitHub Release, drafted first with ten assets (`SHA256SUMS` over the
  other nine) downloaded back and compared byte for byte with the verified
  ones, was published as latest at 13:29 UTC with the `DOCS-009` notes.
  `releases/latest/download/appcast.xml` and `appcast-intel.xml` equal
  the verified feeds.
- In-app update on the kept `primary` clone, 1.7.0 (34) to 1.8.0 (35):
  set up with the helper, update consent, `example.com` and Safari, and a
  schedule that started on its own with the window closed (runs
  `20261209-141019-3b2b` to `-141841-99be`); after that schedule ended,
  **Check for Updates…** offered 1.8.0, **Install Update** and **Install
  and Relaunch**, then `launch --adopt`; the bundle reads 1.8.0 (35),
  database version 23, `update-consent` reports `answered: false`, the
  website, Safari, and the schedule are kept, the helper stays enabled,
  `sync_replica_base` is empty, and a pause started after the update
  blocks `example.com` and Safari and its early end allows (runs
  `20261209-143432-14f2` to `-143654-5ef0`). The rebase onto `main` had
  changed the driver's source under the running clone, so the commands
  refused with `TOOL_OUTDATED` until the earlier file was restored in the
  worktree; `vm sync` was not used because it also copies the staged
  package.
- `store submit` sent iOS 1.8.0 (11) to App Review with automatic release
  after approval: `WAITING_FOR_REVIEW`.
- Public checks: `posato.app` names the 1.8.0 DMGs, APK, and `.deb` files;
  the limits page, the privacy policy (effective 9 December 2026), the
  Google Play and App Store pages, and the latest release answer 200.
- The `RELEASE-012` and `DOCS-009` mirror items are Done, and milestone
  `1.8.0` (no open issues) is closed.

### Closeout (2026-12-09)

- 1.8.0 counts as released on publication, as decided for 1.7
  (`user-confirmed`, 2026-12-06): iOS 1.8.0 (11) is `WAITING_FOR_REVIEW`
  with `AFTER_APPROVAL`, and Play production 1080001 is `completed` with
  Google's review not reported by the API. A rejection on either store is
  handled as a new pull request under the brief's rollback per channel.
- Every verification clone and the emulator are gone, the iCloud
  Development zone is deleted, and no relay runs. No throwaway Sparkle key
  was stored. The never-published Intel candidate 9801 and the candidates
  and logs stay in the outputs folder outside the checkout, at the
  maintainer's request; the clean clones were already deleted. No
  `machine-ledger` claim remains for the clones, the outputs folder, or
  the verification clones.
- Driver gaps met in this release, for the maintainer to queue: `db query`
  fails with `MalformedInputException` on `sync_replica_checkpoint`; `vm
  sync-fixture delete-zone` needs a running onboarded clone and says only
  that the guest is not signed in; the iCloud row is collapsed after a
  relaunch, so scenarios must expand it before **Sync with iCloud**, and
  `launch --system-log` stops capturing when a later scenario relaunches;
  the Linux chooser and `vm destroy` gaps above; `vm sync` copies the
  staged package as well as the driver.

