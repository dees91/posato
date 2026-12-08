# Bounded join, phase 2a: a new device joins from a checkpoint

- **Review tier:** `high-risk`
- **Tier reason:** it adds an encrypted, signed format element (`PSC1`
  checkpoint chunks), merges state that no operation history backs, and
  commits a CloudKit change token that another device wrote. A wrong merge or
  token loses or revives restrictions on every device that joins.
- **Dependencies:** phase 1 (#260) and #258 on `main`; spike S1 (design
  section 9); decisions D1-D6 (`user-confirmed` 2026-12-07, option A each).
- **Integration group:** one pull request; release N of the design (reader).
- **Authority:** maintainer decision of 2026-12-07 (`user-confirmed`, "faza
  2a start"); design sections 4.2-4.4 and 5-9 of
  [sync-bounded-join-design.md](sync-bounded-join-design.md); ADR 0006 and
  ADR 0007 with their amendments; threat model `T-02`, `T-03`, `T-06`,
  `T-14`.
- **Record:** [../executions/sync-bounded-join-phase-2a.md](../executions/sync-bounded-join-phase-2a.md)

## Outcome

A fresh iPhone or Mac whose workspace has a checkpoint reaches the current
state in a few seconds on a good connection, whatever the length of the
history, and falls back to today's walk when no checkpoint is usable.

## Boundaries

- Reads checkpoints on iOS and the Mac companion, joins from one, uses one
  when a stored token expired (D5), and always skips `PSC1` chunks in the
  feed. No Production schema change; one local database migration.
- The shipped product never writes a checkpoint (D1: the writer ships one
  release later). Verification writes real checkpoints through a
  verification seam of seams-enabled Mac packages only.
- Domain capacity uses reduction version 2 for every replica (D2).
- Non-goals: the writing policy, pruning, retirement (phase 2b); local
  compaction (phase 3); the folder transport; the removal walk.

## Acceptance

- `AC-01` - for random histories, a checkpoint of any prefix merged into an
  empty replica, then the remaining operations in any order, gives the
  projection of the full reduction (version 2 above 2,048 domains); merging
  is commutative, associative, and idempotent (tests written first).
- `AC-02` - a tampered, truncated, reordered, foreign-workspace, wrong-key,
  over-bound, or non-canonical checkpoint, and one whose covered sequence
  lacks its author's signed operation, is rejected before any merge; golden
  vectors agree on the JVM and iOS (tests written first).
- `AC-03` - the token is committed only with the merged state; a stop inside
  the merge commits nothing; an expired or unusable checkpoint token falls
  back to the walk from the empty token (tests written first).
- `AC-04` - on the test iPhone and a fresh Mac clone, a workspace of about
  2,000 operations joins from a checkpoint in a few seconds, against `main`
  at the same history; a `main` build meets the checkpoint as the design
  states.

## Verification

- Common, JVM, iOS, and both Swift suites; `./gradlew --no-daemon quality`.
- Test iPhone (`-t device --udid` of the test iPhone) and Mac clones
  `--line primary`, seeded as in the join measurement of 2026-12-07, with
  `vm sync-fixture stats` before and after and the device log once.

## Decisions or blockers

- The ADR 0006, ADR 0007, and threat-model text stays `agent-delegated`
  until the maintainer accepts it before publication.
