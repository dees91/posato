# Execution: `RELEASE-013`

- **Brief:** [Verify and publish Posato 1.9.0](../specifications/release-013-release-1-9.md)
- **Status:** `active`
- **Review tier:** `high-risk`
- **Implementer:** Claude, under the maintainer's release mandate
- **Reviewer:** independent agents (plan and completed change)
- **Branch:** `release-013-release-1-9`
- **Updated:** 2026-12-17

## Plan

Revision 1. `releasing.md` steps 1 to 8 with the brief's differences:

1. **Open:** brief, this record, draft pull request with milestone `1.9.0`,
   the mirror item In Progress; the plan review before any candidate.
2. **R:** `MARKETING_VERSION = 1.9.0`, Android `versionName` 1.9.0, and
   `docs/releases/1.9.0-appcast-notes.txt` from the `DOCS-010` head
   (`4f511508`); tags fetched; `./gradlew quality iosSwiftTest` in a clean
   clone of R (`verifyCheckpointReleaseGate` included).
3. **Candidates** from one clean clone of R, claimed in `machine-ledger`,
   with `HEAD` equal to R and an empty `git status --porcelain` recorded
   before each build: arm64 and x86-64 feeds (build 36); iOS build 12
   (archive, export, inspect with `aps-environment` `production`,
   validate, upload); Android digit 1 (APK and AAB signed and checked);
   the Intel verification candidate (candidate channel, Rosetta switch,
   throwaway key, loopback feed). Each output is copied out and hashed
   before the next build. Both `.deb` files and the x64 MSI from workflow
   dispatches on R; the arm64 MSI in the Windows guest from a clean clone
   of R. Host checks of both DMGs (no Rosetta switch, no verification
   seam); `store prepare` for six locales from the `DOCS-010` head, rerun
   to `unchanged`; `play upload --track internal` with the notes and map.
4. **CloudKit schema:** an index-free import of the four Posato types into
   Development (no reset), re-exported and diffed; the iCloud line below
   proves the notice on it; then the maintainer deploys it in the Console
   and a Production export shows both signal types with no index.
5. **Matrix**, at most two guests, never a Linux and a macOS clone
   together, run ids per line:
   - `primary`, arm64 DMG: Gatekeeper, `vm onboard`, update consent,
     `flow whats-new --expect absent`; Safari chosen through `--process
     PosatoMacOSHelper` (`QUALITY-019`); a manual pause with `observe`
     (the subdomain list of `websites.md`, `TARGETS-014`); `proxy-gap
     --expect no-gap` while the set changes (`MACOS-025`); a schedule that
     starts and ends with the window closed (clock moved); the daily-limit
     scenarios with **Close now** (`TARGETS-015`); `website-row-menu-desktop.json`
     (`DESIGN-007`); `faq.json` and the "?" address (`HELP-003`); History.
   - `primary`, replacement: 1.8.0 set up (helper, two sets, Safari, a
     schedule, consent), `vm install --replace` with the 1.9.0 DMG, `flow
     whats-new --expect shown`, then after a relaunch `--expect absent`;
     database 23 to 25, data, schedule, and helper kept; a pause blocks.
   - `ventura`: Intel DMG Gatekeeper, the Intel notice, nothing after Quit;
     the verification candidate: setup, a blocking pause, a scheduled start.
   - Test iPhone (in the iCloud line): a Debug build of `v1.8.0` with state,
     the Debug build of R installed over it, `flow whats-new --expect shown`
     then `absent`, data kept; `daily-limit-session-ios.json`,
     `website-row-menu-ios.json`, `website-rule-sheet-ios.json`,
     `faq-ios.json`, the core flow.
   - iCloud, Development builds of R (`--verification-seams` Mac, Debug
     iPhone) and of `v1.8.0`, the test iPhone and one `primary` clone at a
     time; zone `stats` before and `delete-zone` after:
     1. W1, the Mac writes: clone M1 (R) links; `pause-sets-notice-desktop.json`,
        `pause-sets-desktop.json`; set `Base`; M1 imports 150 domains and
        writes by version alone (`sync_checkpoint_writing` attempt day,
        `stats`); a fresh `v1.8.0` iPhone with a local schedule joins from
        it (`merged=true` in its system log) and authors a set.
     2. R installed over that iPhone (the iPhone upgrade above), then
        `SYNC-027` latency both ways; `SYNC-028`: a pause started and ended
        early on M1 shows the notice on the iPhone with Posato in the
        background; `TARGETS-015`: a window opened on one device shows on
        the other. Removal on both, M1 destroyed.
     3. W2, the iPhone writes: clone M2 (`v1.8.0` seams package) links and
        imports 150 domains (gate closed), destroyed keeping the workspace;
        the iPhone (R, fresh) joins by the walk, authors, and logs
        `WRITTEN`; a fresh M3 (`v1.8.0`) joins from it (one merged
        checkpoint row). Removal on both, `delete-zone`.
   - Linux clone, arm64 `.deb`: an upgrade from 1.8.0 with two sets and a
     schedule (one `posato 1.9.0`, the `resolver.conf` stop hook, data
     kept), `flow whats-new --expect shown`; onboarding of a fresh install;
     a pause: `linux check routing --expect present` with a subdomain, the
     chosen application ended; **End session early** and `--expect
     absent`; `faq.json`; it creates the folder workspace.
   - Android emulator `posato-android`, signed APK: an upgrade from the
     1.8.0 APK with state, `flow whats-new --expect shown`; About 1.9.0; a
     pause answering `127.0.0.1` for a website and a subdomain and covering
     Clock, released after the end; the daily limit; joins the folder.
   - Windows clone: the 1.8.0 arm64 MSI with state upgraded in place by
     the 1.9.0 arm64 MSI (one Posato, the service on the new binary, data
     kept), `flow whats-new --expect shown`; a pause with `windows check
     routing --expect present` and `filters --expect present`, absent after
     an early end; it joins the folder; uninstall leaves nothing.
   - Folder sync between the release builds: a pause and a daily-limit
     window from one device reach the others; a Mac (replaced 1.9.0) joins
     with a code from the phone.
   - Before publication: a fresh `primary` clone with 1.8.0 set up and a
     schedule shown to start on its own, kept for step 7.
6. Completed-change review, then the go (`agent-delegated`); merge
   `DOCS-010` with the dates, then this pull request; the tag rule; Play
   listing and promote; the GitHub Release with ten assets compared byte
   for byte; both public feeds; the in-app update 1.8.0 to 1.9.0 with
   What's new once; `store submit` after the Console deploy; public checks
   (site, help, blog, limits, privacy); the mirror and the milestone.
7. The closeout follows at once in a separate pull request.

## Decisions

- `user-confirmed` 2026-12-17: the release mandate in the brief.
