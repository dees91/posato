# Execution: bounded join, phase 1

- **Brief:** [../specifications/sync-bounded-join-phase-1.md](../specifications/sync-bounded-join-phase-1.md)
- **Status:** `active`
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
    ADR 0006 for the maintainer.
- **Recommended taken:** persistent projection collections updated per
  operation, a session-heavy cost history, cache key over every state-row
  field, a stale-summary revision for a downgraded release, persistent hash
  maps, open after removal in one process.
