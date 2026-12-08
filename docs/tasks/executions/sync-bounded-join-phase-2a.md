# Execution: bounded join, phase 2a

- **Brief:** [../specifications/sync-bounded-join-phase-2a.md](../specifications/sync-bounded-join-phase-2a.md)
- **Status:** `active`
- **Review tier:** `high-risk`
- **Implementer:** Claude
- **Reviewer:** independent subagent (plan and completed change)
- **Branch:** `sync-checkpoint-join`
- **Updated:** 2026-12-07

## Plan

1. **How 2a is proven end to end.** The release writer stays off (D1). The
   encoder and a minimal writer (no pruning, no retirement) are product code
   that 2b reuses, reachable in 2a only from a new `checkpoint` verification
   seam of the Mac app. Controls: the development `Info.plist` key, produced
   only under the Gradle property that refuses Developer ID, Production, and
   any update channel; a new verification-only companion operation that
   answers only in a `POSATO_VERIFICATION` companion signed Apple
   Development without the Production entitlement, asked before any write;
   the synchronization lock; an established workspace (an ADR 0007
   amendment, proposed). The seam authors one kind 19 when its process has
   no authoring incarnation, runs a pass that must end completed, and only
   then seals. Rejected: 2b gated off (widens scope), an iOS seam.
2. **State as representative entries.** Instead of a second register format,
   a checkpoint holds the smallest set of `(order, payload)` entries whose
   application to an empty phase 1 state rebuilds it: per (set, domain) the
   last write, the greatest removal, the greatest kind 22; per set and
   schedule the earliest and greatest put (both with the greatest payload);
   the greatest policy and default; every session start (two for a
   quarantined session); breaks with order; removals, session ends (with or
   without a start), skips, ends, break ends, and kind 19 without order.
   Payloads use the ADR 0006 payload encoding, set-bearing kinds 14, 15, 17,
   18 only; kind 20 checks its start against the entry's clock. Session
   starts are deduplicated by operation id (review C1), so applying an entry
   or row twice changes nothing. No ever-present list: version 2 makes it
   redundant.
3. **Format** (exact text in the proposed ADR text): chunk header `PSC1`,
   format 1, suite 1, checkpoint id, context, horizon `H`, chunk index and
   count (at most 9), salt, ciphertext length (120 bytes, the AAD); HKDF key
   info `app.posato.sync.checkpoint-key.v1`, context, checkpoint id, chunk
   index; AES-256-GCM, zero nonce; Ed25519 by the signer over
   `app.posato.sync.checkpoint-signature.v1`, header, and ciphertext. The
   head holds the signer id and each other chunk's name and SHA-256; the
   body (length-prefixed state, zero padding to 16-512 KiB) spans the
   chunks, every part but the last full. State: format, highest understood
   kind, greatest clock, authors as their covered signed bundles, retired
   ids, entries (order with an author index over authors then retired),
   gap and staged bundles (at most 128), optional-kind bundles (at most
   256 KiB), token (1 to 16,384 bytes). Sorted, unique, re-encodes
   identically. Head name: UUIDv4 form of HMAC-SHA-256 over the name domain,
   context, and UTC epoch day.
4. **Reader rules** (review R2). Pass over a checkpoint whose highest kind
   is above this release's, that has no token, whose greatest clock is not
   exactly the greatest clock of its entries and bundles, whose signer is
   not an unretired author with the signing key, whose `H` is above its
   greatest clock or more than an hour ahead of the device. A retired id is
   kept and carried forward; its later operations stage as an unknown
   author's; a merge never retires or rekeys an author the replica holds.
5. **Reduction.** Version 2 capacity (D2) goes into `SyncReducer` itself,
   the oracle, and into `MergeableState`. `ReplicaReduction` takes merged
   checkpoints: per author a covered sequence and key, `registration` and
   key lookups answer for them, rows at or below apply, the release starts
   above. A repeated (author, sequence) replays only without a checkpoint;
   with one the writer fails closed.
6. **Replica.** Migration 20 adds `sync_replica_checkpoint` (checkpoint id,
   merge ordinal, horizon, merge time, the sealed chunks); the open
   decrypts, verifies, and decodes each like a bundle. The content summary
   gains a checkpoint row; removal and the residue check include it.
   Validation: an author without a registration row is valid when a merged
   checkpoint holds it with the same key; checkpoint authors count as
   accepted for staging (R6); the clock bound counts each greatest clock,
   rows or not.
7. **Writer.** `mergeCheckpoint`, one transaction: reject key conflicts;
   merge; advance the clock; promote or purge staged bundles of newly known
   authors; apply carried bundles through the classifier (a covered one
   becomes a row; any rejection, the staging cap included, rejects the
   checkpoint and the walk follows); commit the row, rows, and token. The
   classifier checks held bundle ids and held pairs first, then a covered
   pair: another key is `SEQUENCE_CONFLICT`, the same key a covered
   duplicate, skipped (R3). `sealCheckpoint` refuses unless the writer
   revision equals the one its last completed consume left, nothing is
   pending, and its incarnation is accepted.
8. **Exchange.** On a first consume (no progress) and on `TokenExpired`
   (D5), probe the heads of tomorrow back to 730 days, newest first, with one
   native call returning the first existing record of the list (batches of
   200, existence first); pass over failed heads; fetch chunks by name;
   merge. While the stored progress equals the newest merged checkpoint's
   token (so also after a crash, R4), a `TokenExpired` or integrity failure
   walks from the empty token. A `PSC1` payload in the feed is skipped. The
   folder transport answers unsupported. The merged row keeps `H` and the
   merge time, which records the token's age on the device.
9. **Natives.** iOS `fetchFirstRecord` (protocol, Swift provider, live
   backend); Mac companion operation 13, its Kotlin protocol and adapter;
   verification operation 203 (environment check). Swift tests.
10. **Tests first.** Failure modes E2E cannot reach reliably: a merge that
    differs from the full reduction in rare histories (conflicts, caps,
    gaps), overlap of merged state and rows, tampered or forged chunks,
    tokens that expire, and a stop inside the merge; none can be produced
    on demand on devices. Property tests over the phase 1 generators:
    prefix checkpoints, splits, overlaps (rows already held, the same and
    overlapping checkpoints merged twice, the walk after a merge), version 2
    at 2,048 and 2,049; codec rejections (each R2 rule, chunk of another
    checkpoint, count mismatch, padding) and golden vectors on the JVM and
    with CryptoKit; writer merge, crash, conflicts, promotion, reopen;
    exchange fallbacks with a fake mailbox, the crash of R4; store migration
    and tampering.
11. **Tooling and docs.** `vm sync-fixture checkpoint`, the verify skill's
    sync map; proposed ADR 0006, ADR 0007, and threat-model text; the sync
    wiki topic and one log entry at closeout.
12. **Devices.** Seed about 2,000 operations from a Mac clone; join the test
    iPhone on `main`; write a checkpoint with the seam; show the `main`
    iPhone stop receiving; join the iPhone on this branch, then a fresh
    clone; `stats` before and after; record the author count; clean up.

## High-risk plan review

- **Verdict (first review):** changes-required (independent subagent,
  2026-12-07).
- **Critical, resolved in the plan:** C1 a second apply of the same session
  start quarantined the session (D5 merges, covered rows): starts are
  deduplicated by operation id; overlap property tests added.
- **Required, resolved in the plan:** R1 version 2 in `SyncReducer` and
  fail closed for a repeated pair with a checkpoint; R2 retired ids, highest
  kind, no token, exact greatest clock, signer rules (step 4) and the seam's
  incarnation (step 1); R3 classifier order and checkpoint key lookups;
  R4 an unused checkpoint token recognized from storage; R5 a
  verification-only companion check and the seal's refusal rules; R6
  staging validation.
- **Recommended taken:** no ever-present list; author count measured on
  devices; empty-rows clock bound; entry sort and kind 20 clock; probe of
  tomorrow; more rejection cases; D5 staging overflow falls back; the
  proposed text aligned before coding; failure modes recorded; only sealed
  chunks stored.
- **Verdict (second review):** approved. Recommended taken: a retired
  author's registration promotes its staged operations (walk after a merge
  tested); entries never share an operation id; the checkpoint-token rule
  goes before the D5 lookup.

## Result

- **Reduction and merge.** Version 2 capacity in `SyncReducer` and
  `MergeableState`; `ReplicaReduction.merge` with covered sequences, key
  and equivocation checks, and session starts deduplicated by operation.
- **Codec.** `PSC1` chunks, head names, reader rules, and the stored form
  (sealed chunks plus decoded state) with golden vectors.
- **Replica.** Migration 20 (`sync_replica_checkpoint`, schema version 21),
  content-summary row, removal and residue; the writer open re-opens every
  stored checkpoint with the workspace key and fails closed on a mismatch.
- **Writer.** `mergeCheckpoint` in one transaction; `sealCheckpoint`
  refuses unless at the caller's completed revision, nothing pending, and
  this process authored with an applied key.
- **Exchange.** Head lookup on the first consume and on `TokenExpired`
  (D5), a failed head passes to the next older one, the checkpoint-token
  rule before the lookup, `PSC1` skipped in the feed; the folder transport
  answers unsupported.
- **Natives.** iOS `fetchFirstRecord` (existence in batches of 200, then the
  first valid bundle record); companion operation 13 and verification
  operation 203; Mac adapter and the `checkpoint` seam;
  `vm sync-fixture checkpoint` and the verify skill's sync map.

## Deviations

- The SQL replica test of a merged checkpoint was written after its
  implementation. Its failure was demonstrated by disabling the checkpoint
  insert (1 of 8 failed), then restored (8 of 8 passed). Its tamper case
  deletes the checkpoint row, because the store holds no key to detect a
  changed column; the writer open covers changed content.
- The iOS lookup, companion operation 13 and 203, the Mac adapter, and the
  writer seal tests were written before their implementations in the same
  step; their red state was the compilation failure of the missing API,
  not a separate run.
- The review's stop-inside-merge (SQL replica) and tampered-stored-state
  tests cover existing behavior and were added after the implementation, at
  the reviewer's request; both passed on first run.
- Checkpoint golden vectors run on the JVM only (`CheckpointCodecTest`);
  the iOS provider's primitives are covered by `IosSyncCryptoProviderTest`,
  so AC-02's iOS half rests on those, not on a checkpoint vector.

## Completed-change review

- **Verdict (first review, security focus):** changes-required
  (independent subagent, 2026-12-07).
- **Required, resolved:** a replica past the checkpoint it joined from
  merged it again when its token expired and froze on every pass. A
  checkpoint already merged is now rejected without effect, so the lookup
  passes over it and the replica walks; regression test written first and
  shown failing.
- **Recommended, taken:** an inconsistent trial merge rejects the
  checkpoint without freezing the writer (nothing was committed); the
  proposed security note and `T-03` residual name the rekeying of an author
  the joiner has not seen; tests for a stop inside the merge commit and for
  tampered stored state; the Mac and iOS zone-missing difference is
  documented.
- **Declined (Optional):** carrying retired ids in the seam's seal (no
  release writer in 2a); a cap on heads tried per pass.
- **Re-review:** approved (2026-12-07). Optional note, no change: after
  passing over an already-merged newest checkpoint, the lookup may merge an
  older one instead of walking at once; the result is correct.

## Corrections found by device verification

- **Lookup never reached a transport (Required, fixed).** `MailboxPort`
  gave `fetchFirstRecord` a default body (unsupported), and the
  `SelectableMailbox` delegate that both apps use did not forward it, so the
  first device run walked the whole history with no lookup. The method is
  now abstract, the delegate forwards it, and the folder mailbox answers
  unsupported explicitly; the compiler now rejects a delegate that drops it.
  Independent review: approved.
- **Mac page that never fit (Required, fixed, predates this branch).** After
  a checkpoint join the Mac's first page held three 64 KiB chunks. The
  companion's shorter reread (from #258) assumed CloudKit keeps the order of
  changes between reads with different limits; it did not (`observed`:
  limit 100 placed four small records first, limit 4 returned three chunks
  and the head), so the page never encoded and every exchange ended "iCloud
  could not be reached". The companion now rereads shorter until the page
  fits (one record always fits). Regression test written first and shown
  failing; independent review: approved.

## Device verification

Test iPhone (`-t device`) and `--line primary` clones, test Apple Account,
CloudKit Development. Seeded on a branch clone by two pause-set imports in
replace mode (1,000 domains, then 1,000 others): 3,022 bundle records, 31
pages (`stats` before seeding: `zone-absent`, run `20261207-210431-a7c3`;
after seeding and the checkpoint: 3,023 changes, run
`20261207-222131-465e`). The checkpoint (`vm sync-fixture checkpoint`, run
`20261207-221003-777f`) has 5 chunks, 263,354 bytes, 5 authors; one set
was added after it.

| Join (fresh install or clone, one press) | main `5aab93cc` | branch |
|---|---|---|
| Test iPhone, press to "completed" | 33.4 s, 31 pages (run `20261207-220032-8722`) | 7.8 s: lookup and 5 chunks, then 1 page (runs `20261207-221735-daaa`, system log `20261207-221733-c369`) |
| Mac clone, first CloudKit call to last page | 35.4 s, 31 page reads (run `20261207-220437-d474`) | 19.8 s: lookup 4.4 s, then 19 reads (run `20261207-223552-a6e6`) |

- Both branch joins hold the 1,000 domains and the set added after the
  checkpoint; the Mac shows a merged checkpoint row and 11 accepted bundles
  instead of about 3,000.
- No checkpoint: a branch Mac clone before the checkpoint walked all 31
  pages in the same time as `main` (run `20261207-220851-2b98`). That run
  predates the lookup fix, so it shows the walk, not a NotFound lookup;
  the not-found path rests on the unit tests.
- Old reader: the `main` iPhone, linked before the checkpoint, reported
  "Sync needs attention" at its next exchange (run `20261207-221127-c398`),
  as design section 4.3 states for releases before N.
- The Mac's remaining time is the chunks themselves: they are saved after
  the token they carry, so the joiner reads them again in the feed, and the
  Mac's response frame takes one 64 KiB chunk per page. `open` for phase
  2b: how a joiner avoids reading its own checkpoint's chunks again.
- Not proven on a device: expired token, forged or invalid checkpoint, a
  checkpoint older than the token window; these rest on
  `AppleMailboxCheckpointJoinTest` and `SyncWriterCheckpointTest`.
- Cleanup: the Mac removed the workspace in two presses (run
  `20261207-223704-c837`); `stats` then counted 3,027 changes, all
  deleted (run `20261207-224042-570a`); `delete-zone` (run
  `20261207-224130-e320`) and `stats` `zone-absent` (run
  `20261207-224136-2d09`). Posato was uninstalled from the test iPhone and
  the clones were destroyed.

## Authority text

The proposed ADR 0006 and ADR 0007 checkpoint amendments (including the Mac
frame correction) and the threat-model rows were accepted as `user-confirmed`
(2026-12-07, accepted by the coordinator under the maintainer's overnight
mandate; confirmed by the maintainer on 2026-12-08) and moved verbatim into
ADR 0006, ADR 0007, and the Apple MVP threat model.
