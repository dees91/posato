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
   labelled `agent-delegated`; the maintainer accepted both
   (`user-confirmed`, 2026-12-06).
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

- Implemented as planned. Deviation: `MailboxPort.clearRemovalResumeState`
  stays, because the folder transport uses it to drop its seen-file cache;
  the Apple adapters clear both checkpoints there, which the store
  transaction already did.
- Tests written first and shown failing against stubs: `ResumableRemovalTest`,
  `SqlRemovalResumeStoreTest`, and the rewritten Mac adapter tests (35 of 56
  red). The iOS adapter tests followed the adapter change; 3 of them fail
  when the adapter stops passing the stored token (mutation check). Mac tests
  that pinned the 10-pass cap or kept a checkpoint after an unknown outcome
  were rewritten to the new rules. The remaining Mac loop cases now run
  through the common loop and overlap `ResumableRemovalTest`; they stay as
  the Mac payload checks of the same rules.
- `observed` (syslog on the test iPhone): the removal read the fixture's
  history in 3 pages of 62, 21, and 4 deleted-record entries (plus 3 changed
  records) and verified in a fourth, so deleted entries batch under the
  larger limit. The history held about 90 entries at that time, fewer than
  the 212 of the morning; the reason is `open`.
- Relaunch in the middle of a link (`AC-02`) was not driven: a link now
  takes about 4 s on the iPhone, too short to interrupt. The resume across a
  new adapter is covered by the iosTest and common cases above.

## Completed-change review

- **Verdict:** changes-required (independent subagent, 2026-12-06), resolved.
- **Critical or Required findings:** the skill page, wiki topic, and log
  claimed one press for every link and removal, while one Mac removal took
  two.
- **Resolution:** the claims now name the observed paths and the open Mac
  case. Recommended findings taken: the clearing rule says "a token repeated
  within one pass", the record states that the Mac loop cases stay as
  payload checks, a Swift test pins that a removal or sweep pass returns no
  token after an account change (it fails when the guard returns the token),
  and the port KDoc says the Apple adapters drop all positions.
- **Advisory findings:** do not let the pull request merge before the
  maintainer accepts the ADR 0007 amendment and the `T-14` clause.

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| `main` baseline, iPhone link (diagnosis) | 2 presses: 100 pages in 44 s then "didn't finish", 112 pages in 49 s then linked | runs `20261206-203352-1c3b`, `20261206-204217-70a6` |
| `main` baseline, Mac link | 6 presses over about 3.5 min | run `20261206-203606-4c8b` |
| `main` baseline, iPhone removal | 2 presses | run `20261206-205011-a3c8` |
| Branch `bbb3aea0`, test iPhone link | pass: 1 press, linked 3.7 s after the tap | run `20261206-215629-eddb` |
| Branch `bbb3aea0`, test iPhone removal | pass: 1 press, removed 4.4 s after confirming; 4 fetches | run `20261206-215851-12bd` |
| Branch `bbb3aea0`, Mac link in Tart VM `primary` | pass: 1 press in each of 3 links; linked 4.9 s after the tap | runs `20261206-220235-b803`, `20261206-220616-261b`, `20261206-221209-9811` |
| Branch `bbb3aea0`, Mac removal in Tart VM | 1 press in 3 of 4 removals; the first took 2 (no app log captured, cause `open`) | runs `20261206-220458-9ddd`, `20261206-220823-d8f2`, `20261206-221127-11cf`, `20261206-221221-46a5` |
| End state | pass: iPhone and Mac not linked; `sync_removal_resume` and `sync_bootstrap_state` empty on the Mac; schema version 19 | runs `20261206-220452-17db`, `20261206-221422-65a3` |
| Head `3434df89`, test iPhone link | pass: 1 press in each of 2 links; the second linked 83 s after the tap (against 3.7 s at `bbb3aea0`, cause `open`); the first run's wait text was wrong, its screenshot shows the link | runs `20261206-230922-ce56`, `20261206-231548-8f9d` |
| Head `3434df89`, test iPhone removal | pass: 1 press in each of 2 removals; removed 4.5 s and 4.8 s after confirming | runs `20261206-231437-99ad`, `20261206-231729-ce29` |
| Head `3434df89`, Mac link in Tart VM `primary` | pass: 1 press in each of 3 links (one by `vm onboard`) | runs `20261206-232413-0a1d`, `20261206-232738-64d7` |
| Head `3434df89`, Mac removal in Tart VM | 1 press in 2 of 3 removals; the 2-press one followed a link whose flow returned while its first sync still ran (`hypothesis`); after waiting for **Sync now** to enable, 1 press | runs `20261206-232340-19ed`, `20261206-232639-a316`, `20261206-233016-167a` |
| Head `3434df89`, end state | pass: iPhone not linked and Posato uninstalled; Mac not linked, `sync_removal_resume` and `sync_bootstrap_state` empty; clone destroyed | run `20261206-233054-9b1d` |
| `jvmTest`, `iosSimulatorArm64Test`, `iosSwiftTest`, companion `swift test` | pass | local |
| `./gradlew --no-daemon quality` | pass on `7f7416b2` (after fixing a SwiftLint file length, swift-format, Detekt line length, and ktlint import order) | local |

## Blockers and accepted risks

- Accepted: the `AppleBootstrap.flight` lock is held through a long link, up
  to the 20-minute ceiling.
- Remaining limit (`inferred`): a new device joining after years still reads
  the consume path one record per round trip; a measurement follows as a
  separate task.

## Final

- **Status:** `ready for review`; the maintainer accepted the ADR 0007
  amendment and the `T-14` clause (`user-confirmed`, 2026-12-06).
- **Open:** the cause of the one 2-press Mac removal; the smaller fixture
  history (about 90 entries against 212 in the morning); the long-history
  join measurement, a separate task.
