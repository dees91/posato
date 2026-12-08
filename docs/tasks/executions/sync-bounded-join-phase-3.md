# Execution: bounded join, phase 3

- **Brief:** [../specifications/sync-bounded-join-phase-3.md](../specifications/sync-bounded-join-phase-3.md)
- **Status:** `in-progress`
- **Review tier:** `high-risk`
- **Implementer:** Claude
- **Reviewer:** independent subagent (plan and completed change)
- **Branch:** `sync-local-compaction`
- **Updated:** 2026-12-08

## Plan

1. **Representation: a compacted base, not a checkpoint.** One new table,
   `sync_replica_base` (migration 22), holds at most one row: the horizon
   `H`, the replica's durable clock at compaction `C0`, the base state, and
   a MAC. The state reuses the checkpoint state encoding
   (`encodeStoredCheckpointState`): the authors as the signed bundle of
   each applied author's highest contiguous operation, and the entries; no
   retired authors, no carried or optional bundles, an empty token. It is
   not a `MergedCheckpoint`: it is never published, does not count as a
   known checkpoint for writing (`newestMergedHorizon`), does not change
   the token logic (`usesCheckpointToken`, the D5 `held` check), and does
   not need a signer, so every device compacts, also one whose process has
   not authored.
2. **Authentication.** HMAC-SHA-256 directly under the workspace key over
   the domain string `app.posato.sync.replica-base.v1`, the context, `H`,
   `C0`, and the stored state bytes, as checkpoint head names are derived
   (no separate HKDF step). Every writer open checks it (O(state)), so a
   fact in the base needs workspace-key possession like a fact in a row
   (`R-01`); deleting the base row or restoring an older one stays local
   tampering (`R-02`), caught by the content summary only when accidental.
3. **What a compaction drops.** In one store transaction: every accepted
   row that is applied (its author not blocked, its sequence at most the
   contiguous prefix), not an optional kind, not pending, and whose clock's
   time is at most `H - 8 days`; every terminal-expiry row whose session
   the compacted replica no longer holds; the previous base, replaced. The
   revision advances once with the new content summary (a new row tag 6
   for the base). Kept: rows of the last 8 days (so the writing rule's
   count of operations since the newest known checkpoint, at most 7 days
   back, stays exact), held, optional, staged, and pending rows, and every
   merged checkpoint row.
4. **The base state.** `H` is the smaller of the wall clock and the
   greatest clock's time, as for a written checkpoint. The entries are the
   reduction's export pruned with `pruneCheckpointEntries(H)`, the same
   rule and window as phase 2b (occurrence facts before the UTC day of
   `H` minus 9; old sessions but the two greatest eligible ones). No
   retirement: every applied author stays, so its later or repeated
   operations meet their key and covered sequence. The new base is
   exported from a reduction that already merged the old one, so it
   replaces it. A base above the checkpoint state bound (512 KiB) is not
   written and the rows stay.
5. **When.** At the end of a pass that ended `COMPLETED`, after checkpoint
   writing, with that pass's writer: nothing pending, the reduction
   consistent and not replaying a repeated sequence, and at least 200
   droppable rows. Any failure leaves the pass's status alone; an
   uncertain commit freezes the writer as every commit does, and the next
   pass reopens it. Local only, so no release gate. Every platform that
   runs `AppleSync` compacts (iOS, Mac, and the folder transport on
   Android, Linux, and Windows), since the writer is shared.
6. **Self-check before commit.** The compacted snapshot's reduction is
   built as an open would build it; its projection must equal the current
   one in every field except the session starts, quarantined sessions, and
   occurrence facts that pruning may leave out, its session candidate at
   the wall clock must be equal, and every occurrence fact dated from the
   UTC day of `H` minus 9 must be equal. Otherwise nothing is committed.
   The writer then adopts that reduction, so memory shrinks too.
7. **Open.** `reduction()` merges the merged checkpoints, then the base,
   then applies the rows. The open check adds: the base MAC and structure
   (empty retired, carried, optional, and token; `C0` at least the
   greatest clock; `H` at most the greatest clock's time); the base's
   author keys join the checkpoint keys for author histories and staging;
   `C0` and the base's greatest clock join the clock-reachability lower
   bound (fewer rows would otherwise shrink the upper bound below the
   durable clock); the terminal-expiry check uses the reduction as today.
8. **Covered duplicates.** Unchanged code: a dropped operation delivered
   again is at or below its author's covered sequence with the base's key,
   so it is not stored; a later operation continues the author's prefix.
9. **Removed sets and schedules** (liveness and schedule rebuilds): the
   mergeable state drops the puts and website registers of a removed set
   and the puts of a removed schedule, and ignores later ones; a removed
   id still excludes them from the caps. Checkpoint entries then carry no
   put of a removed set or schedule (ADR 0006 **Entries** amended).
10. **Existing replicas.** Migration 22 only adds the table; a replica of
    an earlier release compacts at its first eligible pass.
11. **Verification switch.** `POSATO_VERIFICATION_COMPACTION=1` sets the
    window to zero and the minimum to one row, honored only where the
    checkpoint-writing switch is (debug iOS binary, Mac seams package), so
    a device run can compact rows just written.
12. **Tests first** (E2E cannot produce years of history or crash a
    transaction on demand): property tests against `SyncReducer` over
    random histories and compaction points, late operations and late
    conflicting starts after compaction, reopen, re-compaction; the store
    transaction rolled back by a failing statement; tampered, truncated,
    and foreign-context bases; merged checkpoint still opened and checked;
    removal clearing; a 10,000-operation fixture compacting and reopening;
    covered redelivery not stored; above 2,048 domains; replaying refuses;
    a writer that compacted still seals a checkpoint that a joiner opens.
13. **Docs.** ADR 0006 amendment (local compaction, base MAC, removed
    puts), threat model note at `R-02`, design section 8, the sync wiki
    topic, one log entry.
14. **Devices.** Two Mac clones `--line primary` with the seams package
    and the switch (the test iPhone refuses automation, see the
    coordinator's note; one `doctor -t device` attempt, no retry loop): A
    links and seeds, compacts after a pass (base row and fewer rows in its
    database), relaunches, and keeps syncing both ways with B. Cleanup:
    removal, `delete-zone`, `zone-absent`, clones destroyed.

### Plan amendments after the plan review

- **R1.** The base's `retired` list holds exactly the authors its entries
  name that are not among its authors (an author a merged checkpoint
  retired); the open check requires every retired author to be named.
- **R2.** `CheckpointView.adopt` swaps in the compacted reduction when the
  base changes, and the compaction sets `inFlightReduction` around its
  commit, so a cancelled commit that landed adopts it.
- **R3.** With a base and no known checkpoint, the writing rule counts the
  base as 200 operations, so a compacted device without a known checkpoint
  stays due.
- **R4.** Dropped terminal-expiry rows are computed on the compacted
  reduction (merged checkpoints, the new base, the kept rows), and the
  self-check runs the full open check (`isAuthenticatedBy`) on the
  compacted snapshot before anything is committed.
- **Recommended 1.** The base's horizon lags `N` (the smaller of the wall
  clock and the greatest clock) by 30 days; the 8-day row window is
  measured from `N`.

## High-risk plan review

Independent plan review (subagent, 2026-12-08), verdict "changes
required". The worktree already held the data-layer scaffolding when the
review ran; the reviewer checked that code too.

| Finding | Class | Decision |
| --- | --- | --- |
| R1 base without retired authors fails to encode after a merged checkpoint with retirement | Required | Fixed (retired list, test) |
| R2 adopt rejects the compacted reduction; cancelled commit freezes | Required | Fixed (swap on base change, `inFlightReduction`, test) |
| R3 writing rule never due after compaction without a known checkpoint | Required | Fixed (base counts 200) |
| R4 expiry rows computed on the wrong reduction; self-check not the open check | Required | Fixed (compacted reduction, `isAuthenticatedBy` in self-check, test) |
| Rec 1 wall clock ahead then corrected | Recommended | Accepted: 30-day pruning margin |
| Rec 2 threat model notes (covered equivocation, older base) | Recommended | Accepted: threat model and ADR residuals |
| Rec 3 base in residue and storage checks | Recommended | Residue: done; storage types: the new table's own `CHECK` constraints enforce them |
| Rec 4 extra tests | Recommended | Added: zero rows then mutation, nothing to drop, merge after token expiry, retired author, expiry held by a merged checkpoint. Not added: the late conflicting start residual (documented in the ADR) |
| Opt 1 capacity case may never compact if the pass is not completed | Optional | Accepted as is: compaction follows only a completed pass; the writer-level test shows a compaction above 2,048 domains keeps the outcome |
| Opt 2 local markers of pruned sessions | Optional | Declined, out of scope |
| Opt 3 downgrade fails on schema version | Optional | Recorded in the ADR residuals |

## Completed-change review

Independent completed-change review (subagent, 2026-12-08) of `d96bafca`.
No Critical finding.

| Finding | Class | Decision |
| --- | --- | --- |
| Clock set more than 30 days ahead, compaction, clock set back loses facts of the days between | Required | The ADR claimed too much; corrected, and the residual is recorded in the ADR and the threat model. No device-independent time source exists to bound `N`; a session that ended before the forward time is already treated as expired by the terminal local expiry |
| `adopt` detects a new base by identity | Recommended | Fixed: structural comparison |
| Self-check compares sessions only through the candidate at the wall clock | Recommended | Fixed: also compares the eligible starts whose mandatory end is after `H - 72 h` |
| Random test never has the wall clock behind the greatest clock | Recommended | Fixed: the wall clock is now up to 2 days behind or ahead |
| Cancelled checkpoint merge on a compacted replica; SQL reconcile after a landed commit | Recommended | Not added: the identity fix removes the path, and the SQL stop tests cover the transaction |
| Provenance label of the ADR and threat-model text | Recommended | Kept as the brief requires; listed for the morning review |
| Repeated self-check after `DIVERGED` | Optional | Declined: none observed; a later change can back off |
| Stale pruning KDoc | Optional | Fixed |
| ADR wording of the retired list | Optional | Equivalent in practice; kept |
| `OVER_BOUND` also reports a structural failure | Optional | Declined: both leave the rows in place |

Affected verification after the corrections: `:shared:detekt`,
`:shared:ktlintCheck`, `:shared:jvmTest` passed.
