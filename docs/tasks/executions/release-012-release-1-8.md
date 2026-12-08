# Execution: `RELEASE-012`

- **Brief:** [Verify and publish Posato 1.8.0](../specifications/release-012-release-1-8.md)
- **Status:** `in-progress`
- **Review tier:** `high-risk`
- **Implementer:** Claude, under the maintainer's release mandate
- **Reviewer:** independent agents (plan and completed change)
- **Branch:** `release-012-release-1-8`
- **Updated:** 2026-12-08

## Plan

Revision 1. `releasing.md` steps 1 to 8 with the brief's differences:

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
   mapping, and `play status` read back.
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
     the data read before and after the first open; the core flow on R.
   - iCloud, development builds of R (a seams package on the Mac), the
     test iPhone and one `primary` clone, never two Macs, in this order:
     `vm sync-fixture stats` on the zone first (a clean zone, or
     `delete-zone`); clone M1 `flow icloud link`;
     `pause-sets-notice-desktop.json`, then `pause-sets-desktop.json`; the
     iPhone joins from a fresh install (`onboarding-sync-consent-ios.json`,
     `launch --system-log`); `SYNC-027` latency in both directions, at
     least three changes each way, both apps live; a pause started on the
     Mac is enforced on the iPhone and one started on the iPhone on the
     Mac; M1 seeds at least 100 accepted operations (`flow import --mode
     replace`), then writes a checkpoint with `vm sync-fixture checkpoint`
     (stats before and after); the iPhone's system log shows no checkpoint
     written without the switch. M1 is destroyed with `--keep-workspace`
     while the iPhone stays linked, so the workspace and its checkpoint
     outlive it (`agent-delegated`: the only way to give a second, fresh
     Mac the same workspace while one Mac line exists). A fresh clone M2
     links in one press and joins from the checkpoint (the merged
     checkpoint in its database, join time recorded), its
     `sync_checkpoint_writing` shows no attempt; `SYNC-027` latency again
     between M2 and the iPhone. Then the iPhone presses **Remove
     workspace** once on the long history (`IOS-008`), M2 finishes its
     removal; the iPhone links again in one press (its sweep reads the
     long history) and M2 links in one press (`SYNC-022` Mac link after a
     removal); M2 presses **Remove workspace** once (`SYNC-022` Mac
     removal) and the iPhone finishes its own; a fresh iPhone reinstall
     joining from the checkpoint is run if the first join did not read it.
     `vm sync-fixture stats` after, and `delete-zone` so no checkpoint
     chunks remain in the test zone.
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
   - Folder sync between release builds: a pause started on one device is
     enforced on the others, and `SYNC-027` latency between two live
     folder devices is noted.
   - Before publication, a fresh `primary` clone with 1.7.0 set up (helper,
     website, application, schedule, consent) and a schedule shown to
     start on its own, kept for step 7.
5. Completed-change review, then the go (`agent-delegated` under the
   mandate), merge, tag, `play listing` and `play promote` to production,
   the GitHub Release with ten assets compared byte for byte, both public
   feeds, the in-app update 1.7.0 to 1.8.0, `store submit` with automatic
   release, public checks, the mirror, and the milestone.
6. The closeout follows at once in a separate pull request.

## Decisions

## Result
