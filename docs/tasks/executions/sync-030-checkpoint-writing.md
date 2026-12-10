# Execution: `SYNC-030`

- **Brief:** [../specifications/sync-030-checkpoint-writing.md](../specifications/sync-030-checkpoint-writing.md)
- **Status:** `blocked`
- **Review tier:** `high-risk`
- **Implementer:** Claude
- **Reviewer:** independent subagent (plan and completed change)
- **Branch:** `sync-030-checkpoint-writing`
- **Updated:** 2026-12-10

## Plan

1. **Builds.** Current code: an iOS Debug build (`I-main`) and a
   `--verification-seams` Mac package (`D-main`), version 1.8.0. The same
   with `MARKETING_VERSION = 1.9.0` set locally and never committed
   (`I-1.9`, `D-1.9`). Tag `v1.8.0` in a temporary detached worktree, its
   own driver building `I-1.8` (an iOS Debug build of the release code;
   its gate is closed without the switch, as in the release).
2. **Workspace 1: the Mac writes** (zone absent first, `stats`).
   1. A `D-1.9` clone without either switch links the empty zone with one
      set of 3 websites (4 operations, not due).
   2. A fresh `I-1.8` iPhone joins by the walk and authors one website
      (`w1-a`): log `GATED`.
   3. The Mac relaunched with `POSATO_VERIFICATION_COMPACTION=1` (no
      writing switch) compacts: `db query` shows the base row and no
      attempt day yet. Then it imports 150 domains (replace); a later pass,
      gate open by version alone, writes (attempt day and horizon in
      `sync_checkpoint_writing`, chunks in `stats`). The writer had
      compacted before the seal (`AC-04`).
   4. The `I-1.8` iPhone receives the 150 domains past the chunks without
      "Sync needs attention", then authors `w1-b` after the checkpoint;
      the Mac receives it (`AC-03` feed, mixed versions).
   5. The iPhone reset; a fresh `I-1.8` install joins: `merged=true`, and
      shows `w1-a`, `w1-b`, and the import (`AC-03` join).
   6. The iPhone reset; a fresh `I-main` install, launched with the
      compaction switch, joins: `merged=true`, `w1-b` present, timed, then
      `local compaction: COMPACTED` (`AC-01`).
   7. Removal on the Mac, `stats` after it and before `delete-zone` (heads
      and chunks gone), the iPhone reset, `delete-zone`, `zone-absent`.
3. **Workspace 2: the iPhone writes** (after `nextLinkNotBefore`).
   1. A `D-main` clone without the writing switch links and imports 150
      domains: no writing row (gate closed at 1.8.0). Destroyed with
      `--keep-workspace`, as phase 2b did.
   2. A fresh `I-main` install without the switch joins by the walk and
      authors `w2-a`: `GATED`, own author recorded.
   3. `I-1.9` installed over it, data kept, launched without any switch
      (the App Store upgrade from 1.8 to 1.9), authors `w2-b`: `WRITTEN`,
      retiring the first incarnation (`AC-02`, `AC-05` iOS).
   4. A fresh `D-main` clone joins: one merged checkpoint row, `w2-a` and
      `w2-b` present, timed from the link (`AC-02`).
   5. Removal from the iPhone (the writer), `stats` before `delete-zone`,
      the clone destroyed, `delete-zone`, `zone-absent`.
   Every build's version is read from its installed bundle before its leg;
   `Version.xcconfig` is reverted before the final tip and `quality`.
4. **1.9.0 decision** (`AC-05`): `verifyCheckpointReleaseGate` with the
   local 1.9.0 version; steps 2.3 and 3.3; then a reading of what else
   follows the version: the Production schema (chunks reuse the bundle
   record type), folder desktops (gate open, `UNSUPPORTED`), Android (no
   gate value), and devices on 1.7.x and earlier (design 4.3 release-note
   line).
5. **Fixes.** Any defect: a failing regression first (testing policy),
   then the fix, then the affected leg again.
6. **Docs.** Sync wiki topic (correct the phase 2b iPhone legs entry: they
   passed on 2026-12-08 on the #263 head, as its record shows) and one log
   entry; the verify skill's sync map where the legs taught something;
   `releasing.md` if 1.9.0 needs a step.

## High-risk plan review

- **Verdict (first review):** changes-required (independent subagent,
  2026-12-10). No Critical findings.
- **Required, resolved in the plan:** R1: the iPhone writer's first
  launch was already switched on, so it would write in its first
  incarnation and never retire one; now a 1.8.0-version incarnation
  authors first and a 1.9.0 build installed over it writes (step 3.3).
  R2: a walk joiner that never authored logs `NOT_AUTHORED`, not `GATED`;
  the `I-1.8` iPhone now authors (2.2). R3: the mixed-version case (a
  1.8.0 author before and after a 1.9 checkpoint) was missing; steps 2.2,
  2.4 to 2.6.
- **Recommended, taken:** the compacted base is shown before the writing
  pass; `stats` after removal and before `delete-zone`, with the iPhone
  removing in workspace 2; the 1.9.0 decision covers schema, folder,
  Android, and older releases; each build's version read before its leg.
- **Verdict (second review):** approved on `849a0785`. Recommended:
  name an observable for the retirement in step 3.3 or drop the claim
  (taken: the iPhone's database is not readable and the merged
  checkpoint's authors are not stored on the Mac, so retirement stays
  proven by the phase 2b tests, not by this run); take the "no attempt
  day" query right after the compaction pass and record which pass wrote
  (taken).
- **Optional, noted:** a Release-configuration `v1.8.0` build (not taken
  unless cheap: the gate code is identical); a helper re-approval prompt
  after the version change (answered with `vm prompt`).

## Result

- **Stale premise.** The roadmap row and the sync wiki topic call the
  phase 2b iPhone legs open, but the phase 2b record shows both passed on
  2026-12-08 on the #263 head (runs `20261208-115703-460a` to
  `20261208-123145-52bf`). They ran before compaction (#265) and
  `SYNC-027` (#264), so this row repeats them on the current code; the
  wiki entry is corrected at closeout.
- **1.9.0 beyond the version (pending device evidence).** With
  `MARKETING_VERSION = 1.9.0` set locally, `verifyCheckpointReleaseGate`
  passes (tag `v1.8.0` skips `PSC1`), and the Mac package carries
  `jpackage.app-version=1.9.0`. Devices on 1.7.x or earlier stop
  receiving once any 1.9 device writes (design 4.3), and `releasing.md`
  has no step for the release note "Update Posato on your other devices
  to keep them in sync."

## Completed-change review

- **Verdict:** pending

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| Pending | | |

## Blockers and accepted risks

- Disk below the 20 GB reserve (run `20261210-140733-a3bd`): cleared on
  2026-12-10 by the maintainer, who freed another project's caches.
- **Blocked (2026-12-10): the test iPhone's UI automation.** Workspace 1
  started: a 1.9.0 seams clone linked with a set of 3 websites (runs
  `20261210-142044-c9b8` to `20261210-142137-429c`, 6 accepted, no write);
  the `v1.8.0` build installed on the iPhone (version 1.8.0 read from the
  device). Its onboarding run failed (`20261210-142203-a1fb`, the test
  runner killed while preparing), the next run returned
  `DEVICE_AUTOMATION_LOCKED` (`20261210-142729-6e3a`), and `doctor -t
  device --udid <test iPhone>` reports `device.automation` missing,
  "locked or waits for its XCTest passcode" (`20261210-142918-3089`).
  Clearing condition: the maintainer unlocks the phone and enters the
  XCTest passcode. Cleanup done: Posato uninstalled from the iPhone, the
  workspace removed (`20261210-143035-3818`, 7 changes all deleted,
  `20261210-143108-b354`), `delete-zone` (`20261210-143116-acac`), clone
  destroyed.

## Final

- **Status:** `blocked`
- **Outcome:** blocked on the test iPhone's XCTest passcode
