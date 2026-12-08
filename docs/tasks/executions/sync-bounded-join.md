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

Spike S1, run 2026-12-07 after the maintainer's decisions below:

`observed`: a change token written on one device works on the other, in
both directions; a token from a deleted and recreated zone fails as expired.
Details in [design section 9](../specifications/sync-bounded-join-design.md#9-spike-s1-result).

Evidence: Mac seam runs `20261207-143659-93a6` (first attempt, cold
CloudKit, timed out), `20261207-145032-54f8` (read of the iPhone token),
`20261207-145050-3835`, `-145056-621b`, `-145104-bd22` (recreate control),
`20261207-145117-beef`, `-145123-5c29` (cleanup); iPhone runs
`20261207-143850-8163` and `20261207-145018-04eb` (CloudKit system log and
the app's own output file). Throwaway code in a detached worktree, removed;
its diff is kept outside the repository. The product zone `PosatoSyncV1`
was only read (its `stats`: 253 deletions, no live record, unchanged).
Cleaned: spike zone deleted (`zoneNotFound` confirmed), Posato uninstalled
from the test iPhone, clone `posato-run-primary` destroyed, disk lease
released.

The design step itself ran no live spike; it used the `stats` evidence in
design section 1.

## Decisions

`user-confirmed` (2026-12-07), option A each; phase 1 runs now, spike S1 in
parallel:

- **D1** checkpoints as `PSC1` chunks in bundle records; reader one release
  before writer; pre-reader releases stop receiving.
- **D2** full replay in phase 1 for a workspace that ever exceeded 2,048
  distinct domains; the end-state rule (reduction version 2) from release N,
  with the stated N-1 window.
- **D3** the token from the checkpoint (S1 succeeded), with the walk from
  the empty token as fallback and the token age recorded.
- **D4** local compaction only.
- **D5** an expired token loads the newest checkpoint.
- **D6** the forged-checkpoint residual is accepted as an extension of `R-01`.

Mac-to-Mac joins are never verified (no `peer` golden): the second iCloud
device is always the test iPhone paired with a Mac VM clone.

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
