# Execution: bounded join, phase 2b

- **Brief:** [../specifications/sync-bounded-join-phase-2b.md](../specifications/sync-bounded-join-phase-2b.md)
- **Status:** `ready-for-review`
- **Review tier:** `high-risk`
- **Implementer:** Claude
- **Reviewer:** independent subagent (plan and completed change)
- **Branch:** `sync-checkpoint-writer`
- **Updated:** 2026-12-08

## Plan

1. **Where writing runs.** At the end of `AppleSync.runExchange`, only when
   the pass ended `COMPLETED`, under the synchronization lock, with the
   pass's writer. A new `AppleCheckpointWriting` holds the policy; the 2a
   seam keeps its own path and reuses the same save step. Writing catches
   every failure except cancellation (`runExchange` runs inside `guarded`,
   which would otherwise publish `RETRYABLE`) and never changes the pass's
   published status.
2. **Gate (D1).** `CheckpointWritingGate` in common code holds
   `READER_RELEASE = "1.8.0"` and `FIRST_WRITING_RELEASE = "1.9.0"`.
   Writing is allowed when the running application's marketing version
   (iOS `CFBundleShortVersionString`, Mac `jpackage.app-version`; absent or
   malformed means off) is at least the first writing release, or when a
   verification build is switched on: `POSATO_VERIFICATION_CHECKPOINT_WRITING=1`
   in the environment, honored on iOS only in a debug Kotlin binary
   (`Platform.isDebugBinary`) and on the Mac only in a package carrying the
   verification-seams `Info.plist` key, which release packaging refuses.
   The switch applies only to launches that pass the environment
   (`devicectl`, the driver's `launch --env`). A gate that is off does
   nothing but record the author id (step 5.1), not even a lookup. A Gradle
   check `verifyCheckpointReleaseGate`, part of `quality`, reads both
   constants from that source file and fails unless the first writing
   release is the reader release with the minor raised by one and patch 0,
   and, once `Version.xcconfig` is past the reader release, the tag
   `v<reader release>` exists and its `AppleMailboxExchange.kt` skips
   `PSC1` in the feed (`isCheckpointChunk`). Writing switches on by itself
   with the version bump of 1.9.0, cannot move earlier without failing the
   check, and the 1.9.0 release stops if 1.8.0 shipped without the reader.
   `docs/development/releasing.md` gets one step naming it.
3. **Signer.** Only a process that has authored writes: its incarnation's
   registration is applied with its key (the 2a seal refusal). No
   operation is authored for writing. Single-writer invariant: one writer
   per process (`SyncOperationCore`), one Mac process (its instance lock),
   only the app process on iOS; so an earlier incarnation can no longer
   author.
4. **Local state for writing.** Migration 21 adds two device-local tables,
   cleared with the established workspace like the last-sync row, never
   synchronized: `sync_checkpoint_writing` (workspace, last UTC day of a
   sealed attempt, horizon of the newest checkpoint this device knows) and
   `sync_own_author` (workspace, author id of each incarnation of this
   device that authored and reached a completed pass). A failure of either
   skips writing for that pass.
5. **Policy, in order.**
   1. the writer has authored: record this incarnation's author id (before
      the gate, so 1.8 incarnations can be retired by 1.9); then the gate;
      nothing pending; the signer applied with its key;
   2. the last attempt day is not today (writer's wall clock, UTC);
   3. due locally: `K` the newest known horizon (stored and every merged
      checkpoint's); due when no `K` and at least 100 accepted operations,
      or `K` older than 7 days, or at least 100 accepted operations whose
      clock is after `K`;
   4. one lookup of the head names of today back to 8 days ago (a fast
      clock's head of tomorrow neither blocks nor counts). Unsupported
      (folder): stop. Failed: stop, retry next pass. Found today's head:
      store today as the attempt day, stop. Found an older head: read its
      header; its horizon counts as known only when not more than one hour
      ahead of this device's clock; evaluate step 3 again;
   5. seal at the writer's current revision; refused: store today as the
      attempt day and stop; sealed: store today as the attempt day, save
      every chunk but the head, then the head under today's name;
   6. head saved or identical: store its horizon as known. Head in conflict
      (another device won): delete the chunks just saved, best effort. Head
      unknown or retryable: delete nothing (it may have landed). A chunk
      save that fails, or a cancellation: delete the chunks already saved,
      best effort, in a non-cancellable block. A process that dies between
      the first chunk and the head leaves chunks for removal to sweep.
6. **Pruning at seal** (design 4.2, ADR 0006 **Evaluation**). `H` is the
   smaller of the writer's wall clock and the greatest clock's time, for
   the header and for pruning. The seal leaves out: skips, occurrence ends,
   breaks, and break ends of occurrences dated before the UTC day of `H`
   minus 9 (the schedule history catches up 7 days); every session whose
   every start has its mandatory end at or before `H - 72 h`, except the
   two greatest in total order among such sessions that are not
   quarantined, with their ends (an end whose session has no start
   stays). Entries at the greatest clock, and sessions with a start there,
   are never pruned, so the greatest clock does not move. Removals, puts,
   websites, windows, defaults, and the policy are never pruned.
7. **Retirement at seal** (ADR 0006 **Retirement**). Candidates: this
   device's recorded earlier incarnations that the reduction holds, that
   are not the signer, and that have no held or staged operation; and the
   merged checkpoints' retired ids that this reduction holds no author of.
   Every candidate leaves the authors list. It is listed as retired only
   while an exported entry names it; otherwise it is dropped from both
   lists (an unnamed id has no effect on a reader, and an own earlier
   incarnation is dead), which keeps the list bounded.
8. **Deleting the loser's chunks.** `MailboxPort.deleteCheckpointChunks(
   binding, checkpointId, names)`: at most 9 names, never the anchor name,
   names only from the seal result. iOS and companion operation 14 read
   every named record first and delete only when every existing one is a
   `PSC1` chunk carrying that checkpoint identifier; otherwise they refuse
   the whole request. The folder transport answers unsupported; the
   selectable mailbox forwards. Nothing retries it.
9. **Mac join.** The companion leaves every record whose payload starts
   with `PSC1` out of an applying page, both from the bundles it returns
   and from the frame fit, so a page that held checkpoint chunks takes one
   CloudKit read instead of one per chunk. Kotlin keeps skipping `PSC1`
   too. Evidence: the 2a measurement (19.8 s, 19 reads after the lookup)
   and the frame code. Rejected: smaller chunks (a format change, more
   lookup requests), chunks before the token (they carry it), skipping by
   name (no gain over the magic).
10. **Tests first** where E2E cannot reach reliably: the writing rules with
    a fake mailbox and clock (day boundary, 7 days, 100 operations, today's
    head, a future head, loser, unknown head outcome, chunk failure,
    folder, gate, a throwing mailbox leaving `COMPLETED`); pruning by
    property (evaluation and schedule-history window at sampled
    `t >= H - 24 h`, late operations, one late conflicting start); every
    sealed checkpoint (pruned, retired, carried) passes the reader's open
    and merges into an empty replica; a joiner continuing from the token
    meets the writer's later operations as covered duplicates; a joiner
    that banks an expiry reopens; retirement and carry-forward cases; the
    gate's version boundary and the Gradle check's rules; the companion's
    page without chunks and deletion (Swift); the iOS provider's deletion
    (Swift).
11. **Docs.** ADR 0006 **Writing**, **Retirement**, **Evaluation**
    details; ADR 0007: writing records, deletion of chunks, the Mac feed,
    the gate and its verification switch; threat-model notes for chunk
    deletion, retirement carry-forward, and the gate; `releasing.md`; the
    verify skill's sync map; the sync wiki topic and one log entry.
12. **Devices.** Two workspaces in turn (each needs its own seeded
    history; head names include the workspace), at most the iPhone and one
    Mac clone linked at a time. Workspace 1: a Mac clone without seams but
    with the switch, and a seams clone without the switch, seed and sync:
    neither writes (local writing table read from the guest database); a
    seams clone with the switch links, edits, is relaunched, edits again,
    and writes (carrying a retired id); a fresh iPhone install joins
    (timed; the merge shown by its page count and log). Removal,
    `delete-zone`. Workspace 2: a Mac clone seeds and is destroyed keeping
    the workspace; the switched-on iPhone links and writes; a fresh Mac
    clone joins (timed against 19.8 s of #261, merge shown by its reads),
    then removes the workspace. `stats` before and after; cleanup.

## High-risk plan review

- **Verdict (first review):** changes-required (independent subagent,
  2026-12-08). No Critical findings.
- **Required, resolved in the plan:**
  - R1: `H` is the smaller of the writer's wall clock and the greatest
    clock's time (design 4.2), for the header and for pruning, so one
    fast-clock author does not make every checkpoint unusable.
  - R2: the schedule history reads occurrence facts up to
    `ScheduleHistory.CATCH_UP_DAYS` (7) days back, so occurrence facts are
    kept from the UTC day of `H` minus 9, and the property test reads that
    window.
  - R3: a merged retired id is carried only when this reduction holds no
    author of that id and an exported entry still names it; own retired
    incarnations likewise only while an entry names them. An unnamed id
    has no effect on a reader, so the list stays bounded.
  - R4: deletion by name takes the checkpoint identifier too; each native
    side reads every named record first and deletes only when every
    existing one is a `PSC1` chunk of that checkpoint, else refuses all.
    The names come only from the seal result.
  - R5: the writing step catches every failure except cancellation and
    never changes the pass's status; a test with a throwing mailbox.
  - R6: tests that every sealed checkpoint (pruned, retired, carried)
    passes the reader's open and merge; an exchange-level test that a
    joiner continuing from the token meets the writer's later operations
    as covered duplicates; a joiner that banks an expiry reopens.
- **Recommended, taken:** no chunk deletion after a head save with an
  unknown or retryable outcome; own author ids recorded before the gate,
  so 1.8 incarnations can be retired by 1.9; the lookup covers today back
  to 8 days ago (a fast clock's head of tomorrow neither blocks nor counts)
  and a found head's horizon counts only when not more than one hour
  ahead; the single-writer invariant stated (one writer per process
  through `SyncOperationCore`, one Mac process through its instance lock,
  only the app process on iOS); chunks saved before a cancellation are
  deleted best effort in a non-cancellable block; the gate check requires
  the reader release's tag to skip `PSC1` in the feed
  (`isCheckpointChunk` in `AppleMailboxExchange.kt`); device runs record
  that each joiner merged a checkpoint, restart the writing app between
  two edits so a retired id is carried, and include a seams build launched
  without the switch.
- **Optional, taken:** the attempt day is stored only after the seal
  (local refusals are checked before the lookup).
- **Verdict (second review):** approved once the numbered steps carry
  the resolutions, which they now do.

## Result

- **Writing** (`AppleCheckpointWriting`, run by `AppleSync.runExchange`
  after a pass that ended completed): the steps of plan step 5 in order;
  every outcome is an enum for tests and nothing is shown. The count of
  accepted operations includes this device's own.
- **Seal** (`SyncWriter.Checkpoints.sealCheckpoint(revision, ownEarlier)`,
  `checkpointState`): `H` is the smaller of the wall clock and the greatest
  clock; retirement and pruning as plan steps 6 and 7. The 2a seam still
  seals without `ownEarlier`, unchanged.
- **Local state**: migration 21 (`sync_checkpoint_writing`,
  `sync_own_author`, at most 512 author rows), cleared by
  `clearEstablished`.
- **Chunk deletion**: `MailboxPort.deleteCheckpointChunks`; iOS provider
  and companion operation 14 read every named record and refuse all unless
  each is a `PSC1` chunk of the checkpoint.
- **Mac feed**: the companion leaves `PSC1` records out of an applying page
  and its frame fit, and reads a single looked-up name (a chunk) without
  asking whether it exists first.
- **Gate**: `CheckpointWritingGate` (1.8.0 reader, 1.9.0 first writer),
  `POSATO_VERIFICATION_CHECKPOINT_WRITING=1` honored only in a debug iOS
  binary or a Mac package with the seams key; `verifyCheckpointReleaseGate`
  in `quality` and `qualityLint`; `releasing.md` step 2.

### Deviations

- Test order: the pruning, gate, seal, and Mac page tests were written and
  shown failing before their implementation. The writing policy
  (`AppleCheckpointWriting`), the Gradle gate rules, and the chunk-deletion
  natives were written in the same step as their tests. For each, the tests
  were then shown to fail against the code with the rule removed: eleven
  single-rule mutations of the policy (attempt day, 100 operations, 7 days,
  today's head, future horizon, loser deletion, no deletion on an unknown
  head, cancellation cleanup, gate, own authors, signer readiness) each
  failed a test; the catch-all removed failed the pass-level test; the
  Gradle rules stubbed failed three of four tests.
- Test helpers: `DayKeyedProvider` moved out of the 2a join test so the
  writing tests get one head name per day; `remoteBundle` takes any crypto
  provider.

## Completed-change review

- **Verdict (first review):** changes-required (independent subagent,
  security focus, 2026-12-08). No Critical findings.
- **Required, resolved:** R-1: own author rows copied with a database
  (a restored backup or a migrated install) could retire an incarnation
  that is still live on the other device. Own authors are now recorded
  and read only under a device marker, SHA-256 of a fixed label and the
  platform's device identifier (`identifierForVendor` on iOS,
  `IOPlatformUUID` on the Mac); with no identifier nothing is recorded or
  retired. A test copies the rows to a second install and shows it
  retires nothing.
- **Accepted limit (Rc-1):** two installs that report the same platform
  identifier (a Mac restored over itself, or two virtual machine clones of
  one image) share a marker; the worst case is one checkpoint that
  retires a live id, which that author's next operation re-registers.
  Recorded in ADR 0006.
- **Optional, taken:** O-1: the Mac's `ioreg` read waits at most 5 s.
- **Optional, noted:** O-2: verification clones of one golden image may
  share `IOPlatformUUID`; device runs do not depend on retirement across
  clones.
- **Verdict (second review):** approved on `5dc919b0`.
- **Quality-gate corrections** after the review (`d3627ba5`), behavior
  unchanged: the writing policy split into steps for complexity, three
  mailbox helpers moved to file level, the companion's operation 14
  request became a struct, and its deletion scan a helper. An independent
  review of that commit found it behavior-preserving (approved, no
  findings).

## Verification

- `./gradlew --no-daemon quality`: passed on `d3627ba5` (the companion
  lookup commit after it ran the companion's Swift tests, SwiftLint, and
  swift-format).
- Devices: `--line primary` Tart clones, CloudKit Development, the test
  Apple Account; application version 1.7.0 (below the first writing
  release, so only the verification switch can open the gate).

| Step | Result | Runs |
|---|---|---|
| Mac clone without seams, launched with the switch, links an empty zone and seeds 2,000 domains (two replace imports) | 3,002 accepted, nothing pending, no writing row, one own author: the gate held | link `20261208-004109-8e83`, database `20261208-013508-0f67` |
| Zone after it | 3,002 bundles, 31 pages, no checkpoint records | stats `20261208-013832-c21b` |
| Seams clone launched without the switch joins (walk) | 3,004 accepted, no writing row: the gate held | link `20261208-013916-b757`, database `20261208-014019-4107` |
| Same clone relaunched with the switch, one edit | attempt day and known horizon recorded, two own authors (the first incarnation retired) | database `20261208-014108-adfb`, `20261208-014118-cd22` |
| Fresh seams clone joins (before the lookup change) | merged checkpoint row, 3 accepted bundles; first CloudKit call to last page 10.2 s | `20261208-015626-981b` |
| Fresh seams clone joins (`3fbf8250`) | merged checkpoint row, 5 accepted bundles; **9.1 s** from the first CloudKit call to the last page (19.8 s on #261), 7 record reads, one change page | `20261208-020231-33d9` |
| Removal and cleanup | 3,017 changes all deleted; `delete-zone` then `zone-absent` | `20261208-020321-0eed`, `20261208-020656-ddcd`, `20261208-020739-d13e`, `20261208-020746-82a1` |

- The first Mac join showed each chunk costing two round trips: the
  companion asked whether the one name existed, then read it. A
  single-name lookup now reads the record directly (test written first and
  shown failing). The rest of the Mac join is the link itself (zone,
  anchor, author registration, about 5 s) and one read per chunk.
- **Blocked: the iPhone legs.** The iPhone joining the Mac's checkpoint,
  and workspace 2 (the iPhone writes and a fresh Mac joins), did not run.
  Every driver start on the test iPhone failed: `run -t device --udid
  <test iPhone> --scenario <join>` returned `DEVICE_AUTOMATION_LOCKED`
  (run `20261208-014146-167d`), a screenshot ended with "The test runner
  hung before establishing connection" (run `20261208-014417-b308`), and
  `doctor -t device` reported `device.automation` missing three times
  (last run `20261208-020752-dc6b`), while `devicectl` reported the phone
  unlocked since boot. The phone needs its owner (the XCTest passcode
  request). The iPhone writer shares every line of the policy with the
  Mac, and the iOS chunk deletion has its unit tests; the device proof is
  still open.
- **Decision on the iPhone legs** (`agent-delegated`, 2026-12-08, coordinator
  under the maintainer's overnight mandate, after the review's P2 finding;
  confirmed by the maintainer on 2026-12-08):
  merge without the iPhone legs of AC-05 for now. A further `doctor -t
  device` on the test iPhone (runs `20261208-024825-ac52` and
  `20261208-031826-b04a`) still reported `device.automation` missing
  (xcodebuild did not finish within 60 s), and repairing it needs the
  maintainer at the phone. The risk is bounded: checkpoint writing stays off
  in every release build until 1.9.0 (`verifyCheckpointReleaseGate`), the iOS
  writer shares the common sealing and writing code proven on the Mac legs,
  iOS chunk deletion has unit tests, and the iPhone reader path was verified
  on the device in #261. The three iPhone legs stay open and must pass before
  any release that enables writing: a fresh iPhone joins the Mac checkpoint;
  a switched-on iPhone writes and a fresh Mac clone joins from it; an iPhone
  without the switch does not write.
- **Decision superseded** (`agent-delegated`, 2026-12-08, same mandate, after
  the reviewer kept the P2 open; confirmed by the maintainer on 2026-12-08): the merge waits for an iPhone run on the
  head. Part of the new iOS code runs ungated in every release build:
  migration 21, the device marker (`iosVendorId()`,
  `checkpointDeviceMarker`) at graph construction, and `recordOwnAuthor`
  after every completed pass. None of it has run on a device. Before merge:
  at least one ordinary iPhone sync on the head, then the three iPhone legs
  above. The test iPhone's UI test runner does not start within 60 s while
  the phone is connected, paired, and unlocked; it needs the maintainer.
- **iPhone run** (2026-12-08, coordinator decision A): an ordinary iPhone
  sync on the head took 9.4 s (run `20261208-102514-e7e7`), so migration 21
  and the device marker ran on the device; leg 3 (an iPhone without the
  switch writes nothing) passed. Leg 2 first looked failed: no merged row on
  an already linked Mac. That Mac was the wrong witness, and the first
  iPhone attempt ran with about 80 accepted bundles, below the 100 the due
  rule needs.
- **Diagnostic** (the fix of this correction): the writing step now logs one
  line per completed pass, `checkpoint writing: <outcome> [failure=<class>]
  allowed= authored= seal=<first failing seal rule or ready> accepted=
  merged=`, with no record name, key, identifier, or user data. On iOS it
  goes to the unified log through the app's `Logger` (subsystem
  `app.posato`, category `sync`) as public text: NSLog, tried first, reached
  the log but was redacted to `<private>` there, which hid every outcome of
  the earlier runs. The Mac keeps no line (its outcome is readable from the
  writing row). Code-reading checks found no iOS-only cause: the build is a
  Debug Kotlin binary, `devicectl` passes the switch to the process, and the
  due count reached 457 bundles.
- **Leg 2 passed**: the switched-on iPhone, after one edit, wrote the
  checkpoint (head lookup, chunk and head saves, horizon 10:58:25 UTC,
  signer the iPhone incarnation, whose only accepted bundle is that edit);
  a fresh primary clone then linked and holds one merged checkpoint row
  (runs `20261208-115703-460a`, `20261208-120848-08c7`,
  `20261208-120938-4ae2`, `20261208-121001-1bc9`). A relaunch after the
  diagnostic logged `NOT_AUTHORED allowed=true authored=false
  seal=no-incarnation accepted=457` before an edit and `ATTEMPTED_TODAY ...
  seal=ready` after it (run `20261208-120335-0a52`).
- **Leg 1 passed** (a new workspace after `delete-zone`): a seams clone
  launched with the switch linked, published 306 bundles, and after one
  edit recorded today's attempt and raised its known horizon (runs
  `20261208-122602-6d7d`, `20261208-123132-df7d`). A fresh iPhone install
  then joined from it, **8.2 s** from the "Sync with iCloud" press to
  "completed" (7.8 s on #261), and logged `GATED allowed=false
  authored=true seal=ready accepted=6 merged=true`: the Mac checkpoint
  merged, six newer bundles accepted, and no writing without the switch
  (runs `20261208-123140-3092`, `20261208-123145-52bf`).
- Cleanup: removal, `delete-zone`, then `zone-absent` (runs
  `20261208-123209-f5fe`, `20261208-123300-de66`, `20261208-123311-d520`);
  Posato uninstalled from the test iPhone, the clone destroyed, no system
  log reader left.
