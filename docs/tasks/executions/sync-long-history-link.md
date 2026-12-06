# Execution: one press links or removes with a long iCloud history

- **Brief:** [../specifications/sync-long-history-link.md](../specifications/sync-long-history-link.md)
- **Status:** `active`
- **Review tier:** `high-risk`
- **Implementer:** Claude
- **Reviewer:** independent subagent (plan and completed change)
- **Branch:** `sync-long-history-link`
- **Updated:** 2026-12-06

## Evidence before the change

`observed` (2026-12-06, `main`, test iPhone and `primary` Tart VM, test Apple
Account): the zone has no `workspace` record and a change history of more
than 212 pages with one deleted-record entry each, because every fetch asks
for one result per page. A fresh **Sync with iCloud** press on the iPhone
reads at most 100 pages (`MAX_REMOVAL_CALLS` 10 calls of
`deletePagesPerCall` 10 pages) and ends "Sync with iCloud didn't finish."
(run `20261206-203352-1c3b`); a second press in the same process linked
(`20261206-204217-70a6`), but the resume token lives in the Swift provider's
memory, so a relaunch starts at the first page. **Remove workspace** on the
iPhone needed a second press (`20261206-205011-a3c8`). The Mac link sweep
keeps `RemovalBudget.Capped` (10 passes) and needed 6 presses over about
3.5 minutes (`20261206-203606-4c8b`). The link failure message has no next
step.

Who reaches it: the slow path needs a **Remove workspace** on a zone with a
long history followed by a fresh link, which ordinary users rarely do. The
development test account hits it far more often, after hundreds of link and
remove cycles; its zone is reset with `vm sync-fixture delete-zone`, which a
separate driver pull request fixes.

## Plan

1. **Common resume loop.** Move `PassGovernor` from `jvmMain` to the common
   `feature/sync/mailbox` package; it keeps only 64-bit FNV-1a digests of
   checkpoints (a collision costs at most one pass counted as no progress).
   Add `ResumableRemoval`, the one loop both adapters use. It reads the saved
   checkpoint, runs passes while the budget allows, and saves each new
   checkpoint. A pass ends one of three ways:
   - `Ended(result, keepCheckpoint)`: only `Retryable` without a token keeps
     the checkpoint; every other outcome, including `UnknownOutcome` and
     `AccountChanged`, clears it;
   - `Advanced(checkpoint)`: work remains after a new token, including a
     retryable end that carries one (the iOS page bound, or a 1-byte
     verify-phase token); an empty or malformed checkpoint clears and ends the
     press as unknown;
   - `Lost` (companion exchange died): no progress, the next pass resumes
     from the same checkpoint.

   A cancellation propagates without touching the store (R3). A rejected
   checkpoint (`invalidCursor`, a malformed token, or the repeated-token
   guard) ends the press as unknown and clears it; the next press starts from
   the beginning of the history (R1). The existing single restart from an
   empty token after `changeTokenExpired` inside one pass stays: deletion is
   idempotent and a restarted verify phase rescans the whole zone.
2. **Persistence.** `RemovalResumeStore` port with `SqlRemovalResumeStore`:
   table `sync_removal_resume` (operation 1 or 2 as primary key, 32-byte
   binding, checkpoint of 1 to 16,385 bytes) in `SyncBootstrap.sq`, migration
   `18.sqm` (it runs on every host). A read under another binding, or of a
   length the operation cannot carry (16,385 for delete, 16,384 for sweep),
   drops the row and returns nothing. Database errors read as no checkpoint
   and never fail a pass. `SqlBootstrapStore.commitEstablished` and
   `clearEstablished` delete all checkpoints in their transaction (R2), so
   `MailboxPort.clearRemovalResumeState` and its implementations go.
   `MemoryRemovalResumeStore` serves tests.
3. **Mac.** `MacOsMailboxAdapter` drops its in-memory continuations and runs
   the common loop over the SQL store, wired in `DesktopFolderSyncBindings`
   with the database and its dispatcher. An empty checkpoint payload is
   malformed.
4. **iPhone.** The Swift provider stops holding tokens:
   `deleteWorkspaceRecords(binding, resumeToken)` and
   `sweepBundlesIfAnchorMissing(binding, resumeToken)` return a pass object
   with the status and the next token; `resetRemovalResumeState` goes. The
   account, generation, and postflight guards keep returning no token.
   `IosMailboxAdapter` runs the common loop over the SQL store (wired in
   `IosFolderSyncBindings`) and honors the budget, replacing
   `MAX_REMOVAL_CALLS`. The Swift traversal, its page bound per call, the
   token format, and phases stay. Accepted: a generation mismatch from a
   concurrent cancelled call reads as unknown and clears the checkpoint,
   which costs one traversal that the speed-up makes short.
5. **Link budget.** `BootstrapMissingAnchorPhase` passes
   `RemovalBudget.WhileProgressing()`. `RemovalBudget.Capped`, its governor
   branch, and the port's default argument go.
6. **Enumerate-only fetch.** A second backend method, `enumerateChanges`,
   next to the unchanged `fetchChanges`:
   - iOS `CloudKitMailboxBackend` and `CloudKitMailboxLiveBackend`;
   - Mac companion `CloudBackend` and `CKCloudDatabase`.

   It builds the same `CKFetchRecordZoneChangesOperation` with
   `resultsLimit = 100` and `desiredKeys = []`, and returns only each changed
   record's name and type, the token, and `moreComing`, never a record or its
   fields, so the consume path cannot use it by type. Only the delete
   traversal (including its verify phase) and the sweep call it (iOS
   `MailboxStore`, companion `DeletePass`). The consume path
   (`MailboxStore.fetchChanges`, companion `CloudStore.fetchChanges`) keeps
   `fetchChanges` with `resultsLimit = 1`. The traversals read only the type
   and name, the anchor gates use `fetchRecord`, and deletes go in chunks of
   100, so nothing they need is missed. Whether deleted-record entries batch
   under the larger limit is not stated in Apple's documentation (`open`); it
   is measured on the fixture zone as the branch's press duration against the
   `main` baseline.
7. **Copy.** `sync_icloud_retryable` reads "Sync with iCloud didn't finish.
   Choose Sync with iCloud to try again." in all six locales. No `DESIGN.md`
   change (R5): it does not quote the string, and the iPhone removal row
   keeps no note (`workspaceRemovalResumes` stays false on iOS).
8. **Tests first, failing.** Only failures E2E cannot show: a relaunch
   resume is a timing difference, an account switch cannot be driven, and the
   keep and clear rules need injected outcomes.
   - `SqlRemovalResumeStoreTest` against the real schema: reopen round trip
     of a 16,385-byte checkpoint, another binding dropped, a sweep checkpoint
     too long for its operation dropped, `commitEstablished` and
     `clearEstablished` clear;
   - `ResumableRemovalTest` in commonTest over `MemoryRemovalResumeStore`:
     a new loop over the same store resumes (relaunch); `Retryable` without a
     token and a cancellation keep the checkpoint; unknown, account changed,
     and malformed clear it; three passes without progress end the press; it
     continues past ten passes while progressing;
   - iosTest: a new `IosMailboxAdapter` over the same store passes the stored
     token to the provider, and the provider statuses map to pass outcomes
     (incomplete, retryable with and without a token, unknown);
   - the Mac adapter tests keep the payload and mapping checks and move the
     loop checks to `ResumableRemovalTest`; Swift tests move to explicit
     tokens. No test checks which fetch a path calls; the types prevent the
     leak and E2E measures the speed;
   - the schema-history test covers migration 18.
9. **Authority text (R4).** The persisted checkpoint changes accepted text:
   ADR 0007's record-based removal amendment traverses "from an empty token",
   its bootstrap section says no further zone state is persisted, and `T-14`
   lists the removal controls. An ADR 0007 amendment ("resumable history
   traversal", 2026-12-06) and a `T-14` clause land in this pull request,
   labelled `agent-delegated`. Maintainer acceptance is an open decision that
   blocks merge.
10. **E2E** per the brief: cite the `main` runs above; on the branch, link
    with one press on the iPhone, relaunch mid-way if it is still slow
    enough, remove with one press, link the Mac in a Tart VM with one press;
    record press counts and durations, and end each run unlinked. Then
    review, `quality`, closeout, wiki topic and one log entry.

## High-risk plan review

- **Verdict:** changes-required (independent subagent, 2026-12-06), resolved
  as follows before implementation.
- **Critical or Required findings:**
  - the "never restart" rule contradicted the kept restart after an expired
    token;
  - the relaunch resume could pass vacuously and had no iOS test;
  - a test of which fetch a path calls would only check wiring;
  - the ADR 0007 and `T-14` change was an open decision, not "none".
- **Resolution:** steps 1, 6, 8 and 9 above. Recommended findings taken:
  retryable with a token is progress, `clearRemovalResumeState` and `Capped`
  go, the loop is tested once in common code, the generation-mismatch cost is
  recorded, an empty Mac payload is malformed.

## Result

- pending

## Completed-change review

- **Verdict:** pending

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| pending | | |

## Blockers and accepted risks

- Accepted: the `AppleBootstrap.flight` lock is held through a long link, up
  to the 20-minute ceiling.
- Remaining limit (`inferred`): a new device joining after years still reads
  the consume path one record per round trip; a measurement follows as a
  separate task.

## Final

- **Status:** `active`
