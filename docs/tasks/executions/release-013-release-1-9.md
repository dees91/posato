# Execution: `RELEASE-013`

- **Brief:** [Verify and publish Posato 1.9.0](../specifications/release-013-release-1-9.md)
- **Status:** `active`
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

## Decisions

- `user-confirmed` 2026-12-17: the release mandate in the brief.
- `agent-delegated`: the Intel verification candidate is built in the
  shared clean clone of R, after the release outputs are copied out, as in
  1.8, instead of a second clone (disk).
