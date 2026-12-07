# Bounded join, phase 1: everyday sync cost independent of history

- **Review tier:** `high-risk`
- **Tier reason:** it replaces how the convergence core (ADR 0006 reduction
  and writer checkpoint) is computed and adds a local database migration. A
  projection that differs from the full reduction, or a missed durable
  change, loses or revives restrictions on every device.
- **Dependencies:** PR #258 (`sync-fast-join`); design and decisions in
  [sync-bounded-join.md](sync-bounded-join.md) (D2 option A applies here).
- **Integration group:** one pull request, phase 1 of the bounded join.
- **Authority:** maintainer decision of 2026-12-07 (`user-confirmed`, "run
  phase 1 now"); design section 4.1 of
  [sync-bounded-join-design.md](sync-bounded-join-design.md); ADR 0006.
- **Record:** [../executions/sync-bounded-join-phase-1.md](../executions/sync-bounded-join-phase-1.md)

## Outcome

A local edit and each incoming page update the replica's projection and its
durable checkpoint per operation, without reading or reducing the whole
replica, and the projection always equals a full replay of the same
operations.

## Boundaries

- No wire, format, or CloudKit schema change; one local database migration
  that adds the summary columns.
- A workspace that ever had more than 2,048 distinct domains present falls
  back to the full reduction for good (D2 option A).
- Everything PR #258 guarantees stays: a page is all or nothing, author
  sequence order within a page, staging caps, token committed only with its
  page.
- Non-goals: checkpoints (phase 2), compaction and a cheaper writer open
  (phase 3); the open still authenticates every bundle.

## Acceptance

- `AC-01` - for random valid operation sets in random delivery orders, with
  duplicates, gaps, late registrations, and histories at the domain cap, the
  incremental projection equals `SyncReducer.reduce` (property tests written
  first, failing against a stub).
- `AC-02` - after the writer opens, a local edit and an incoming page issue
  no query over the replica's row tables, and cost the same at 200 and 10,000
  accepted operations within a constant factor (tests written first).
- `AC-03` - a replica written by the previous release opens with the same
  state and gains its summary; a row changed outside a store transaction
  fails the open; a process stop inside a commit leaves the previous state.
- `AC-04` - on the test iPhone, a join of about 2,000 operations, one local
  edit, and one incoming change are measured against PR #258 and a fresh
  workspace; a Mac clone joins the phone's workspace once.

## Verification

- Common, JVM, and iOS suites; `./gradlew --no-daemon quality`.
- Test iPhone (`-t device --udid` of the test iPhone) and Mac VM clones
  `--line primary`, seeded as in the join measurement of 2026-12-07.

## Decisions or blockers

- None open. The ADR 0006 amendment the plan review required is
  `user-confirmed` (2026-12-07) and is in ADR 0006; so is the decision to
  carry the timing bound with the zero-history-queries test instead of a
  timing test.
