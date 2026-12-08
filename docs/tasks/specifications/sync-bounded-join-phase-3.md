# Bounded join, phase 3: local compaction

- **Review tier:** `high-risk`
- **Tier reason:** compaction deletes accepted replica rows on every
  device. A wrong cut loses restrictions or revives old sessions on the
  compacting device and on every device that later joins from its
  checkpoints; a crash or a check that rejects the compacted form stops
  sync on that device (`CORRUPTION` at open).
- **Dependencies:** phase 2b (#263, writer) merged first; decision D4
  option A (`user-confirmed` 2026-12-07: compaction is local only, the
  iCloud zone keeps every bundle).
- **Integration group:** one pull request.
- **Authority:** overnight mandate of 2026-12-07 (`user-confirmed`,
  decisions delegated to the coordinator); design sections 3 (C1), 4.4,
  and 8 of [sync-bounded-join-design.md](sync-bounded-join-design.md);
  ADR 0006 "Bounded-join incremental reduction amendment" and
  "Bounded-join checkpoint amendment" (**Entries**, **Merge**, **Covered
  operations**, **Evaluation**); threat model `R-02`.
- **Record:** [../executions/sync-bounded-join-phase-3.md](../executions/sync-bounded-join-phase-3.md)

## Outcome

Opening a replica, its summary check, and the liveness and schedule
rebuilds cost what the current state holds, not every operation ever
accepted: a replica replaces the stored rows its state covers with one
compacted base, and operations it covered that arrive again stay covered
duplicates.

## Boundaries

- Local only: no wire, record, or CloudKit schema change; nothing is
  published or deleted from a zone.
- Facts may be left out only where ADR 0006 **Evaluation** allows it:
  nothing an evaluation at an instant `t >= H - 24 h` reads.
- Merged checkpoint rows, held, staged, pending, and optional-kind rows
  stay.
- Non-goals: the removal walk, retirement in the local base, the folder
  transport's own checkpoints.

## Acceptance

- `AC-01` - for random histories compacted at random points, the
  projection after compaction and reopening equals a full replay of the
  original history except for facts no evaluation reads, and every
  evaluation (session candidate, schedule facts, breaks, windows) at
  `t >= H - 24 h` matches, also after late operations (tests first).
- `AC-02` - a crash during compaction leaves the old or the new replica;
  a tampered, truncated, or foreign base fails the open; a stored merged
  checkpoint is still checked at open; workspace removal clears the base.
- `AC-03` - an existing replica of 10,000 operations compacts at its first
  eligible pass; covered operations delivered again are not stored; a
  replica above 2,048 domains keeps its capacity outcome; a replica that
  replays refuses to compact.
- `AC-04` - JVM measurement of open time and stored bytes at 10,000 and
  about 30,000 operations before and after.
- `AC-05` - a compacted Mac clone keeps syncing both ways with a second
  device after a relaunch.

## Verification

- Common, JVM, iOS, and both Swift suites; `./gradlew --no-daemon quality`.
- Mac clones `--line primary` with the verification switch; the test
  iPhone when its automation is available.

## Decisions or blockers

- ADR text is written as `user-confirmed` (2026-12-08, accepted by the
  coordinator under the maintainer's overnight mandate; confirmed by the
  maintainer on 2026-12-08) and listed in the pull request.
