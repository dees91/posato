# Execution: `SYNC-030`

- **Brief:** [../specifications/sync-030-checkpoint-writing.md](../specifications/sync-030-checkpoint-writing.md)
- **Status:** `active`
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
      set of 3 websites (4 operations, below the 100 that make writing
      due).
   2. A fresh `I-1.8` iPhone joins by the walk (log `GATED`).
   3. The Mac relaunched with `POSATO_VERIFICATION_COMPACTION=1` (still
      without the writing switch) compacts (base row), then imports 150
      domains (replace). Its first due pass, gate open by version alone,
      writes (attempt day and horizon in `sync_checkpoint_writing`; chunks
      in `stats`): right after the compaction (a base counts as 200
      operations) or after the import. Either way the writer had
      compacted, so the seal includes its base (`AC-04`).
   4. The `I-1.8` iPhone receives the 150 domains past the chunks in its
      feed without "Sync needs attention" (`AC-03`, feed).
   5. The iPhone reset; a fresh `I-1.8` install joins: `merged=true`
      (`AC-03`, join) and shows both sets.
   6. The iPhone reset; a fresh `I-main` install, launched with the
      compaction switch, joins: `merged=true`, timed, then `local
      compaction: COMPACTED` (`AC-01`).
   7. `I-1.9` installed over it, data kept, launched without the switch,
      one edit: the log reads `allowed=true` (`AC-05`, iOS).
   8. Removal on the Mac, the iPhone reset, `delete-zone`, `zone-absent`.
3. **Workspace 2: the iPhone writes** (after `nextLinkNotBefore`).
   1. A `D-main` clone without the writing switch links and imports 150
      domains: no writing row (gate closed at 1.8.0). Destroyed with
      `--keep-workspace`, as phase 2b did.
   2. A fresh `I-main` install launched with
      `POSATO_VERIFICATION_CHECKPOINT_WRITING=1` and the compaction switch
      joins by the walk, authors one website, relaunches with both
      switches, authors again: `WRITTEN` in its log (`AC-02`).
   3. A fresh `D-main` clone joins: one merged checkpoint row, the
      iPhone's websites, timed from the link (`AC-02`).
   4. Removal, iPhone reset, `delete-zone`, `zone-absent`, clone destroyed.
4. **1.9.0 decision** (`AC-05`): `verifyCheckpointReleaseGate` with the
   local 1.9.0 version; steps 2.3 and 2.7; then a reading of what else
   follows the version (release notes for devices on 1.7.x and earlier,
   design 4.3).
5. **Fixes.** Any defect: a failing regression first (testing policy),
   then the fix, then the affected leg again.
6. **Docs.** Sync wiki topic (correct the phase 2b iPhone legs entry: they
   passed on 2026-12-08 on the #263 head, as its record shows) and one log
   entry; the verify skill's sync map where the legs taught something;
   `releasing.md` if 1.9.0 needs a step.

## High-risk plan review

- **Verdict:** pending

## Result

- Pending.

## Completed-change review

- **Verdict:** pending

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| Pending | | |

## Blockers and accepted risks

- None yet.

## Final

- **Status:** `active`
- **Outcome:** pending
