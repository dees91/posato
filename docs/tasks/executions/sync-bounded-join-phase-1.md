# Execution: bounded join, phase 1

- **Brief:** [../specifications/sync-bounded-join-phase-1.md](../specifications/sync-bounded-join-phase-1.md)
- **Status:** `review`
- **Review tier:** `high-risk`
- **Implementer:** Claude
- **Reviewer:** independent subagent (plan and completed change)
- **Branch:** `sync-incremental-state`
- **Updated:** 2026-12-07

## Plan

1. **Failing tests first.**
   - `ReplicaReductionTest`: seeded random histories over kinds 1-22 and
     optional kinds, several authors, withheld sequences (gaps), late
     registrations, duplicates, conflicting session starts, removals before
     and after puts, set and schedule caps, and 2,048 versus 2,049 distinct
     domains; each delivered in shuffled orders to the incremental state and
     compared with `SyncReducer.reduce` after every step.
   - Store contract: a database as the previous release left it (summary
     columns null) opens with the same snapshot and gains a summary; a row
     inserted or deleted outside a store call fails the open as corruption;
     a stop inside a commit leaves the previous snapshot readable.
   - Cost: a counting SQL driver shows zero queries over the four row tables
     for one local edit and one remote page after open (common); median time
     of a local edit and a page at 200 and 10,000 operations within a factor
     of 3 (JVM).
2. **`ReplicaReduction`** (new, `domain`): the design's section 2 state,
   mutated only under the writer's lock. Per author: registration, highest
   contiguous sequence, operations held behind a gap, released in sequence
   order when the gap fills. Per key: last-write register per (set, domain)
   with the greatest removal, greatest kind 22, ruled and ever-present bits;
   sets (removed ids, earliest and greatest put, greatest default, enabled);
   policy register; sessions (starts per id, ends); schedules (removed ids,
   earliest and greatest put, skips, ends, break minimum, break ends).
   `materialize()` rebuilds only the parts an operation touched. It switches
   to `SyncReducer.reduce` over every accepted operation for good when more
   than 2,048 distinct domains were ever present (no refusal is possible at
   or below that, since one needs 2,048 holders and a new domain), or on a
   repeated (author, sequence), which the store forbids.
3. **Projection.** `SyncProjection.audit` leaves the projection; it gains
   `domainCapacityRefused` and `applicableSessionStartIds`, the only two facts
   its consumers read (`PolicyReconciler`, terminal-expiry validation).
   `SyncReducer.reduceWithAudit` keeps the audit for reducer tests.
4. **Snapshot.** The maps and the set of `SyncReplicaSnapshot` become
   persistent (`kotlinx.collections.immutable`), so a step adds in
   O(log n) and comparing two snapshots that share a base walks only what
   differs. A page carries its delta (accepted, staged, unstaged) instead of
   diffing maps. `RemoteAuthorIndex` reads the reduction's author table and
   keeps only the page's additions.
5. **Writer.** Holds the reduction and publishes `(checkpoint, projection)`
   as one volatile value for readers outside the lock. Every commit path,
   including the cancellation reconciliation, adopts through one function.
   The adopted snapshot is always the old checkpoint or the commit's
   expected one, so the delta is the commit's own operations; the writer
   freezes when the reduction's operation count differs from the
   checkpoint's.
6. **Store.** Migration 19 adds `summary_revision`, `content_rows`, and
   `content_digest` to `sync_replica_state`: the row count and the sum
   modulo 2^256 of SHA-256 over each row's tagged canonical bytes (accepted
   and staged operation bytes, pending and terminal-expiry ids), and the
   revision they were computed at. The store caches the snapshot it last
   read or committed with its summary; a call reads the state row only,
   uses the cache when every field matches, and otherwise reads every row
   as today. A mutation's summary delta counts only rows that really change
   (an expiry already marked, an id already gone). A mutation writes its
   rows and the new summary in one transaction guarded by the expected
   revision; the cache is set only after the transaction returns. The
   storage scan moves to full reads. The open reads every row, recomputes
   the summary, fills it when absent or computed at an older revision (a
   downgraded release), and fails closed on any other difference.
   `SqlSyncReplicaStore` takes the crypto provider for SHA-256.
7. **Docs.** The ADR 0006 amendment the plan review required, proposed
   `agent-delegated` for the maintainer; sync wiki topic; one wiki-log
   entry at closeout.
8. **Device.** Test iPhone and a Mac clone `--line primary`; seed about
   2,000 operations, measure the join on #258 and this branch, one local edit
   and one incoming change against a fresh workspace, and one Mac-clone join
   of the phone's workspace; clean up.

## High-risk plan review

- **Verdict:** changes-required (independent subagent, 2026-12-07); the
  equivalence argument and the switch condition held.
- **Required, resolved in the plan:**
  - R1 a summary delta counted rows that did not change (`INSERT OR IGNORE`
    of an expiry marked again, a delete of an id already gone), so the next
    open would fail closed: deltas come from rows that change; tests mark
    and acknowledge twice.
  - R2 no test covered a commit adopted only through the cancellation
    reconciliation: writer tests for a cancelled remote page and local edit
    after the durable commit and for an ambiguous result, plus the count
    guard.
  - R3 the applicable session starts were not in the property test: compared
    after every step.
  - R4 ADR 0006 must be amended (compare the durable summary; the
    projection equals the reduction from scratch); the text is proposed in
    the record below for the maintainer, since an `agent-delegated` text may
    not enter the ADR.
- **Recommended taken:** persistent projection collections updated per
  operation, a session-heavy cost history, cache key over every state-row
  field, a stale-summary revision for a downgraded release, persistent hash
  maps, open after removal in one process.

## Result

- **Reduction.** `ReplicaReduction` keeps the design's per-key state and is
  the writer's only reducer; `SyncReducer` stays the reference and the
  fallback past 2,048 distinct domains or on a repeated (author, sequence).
- **Writer.** A `CheckpointView` owns the reduction and publishes the
  checkpoint with its projection. Every commit path, the reconciliation of
  a cancelled or ambiguous commit included, adopts through
  `CheckpointView.adopt` with that commit's operations; a count that differs
  from the checkpoint's freezes the writer. `RemoteAuthorIndex` answers from
  the reduction plus the page's own additions, and a page carries the
  bundles it accepted, so no step walks the history.
- **Store.** Migration 19 and the summary as planned. A call reads the state
  row and uses the cached snapshot while every field matches and the summary
  is current; `open` always reads, checks, and summarizes every row. The
  storage scan runs with full reads only.
- **Contract change.** A row changed outside the store while the state row
  stays the same is now found at the next open instead of the next call: two
  contract tests that tampered rows inside one process now reopen, and the
  test of a different snapshot at the same revision passes that snapshot to
  the commit instead of deleting rows behind the store.
- **Deviation.** The planned JVM timing test was not added: a deterministic
  counting test (`SyncWriterHistoryCostTest`, zero queries over the replica
  row tables for two local edits and a 100-bundle page after a 2,000
  operation history) carries the bound, and timing was measured once
  instead (below).

## Tests

- `ReplicaReductionTest`: 600 seeded histories over five profiles (mixed,
  sets and schedules, sessions and facts, caps, windows), one withheld
  operation in every third, repeats; projection fields, the whole
  projection, and the applicable session starts equal `SyncReducer` after
  every step. Cap histories of 2,048 and 2,049 distinct domains, with and
  without removals. All 3 tests failed against the stub before the
  implementation. Mutation check: 8 seeded rule breaks (set slots, schedule
  cap, break tie, greatest removal, removed-schedule facts, domain cap,
  invalid registration, default choice); three survived the first generator,
  and each fails at least one test since it gained the caps and windows
  profiles, cap histories without removals, and single-gap histories.
- `SqlSyncReplicaSummaryTest` (7): migration of a summary-less replica and
  of a schema-19 database, out-of-band insert and deletes fail the open,
  repeated expiry and acknowledgement, removal then open in one process, a
  stop inside a commit, and a replica an older release advanced. Three
  failed before migration 19, one (tampering) before the summary check.
- `SyncWriterReductionTest` (3): a remote page and a local edit made durable
  before a cancellation, and an ambiguous local commit; the projection
  equals `SyncReducer.reduce` of the stored operations, and the next page
  still applies. Two fail when the reconciliation adopts without the
  in-flight operations.
- `SyncWriterHistoryCostTest`: failed with 28 row-table queries before the
  store and writer changes.

## Completed-change review

- **Verdict:** changes-required (independent subagent, 2026-12-07); no code
  defect found.
- **Required:** R1 the amendment was in ADR 0006 while `agent-delegated`:
  moved to this record below. R2 no device run yet: the run follows.
- **Recommended taken:** a writer that froze because its reduction could
  not follow a commit no longer reports that commit as applied; a summary
  from a later revision than the rows fails the open (a new tampering case,
  which passed before the change). The amendment text now names the
  repeated-sequence replay and the later-summary refusal.
- **Recommended for the maintainer:** the timing half of `AC-02` rests on
  the query-count test and the measurement below, not a timing test.

## Local measurements (JVM, one run each, median of 21)

| History | Local edit, #258 | Local edit, this branch | Page of 2, #258 | Page of 2, this branch |
|---|---|---|---|---|
| 200 | 6.9 ms | 2.3 ms | 4.0 ms | 1.6 ms |
| 2,000 | 22.2 ms | 2.6 ms | 13.6 ms | 1.6 ms |
| 10,000 | 107.6 ms | 2.8 ms | 62.8 ms | 1.4 ms |

Open of the 10,000-operation replica: 78 ms on #258, 115 ms here (it now
hashes every row once).

## Device verification

`observed` 2026-12-07 on 014da303 (the iPhone and Mac builds of that head),
test iPhone and a Mac clone `--line primary`, test Apple Account. The zone
held no live record before the run (`stats` run `20261207-154059-97ba`: 253
deletions). The clone linked and imported 480 and then 1,000 websites in
replace mode: 1,962 accepted operations, all published.

| Fresh iPhone join, 1,962 operations | #258 (ad97afc3) | This branch |
|---|---|---|
| Press to last page | 28.7 s | 22.5 s |
| First fetch to last page | 24.9 s | 18.8 s |
| Network (sum of fetches) | 17.0 s | 16.9 s |
| Local time between pages | 7.9 s, 0.03 s rising to 0.98 s | 1.9 s, flat near 0.04 s (one 1.25 s) |
| Runs | `20261207-161807-a1f8` | `20261207-161904-b20a` |

Both joins read 23 pages and ended in "completed its latest sync attempt".
After the join, a new set with one website on the iPhone (`20261207-162114-7fcb`)
appeared on the clone at its next exchange (the clone exchanged only when its
menu opened, about 10 minutes later). A set made on the clone
(`20261207-163507-2f07`) reached the iPhone at its next fetch, which came
only with the next launch (`20261207-164152-aa99`: 3 changed records 2 s
after the launch); a foreground iPhone did not fetch on its own in the
6 minutes before.

Cleanup: the iPhone uninstalled (`20261207-164554-5544`), the clone's
workspace removed in one press (`20261207-164555-4fb4`), `stats` 0 live
records and 2,224 deletions (`20261207-164821-098a`), `delete-zone`
`zone-deleted` (`20261207-164848-10d2`, next link not before 17:03:54 CET),
`stats` `zone-absent` (`20261207-164854-5849`), the clone destroyed.

## Proposed ADR 0006 amendment (`agent-delegated`, awaiting confirmation)

The plan review required this amendment. An `agent-delegated` text may not
enter the ADR, so it waits here. When the maintainer confirms it, it moves
into ADR 0006 verbatim, before the TARGETS-013 section. The design is in
[the bounded-join design](../specifications/sync-bounded-join-design.md),
section 4.1.

- **Supersedes.**
  - "applicable domain operations are reduced from scratch in ascending
    global total order whenever the complete applicable operation set
    changes", and "reduced from scratch" or "recomputed from scratch" in the
    pause set and schedule amendments, now read: the projection must equal
    that reduction from scratch; a replica may maintain it incrementally.
  - "Before preparing any later mutation, the writer compares durable state
    with that checkpoint" now reads: the writer compares the durable summary
    with that checkpoint, below. The writer's in-memory checkpoint still
    holds the exact retained accepted-operation bytes, author sequence
    state, and durable HLC/exhaustion state.
- **Incremental reduction.** Every rule except the domain cap keeps a
  per-key summary that is order-insensitive and idempotent: last-write and
  greatest-removal registers, greatest kind 22, remove-wins and grow-only
  sets, earliest and greatest puts, the earliest break, starts per session,
  and per author the contiguous sequence with the operations held behind a
  gap. A refusal at the domain cap needs 2,048 held domains and another one,
  so while at most 2,048 distinct domains were ever present in applicable
  operations no order reaches it; once more were, or when an (author,
  sequence) repeats, which a replica never stores, the replica derives its
  projection by the full ordered reduction for good.
- **Durable summary.** The replica state row also holds a summary: the row
  count and the sum modulo 2^256 of SHA-256 over each accepted, staged,
  pending, and terminal-expiry row's tagged canonical bytes, with the
  revision it was computed at. Each store mutation is guarded by the
  expected revision and commits its rows, the new revision, and the new
  summary in one transaction. A store call compares the state row (context,
  revision, HLC/exhaustion, progress, and summary) with the snapshot it last
  committed or read, and reads and compares every row when it differs.
  Every open reads every row, recomputes the summary, fills it when absent
  or computed at an older revision (an older release advanced the replica),
  and fails closed on any other difference, a summary from a later revision
  included. A transaction is atomic, so an unchanged revision still proves
  the absence of an ambiguous commit. A row changed outside a store
  transaction while the state row stays the same is detected at the next
  open, not before (`R-02`).
- **Unchanged.** Wire bytes, validation order, staging caps, atomic apply,
  and every reduction rule.
