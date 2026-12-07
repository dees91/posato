# Execution: a new device joins a long iCloud history much faster

- **Brief:** [../specifications/sync-fast-join.md](../specifications/sync-fast-join.md)
- **Status:** `completed`
- **Review tier:** `high-risk`
- **Implementer:** Claude
- **Reviewer:** independent subagent (plan and completed change)
- **Branch:** `sync-fast-join`
- **Updated:** 2026-12-07

## Evidence before the change

`observed` (2026-12-07, `main`, test iPhone, about 670 operations, two runs):
a fresh join took 394 to 508 s. The network part, about 0.44 s per
operation, comes from one change per round trip (`resultsLimit = 1`). The
local part, 82 to 174 s, grows per operation from about 0.01 s to 0.25 s.

`inferred` from source: each accepted operation costs several passes over
the whole replica.

- `SyncWriter.acceptRemote` (`SyncWriter.kt`) first runs `verifyCheckpoint`,
  a full `store.read` that decodes every accepted operation.
- `SqlSyncReplicaStore.mutate` reads the full snapshot before and after the
  commit, and each transaction runs `selectInvalidSyncReplicaStorage`, which
  scans every table.
- `RemoteBundleCommitter.committedOutcome` reduces every operation for the
  returned projection.
- `RemoteBundleClassifier.hasSequenceConflict` and `classifyKnownAuthor` build
  lists of every operation.
- After each page, `AppleSync`'s `acceptedProgress` builds
  `sessionSnapshot`, a second full reduction, and wakes the session pacer.

## Plan

1. **Page type.** `ChangePage` carries `bundles: List<MailboxBundle>` (at most
   `MAILBOX_PAGE_BUNDLES` = 100). A secondary constructor keeps the
   single-bundle form for the folder transport, which stays one per page.
2. **Writer.** `SyncWriter.acceptRemotePage(bundles, progress)` classifies the
   bundles in author-sequence order (a stable sort; CloudKit returns a page's
   records in no particular order) against a working in-memory snapshot. An author
   index (each author's registration, and the (author, sequence) pairs of
   accepted and staged operations) is built once per page and updated as the
   page proceeds. Each step applies the existing rules: duplicate;
   registration, which promotes that author's staged bundles; known author;
   unknown author staged within the 32 and 128 caps; failure. The clock folds
   per bundle in page order. A page is all or nothing:
   - on any failure the working state is discarded and nothing is committed;
   - otherwise one store call, `commitRemotePage`, writes the net
     difference (inserted accepted, inserted staged, deleted staged, the
     clock, and the token) in one transaction.

   It skips `verifyCheckpoint`, because `mutate` compares the stored
   snapshot with the checkpoint inside the transaction and the reconciler
   freezes on a mismatch. It returns the kinds of the applied bundles and no
   projection. The writer's single-bundle `acceptRemote` and
   `commitTransportProgress` became a page of one and an empty page, keeping
   the exact-refetch rule; the single-bundle form now lives only in the
   writer tests. `commitRemotePage` replaces `commitAcceptedRemote` and
   `commitStagedRemote`.
3. **Exchange.** `AppleMailboxExchange.acceptPage` keeps the per-bundle
   pre-checks: bytes, header, and identifier match. Bundles of a foreign
   context are dropped from the list and never commit progress on their own.
   A pre-check failure commits nothing and returns `ACTION_REQUIRED`;
   otherwise the list and the token go to the writer together. An empty
   page still only commits the token.
4. **iOS.** The applying fetch uses `resultsLimit = 100`. `collectPage`
   validates every bundle record, skips the anchor, keeps the page order,
   and passes on a record delivered twice; the writer treats the second copy
   as a duplicate. More than 100 bundles is an integrity failure.
   `IosCloudChangePage` carries `bundles: List<IosCloudBundle>` with
   non-null fields, and the Kotlin adapter checks the count and each
   entry's bounds.
5. **Mac.** The companion's applying fetch uses 100. `PageCodec` replaces
   the present byte with a `u8` count (at most 100) followed by the entries
   (`id 16, len u32, bytes`), so pages of 0 or 1 bundles stay byte-identical
   and a maximum cursor plus a maximum bundle still fits the 81,946-byte
   frame. The JVM parser uses the same bounds. When a page does not fit, the
   companion computes the largest prefix that fits (at least 1) and fetches
   once more from the same token with that limit.
6. **Tests first.** They fail on the intermediate commit, where the
   exchange still accepts one bundle at a time. Common tests over the SQL
   replica:
   - a page with a rejected later bundle commits nothing, twice;
   - the staging cap is reached inside a page;
   - a registration later in the same page promotes the staged bundles;
   - a page of [foreign, valid, identifier mismatch] commits nothing;
   - a crash, then a reopen and redelivery, accepts each operation exactly
     once;
   - `selectAcceptedBundles` materializations per page of 100 stay at most
     3, counted at the SQL driver.

   A writer test checks that a mixed page matches the same bundles applied
   one at a time: a duplicate, a bundle staged and then promoted, a staged
   bundle with a mismatched key that is purged, and the clock. Swift tests
   cover a multi-bundle page and the 101-record bound on iOS, and on the
   companion the codec with a maximum cursor and bundle plus the single
   refetch of an oversized page. JVM tests cover the parser for several
   bundles and for a count above the bound.
7. **E2E.** On the test iPhone (`--udid`), join `main` and then the branch
   at about 670 and about 2,000 operations, with stats before and after.
   Capture the system log for one branch run. Run one Mac clone join on the
   branch.
8. **Docs.** Add an ADR 0007 amendment (`agent-delegated` until accepted)
   and fix the "one change per page" comments. Update the wiki sync topic
   with the numbers, including that ADR 0006 step 9's reduction now runs
   once per page, and the `features/sync.md` timing. Append one wiki log
   entry at closeout.

### Risks a larger page reintroduces

- **Token past an unapplied change.** CloudKit returns one token per page,
  not per record. Closed: the token is written only by the transaction that
  stores the whole page, and never for a page with a failure.
- **Staging cap inside a page.** Bundles are classified in author-sequence
  order against the evolving state, so a registration in the page comes
  before its author's other bundles and nothing of that author is staged.
  For an author whose registration is not in the page or the replica, the
  33rd bundle fails as with one change per page: nothing of that page is
  committed, the cursor stays pinned, and the outcome is
  `DEFERRED_CAPACITY` and then `ACTION_REQUIRED`, as before (`D5`).
- **Purge only across pages.** A bundle signed with another key than its
  author's registration is purged only when it was staged in an earlier
  page. In the registration's own page it now comes after the registration
  and is a sequence conflict that pins the cursor. Only a holder of the
  workspace key can write such a bundle, and the same writer could already
  pin the cursor after the registration.
- **A committed prefix that changes the reread.** A registration purges
  staged bundles whose key does not match. A prefix committed without the
  token would make a reread classify those differently. Closed by
  all-or-nothing pages.
- **Crash mid-page.** There is one transaction, so a crash leaves the
  replica and the token before the page. A redelivery starts from the same
  state.
- **A bad record poisons the page.** The valid records before it are no
  longer applied. The outcome (`ACTION_REQUIRED`, cursor pinned) is
  unchanged. `accepted`
- **Page bytes and the timeout.** 100 records of the 64 KiB maximum would
  be 6.4 MiB on iOS. Legitimate operations are far below 1 KiB; only a
  device holding the workspace key could write maximum-size bundles
  (residual risk `R-01`). The Mac is bounded by the frame. `accepted`
  (`inferred`)
- **Mac refetch.** The single prefix refetch uses one more round trip within
  the request deadline. It cannot loop, because the second limit is derived
  from records already read.

## High-risk plan review

- **Verdict:** `changes-required`; corrections applied above (2026-12-07)
- **Critical or Required findings:**
  - `R1`: a `u16` count would overflow the frame for a maximum cursor plus a
    maximum bundle. Use a `u8` count.
  - `R2`: committing a prefix without the token breaks equivalence through
    the registration purge. Make pages all or nothing.
  - `R3`: foreign-context bundles in mid-page must not commit progress.
  - `R4`: repeated halving can exhaust the request deadline every pass.
    Refetch once with the largest prefix that fits.
- **Resolution:** plan steps 2, 3, 5, and 6 and the risks were rewritten.
  Two Recommended items were adopted: the per-bundle clock fold with an
  equivalence test, and a count at the SQL layer.

## Result

- **Tests first.** The common paged-consume tests were written before the
  exchange applied pages. Against the intermediate exchange, which still
  accepted one bundle at a time, 5 of the 6 tests then written failed (the
  rejected-later page, the cap, the foreign and mismatched page, the crash,
  and the read bound); the promotion test passed on both, as expected.
- **Deviations.** The companion Swift tests for the frame and the refetch
  and the iOS Swift tests for the multi-bundle page and the 101-record bound
  were written after their implementation. A mutation check covered the
  companion refetch: with the refetch disabled, its test failed. The
  page-equivalence test (whole page against one bundle per page) came from
  the completed-change review, after the implementation; with the author
  index purge removed, it failed.
- **First device run failed, then fixed.** The first branch join on the
  test iPhone (about 480 operations) ended at once in "Sync needs
  attention". The system log showed one page of 100 changes: the Mac
  author's sequences 1 to 99 and the anchor, shuffled, with the registration
  99th (`observed`). Applied in that order, the 33rd unregistered bundle hit
  the 32-per-author staging cap, so the page was rejected and the cursor
  stayed pinned. One change per page had hidden this, because CloudKit then
  returned the records in save order. The applier now sorts each page by
  author sequence (stable) before classifying it. A regression test with the
  registration after 59 of its author's bundles failed first and now
  passes; the equivalence test now spreads the purge case over two pages,
  since inside a page the registration now comes first.
- **Measurement** (`observed` 2026-12-07, test iPhone, test Apple Account,
  Development environment, history seeded from a Mac clone by importing
  pause-set files in replace mode). `main` figures come from the separate
  join measurement the same morning; its zone also held 197 deletions read
  before the records, about 100 s.

  | History | `main` | Branch, press to last page | Branch, UI completed by | Pages |
  | --- | --- | --- | --- | --- |
  | about 480 operations | 401 s and 512 s | 8.6 s | 22 s | 4 |
  | about 1,970 operations | 2,239 s | 25.7 s | 35 s | 20 |

  At about 2,000 operations the join is about 87 times faster (83 times
  without `main`'s deletion phase, 64 times against the coarser UI time).
  Network took 15.1 s of the 25.7 s. The local gap after each page grew
  from 0.07 s to 0.65 s, about 0.31 s per page, or 3 ms per operation, for
  each 1,000 operations already applied; on `main` the gap per operation
  grew by about 0.75 s per 1,000, so growth is about 240 times slower. Both
  joins converged: Pause sets showed 480 and then 1,000 websites.
- **What remains for step 2.** Each page still reads the whole replica a
  fixed number of times: `SqlSyncReplicaStore.mutate` reads the snapshot
  before and after the commit and runs `selectInvalidSyncReplicaStorage`,
  the reconciler compares whole snapshots, `expectedAfterAccepted` copies
  the accepted map per bundle, and `AppleSync` reduces the session snapshot
  after every page. Local commits (`commitLocal`) pay the same reads. The
  folder transport stays at one bundle per page. Snapshots or compaction
  remove the dependence on history length.

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| `./gradlew --no-daemon quality` (with Swift XCTest) | passed | `bc23a9df` |
| `:shared:jvmTest --tests 'app.posato.feature.sync.*'` | passed | 10 paged-consume tests |
| Companion `swift test` | 155 passed | `macosSyncCompanion` |
| `vm sync-fixture stats` before | `zone-absent` | run `20261207-110520-889c` |
| Test iPhone join, about 480 (first build) | failed: page order, fixed | run `20261207-112523-c0a5` |
| Test iPhone join, about 480 | 8.6 s, 480 websites | run `20261207-113918-bc2b`, system log |
| Test iPhone join, about 1,970 | 25.7 s, 1,000 websites | run `20261207-121324-df3d`, system log |
| `vm sync-fixture stats` after | 1,970 changes, 0 live | run `20261207-121734-bb57` |
| `delete-zone`, then `stats` | `zone-absent` | runs `20261207-121811-bd7c`, `20261207-121817-a705` |
| Mac clone join (`AC-04`) | blocked | `vm create --line peer`: golden VM `posato-peer` does not exist |

## Completed-change review

- **Verdict:** `changes-required`; corrections applied (2026-12-07). No path
  was found that commits the token past a bundle that was not accepted or
  staged.
- **Required findings:**
  - `R-A`: the planned page-equivalence test was missing. Added; it fails
    when the author index keeps purged staged bundles.
  - `R-B`: the ADR 0007 amendment was `agent-delegated`; the maintainer
    accepted it as written (`user-confirmed`, 2026-12-07).
- **Recommended, adopted:**
  - the exact-refetch exception now applies only to a page of one bundle;
  - the companion sizes the fitting prefix with the largest cursor, so a
    longer token on the refetch still fits.
- **Optional, adopted:** a stale "one change per page" comment in the
  companion.
- **Declined:** an in-memory copy of the accepted map per bundle remains
  (measured below); the step kinds that only tests read stay, since the
  single-bundle test form needs them.

## Blockers and accepted risks

- `AC-04` is blocked: this machine has no `posato-peer` golden VM, so no
  second Mac clone could join (`vm create --line peer` fails with
  `VM_UNAVAILABLE`). The companion's paging is covered by its Swift tests,
  and the seeding clone ran the branch companion for publishing and small
  consumed pages.
- After `vm sync` replaced the package under the running app, the companion
  failed its code-signature check (`-67034`) until Posato was relaunched; a
  test-environment artifact, not a product change.
