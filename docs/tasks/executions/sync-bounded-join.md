# Execution: bounded join (step 2, design)

- **Brief:** [../specifications/sync-bounded-join.md](../specifications/sync-bounded-join.md)
- **Status:** `active`
- **Review tier:** `high-risk`
- **Implementer:** Claude
- **Reviewer:** independent subagent (plan)
- **Branch:** `sync-bounded-join`
- **Updated:** 2026-12-07

## Plan

1. Read the join measurement, PR #258 at `ad97afc3`, ADR 0006 and 0007 with
   their amendments, the threat model, the sync wiki topic, and the reducer,
   writer, store, and native page collectors.
2. Decide which evidence a spike can add in this step; record it.
3. Write the design, the proposed ADR and threat-model text, and this record.
4. Independent plan review; resolve Critical and Required findings; a second
   review if the design changed materially.
5. Commit locally; no push, no pull request.

## Spike

No live spike was run in this step (`agent-delegated`). The decisive open
question, whether a CloudKit change token written by one device is accepted
by another device of the same account (spike S1), needs throwaway code on
two distinct iCloud devices: the test iPhone and a Mac VM. Only one macOS
golden exists, and clones of it share one iCloud device state, so a VM-only
run cannot answer it. The design works either way (option J2 if S1 fails),
so S1 is the first step of phase 2a. Nothing was created on CloudKit, the
Development schema, a VM, or the iPhone, so nothing needed cleaning.

Existing evidence used instead (`observed`):

- `vm sync-fixture stats` read 1,970 deletion entries in 33 field-free pages
  in 23-24 s including app launch (runs `20261207-105906-c738`,
  `20261207-121734-bb57`): about 7 ms per change.
- Deletion entries seen from an empty token shrank without a zone deletion
  (212 to about 90, 2026-12-06; 3 against 197, 2026-12-07); `hypothesis`:
  CloudKit compacts change history.
- Released apps treat any non-anchor record as a bundle and stop on a payload
  that is not `PSE1`; removal and sweep delete bundle records and the anchor
  only.

Spike S1 procedure for phase 2a: a verification-seams companion in a Tart
clone fetches the zone to the end and prints its token; a Debug iPhone build
with a throwaway hook fetches from that token and reports the changes
returned, after one new record is saved; repeat in the other direction and
with a token a week old. Test Apple Account, Development only, no schema
change, the build removed from the iPhone afterwards.

## Open decisions for the maintainer

- **D1 compatibility of checkpoints.** (A) `PSC1` chunks in bundle records,
  reader one release before writer; pre-reader releases stop receiving
  (recommended); (B) checkpoints as optional-kind operations, so old releases
  keep syncing but store every checkpoint forever and the optional-kind rule
  is bent; (C) a new record type, which needs a Production schema change and
  leaves records that block old releases after their removal.
- **D2 domain capacity once 2,048 distinct domains were ever present.**
  (A) phase 1 replays fully; checkpoint-reading releases use a final-state
  rule, reduction version 2, for every release-N replica, accepting that
  release N-1 differs above the bound until the first checkpoint
  (recommended); (B) no checkpoint in such a
  workspace, its joiners walk the whole history; (C) drop the reducer cap,
  relying on the local stores' 2,048 limit.
- **D3 how a joiner reads the changes after a checkpoint.** (A) the writer's
  change token, if S1 proves it portable (recommended); (B) a creation-time
  query (Production index); (C) zone generations.
- **D4 zone compaction.** (A) none; local compaction only, last phase
  (recommended); (B) delete covered bundles after a grace period; (C) zone
  rotation.

- **D5 an established device whose token expired.** (A) merge the newest
  checkpoint and continue from its token, accepting that a forged one can add
  facts (recommended); (B) walk the history from the empty token as today.
- **D6 residual.** A forged checkpoint can hide changes from a joiner through
  its token, or leave out an author whose later operations then stay staged
  on the joiner. (A) accept as an `R-01` extension (recommended); (B) require the
  joiner to also walk the history in the background and compare.

## High-risk plan review

- **Verdict (first review):** changes-required (independent subagent,
  2026-12-07).
- **Critical or Required findings and resolutions:**
  - C1 accepted operations behind a gap were neither summarized nor carried,
    so a joiner could block that author for good: the checkpoint carries
    them, the staged bundles, and optional kinds verbatim (at most 128).
  - C2 capacity is history-dependent, so "count below cap" was not a sound
    switch, and a joiner cannot replay: the switch is the distinct
    ever-present domain count; phase 2 uses a final-state rule (D2).
  - R1 merging feed checkpoints into existing replicas let a forged covered
    sequence drop an honest author's future operations: only empty replicas
    (and expired ones, D5) merge; covered sequences need the author's signed
    operation.
  - R2 pruning window and clock skew: horizon from the state's greatest HLC,
    exact for `t >= H - 24 h`, heads ahead of the joiner's clock rejected.
  - R3 optional kinds lost: carried verbatim.
  - R4 contradictory feed handling: always skipped.
- **Verdict (second review):** changes-required; C1, R1, R2, R4 resolved.
  New Required, resolved: R-A optional kinds shared the 128 cap and only
  accumulate (own 256 KiB budget, highest understood kind recorded); R-B a
  count is not mergeable and the version-2 window was unstated (ever-present
  bit per register, window stated in D2, E1 text fixed); R-C the session
  prune could turn Concluded into None or Current (always keep the two
  greatest-order older starts; more conflicts are `R-01`).
- **Verdict (third review):** approved; two wording items applied
  (eligible older starts; the suppression claim qualified for joiners).
- **Recommended taken:** late conflict for a kept session start, schedule
  content row, phase 3 terminal-expiry check, orphan chunks, unknown head
  version, Mac per-chunk fetch, UTC day, per-chunk envelope, digest is not
  tamper protection, everyday chunk download cost, S1 scope, `peer` golden
  blocker.

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| `./gradlew --no-daemon verifyEnglishText verifyWikiLog` | pass | after the last edit |
