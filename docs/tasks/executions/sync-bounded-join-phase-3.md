# Execution: bounded join, phase 3

- **Brief:** [../specifications/sync-bounded-join-phase-3.md](../specifications/sync-bounded-join-phase-3.md)
- **Status:** `ready-for-review`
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
| Provenance label of the ADR and threat-model text | Recommended | Kept as the brief requires; listed for the maintainer's review; confirmed by the maintainer on 2026-12-08 |
| Repeated self-check after `DIVERGED` | Optional | Declined: none observed; a later change can back off |
| Stale pruning KDoc | Optional | Fixed |
| ADR wording of the retired list | Optional | Equivalent in practice; kept |
| `OVER_BOUND` also reports a structural failure | Optional | Declined: both leave the rows in place |

Affected verification after the corrections: `:shared:detekt`,
`:shared:ktlintCheck`, `:shared:jvmTest` passed.

## Result

- A replica compacts after a completed pass into one MAC-authenticated base
  (`sync_replica_base`, migration 22) and keeps only the rows of the last
  8 days, held, optional, staged, and pending rows, and merged checkpoints.
- Removed sets and schedules keep no puts or websites in the mergeable
  state, so the liveness and schedule rebuilds also stop growing.
- Tests written first and shown failing against a stubbed
  `compactReplica` and the old reduction (10 of 19 failed), then passing:
  `ReplicaCompactionTest` (16), the removed-set case in
  `ReplicaReductionTest`, and the shared pruning comparison now in
  `PruningHistory.kt`.

## Measurements (`AC-04`)

JVM, file-backed SQLite through `SqlSyncReplicaStore`, one author, an
operation every 30 minutes (websites over a pool of 300, a session start
and end every 10 operations), the default policy (8-day window, 200 rows),
median of five writer opens after two warm-ups, file size after `VACUUM`.
A temporary harness, not committed.

| Operations | Open before | Open after | Rows before / after | Row bytes before / after | Base | File before / after | Compaction |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 10,000 | 76 ms | 5 ms | 10,001 / 384 | 5.0 MB / 0.19 MB | 34 KB | 7.7 MB / 0.66 MB | 124 ms |
| 30,000 | 209 ms | 4 ms | 30,001 / 384 | 15.0 MB / 0.19 MB | 34 KB | 22.4 MB / 0.66 MB | 264 ms |

The application does not run `VACUUM`: SQLite reuses the freed pages, so
the file stops growing but does not shrink.

## Verification

- `./gradlew --no-daemon quality`: passed on `b1428237` (detekt and ktlint
  fixes after a first run); after the review corrections `:shared:detekt`,
  `:shared:ktlintCheck`, and `:shared:jvmTest` passed on `b3096f71`. After
  the rebase onto `main` with phase 2b merged (`c7a07ead`), the full
  `./gradlew --no-daemon quality` passed on `dfb8a431`, and after the
  rebase onto SYNC-027 (`edd0cf89`, no conflicts) on `fac0664a`.
- Devices, first round: `--line primary` Tart clones with a `--verification-seams`
  package, CloudKit Development, the test Apple Account. No peer golden VM
  exists on this host (`vm create --line peer`: `VM_UNAVAILABLE`), so the
  second device was a second primary clone while the compacted clone was
  shut down and set aside, then booted again.

| Step | Result | Runs |
|---|---|---|
| Zone before | `zone-absent` | `20261208-025814-559d` |
| Clone A launched with `POSATO_VERIFICATION_COMPACTION=1`, a set of 3 websites, links | linked; 0 accepted rows, 0 pending, one base row (842 bytes), horizon 30 days behind | `20261208-025841-79b0`, `20261208-025923-3152` |
| A relaunched with the switch, authors a new set | opens, publishes (0 pending), compacts again (later base clock) | `20261208-030303-884f`, `20261208-030311-476a`, `20261208-030331-86d0` |
| Clone B joins | sync completed; holds `Work` and `AfterCompaction` (authored by A after compaction and relaunch) | `20261208-030606-0896`, `20261208-030643-dabd` |
| B authors set `FromPeer`, publishes, its clone destroyed keeping the workspace | 0 pending | `20261208-030651-b68e`, `20261208-030659-15c3` |
| A booted again, relaunched with the switch | receives `FromPeer`, "Latest sync attempt completed", compacts the new rows (0 accepted) | `20261208-031136-8c23`, `20261208-031139-814e`, `20261208-031140-e68c` |
| Removal and cleanup | removal clears the base and state rows; stats 10 changes, 0 live; `delete-zone`, then `zone-absent`; clone destroyed | `20261208-031150-8b06`, `20261208-031225-fd63`, `20261208-031230-d818`, `20261208-031234-c910`, `20261208-031241-52f4` |

- The two-clone runs above came first, while the test iPhone refused
  automation. Two iCloud devices are verified as the test iPhone and one
  Mac clone (maintainer decision of 2026-12-07), so the runs below on
  `fac0664a` are the device evidence for `AC-05`.

| Step (test iPhone and one `--line primary` clone, `fac0664a`) | Result | Runs |
|---|---|---|
| Zone before | `zone-absent` | `20261208-142659-29a2` |
| Mac launched with the switch, two sets (5 websites), links | 0 accepted rows, 0 pending, one base row (1,037 bytes) | `20261208-142709-2291`, `20261208-142739-6d36`, `20261208-142820-6c50` |
| Mac relaunched with the switch | opens | `20261208-142822-0ffd` |
| Test iPhone: `doctor` | `device.automation` ok | `20261208-142922-1089` |
| Fresh install on the iPhone (launched with the switch) joins in onboarding | joined, 57 s for the whole onboarding scenario; shows the Mac's `Work` and `Study` | `20261208-142935-6f3e`, `20261208-142939-70b9`, `20261208-143043-eb59` |
| iPhone to Mac: `FromPhone` saved on the iPhone | on the compacted Mac within a second of the save finishing; the Mac compacted again (0 accepted, later base clock) | `20261208-143054-5327`, `20261208-143126-5f99` |
| Mac to iPhone: `FromMac` saved on the Mac | on the iPhone within 6 s | `20261208-143134-cec8`, `20261208-143144-4d50`, `20261208-143150-ab1b` |
| Cleanup | Mac removal (`not linked`); Posato uninstalled from the iPhone; 13 changes, 0 live; `delete-zone`; `zone-absent`; clone destroyed; no system log reader; the phone lease released | `20261208-143203-74b6`, `20261208-143238-fdcb`, `20261208-143241-bd78`, `20261208-143246-624c`, `20261208-143252-6e89` |

- End state: workspace removed, zone absent, clones destroyed, Posato not
  installed on the test iPhone.
- Review correction `644c8dd0` writes the compaction outcome on the sync
  diagnostic line (`local compaction: <outcome>`). The same pair, both
  launched with the switch, was run again on that commit:

| Step (test iPhone and one `--line primary` clone, `644c8dd0`) | Result | Runs |
|---|---|---|
| Zone before | `zone-absent` | `20261208-152920-42a6` |
| Mac with a set of 2 websites links | 0 accepted rows, 0 pending, one base row (772 bytes) | `20261208-152932-27ca`, `20261208-152939-0db9`, `20261208-152948-7b1b`, `20261208-153033-81db` |
| Fresh install on the iPhone joins in onboarding | joined; the iPhone's system log reads `local compaction: COMPACTED` after the join's completed pass | `20261208-153037-d5c9`, `20261208-153048-ac4e`, `20261208-153052-aa00`, `20261208-153055-bdd4` |
| iPhone to Mac: `FromPhone` | on the Mac, which compacted again (0 accepted, later base clock); the iPhone logged `NOT_DUE`, then `COMPACTED` | `20261208-153158-55f1`, `20261208-153244-c011` |
| Mac to iPhone: `FromMac` | on the iPhone within 20 s | `20261208-153248-caa5`, `20261208-153310-5a18` |
| Cleanup | Mac removal (`not linked`); Posato uninstalled from the iPhone; 8 changes, 0 live; `delete-zone`; clone destroyed | `20261208-153318-3449`, `20261208-153353-5588`, `20261208-153356-a0b1`, `20261208-153404-7e1d`, `20261208-153412-61bf` |

## Decisions taken under the overnight mandate

The maintainer confirmed every decision below on 2026-12-08.

- A MAC-authenticated local base rather than self-signed checkpoints
  (every device compacts, no signer, no change to the token or writing
  rules).
- The 8-day row window, the 200-row minimum, and the 30-day pruning
  margin.
- Removed sets and schedules keep no puts or websites (ADR 0006
  **Evaluation** amended).
- The clock-forward residual recorded instead of bounded.
- The ADR 0006 local compaction amendment and the threat-model note as
  `user-confirmed` (2026-12-08, accepted by the coordinator under the
  maintainer's overnight mandate; confirmed by the maintainer on 2026-12-08).
