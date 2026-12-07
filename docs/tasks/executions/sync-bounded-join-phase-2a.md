# Execution: bounded join, phase 2a

- **Brief:** [../specifications/sync-bounded-join-phase-2a.md](../specifications/sync-bounded-join-phase-2a.md)
- **Status:** `active`
- **Review tier:** `high-risk`
- **Implementer:** Claude
- **Reviewer:** independent subagent (plan and completed change)
- **Branch:** `sync-checkpoint-join`
- **Updated:** 2026-12-07

## Plan

1. **How 2a is proven end to end (choice for review).** The release writer
   stays off (D1). The checkpoint encoder and a minimal writer (no pruning,
   no retirement) are product code that 2b reuses, reachable in 2a only from
   a new `checkpoint` verification seam: the Mac launch-argument handler,
   inert without the development `Info.plist` key, runs one exchange pass,
   then seals the writer's state and token and saves the chunks with the
   ordinary bundle save. It runs while a workspace is established, which the
   2026-10-09 seam amendment does not allow today: an ADR 0007 amendment
   text is proposed. Rejected: shipping 2b gated off (widens scope to policy
   and pruning) and an iOS seam (no seam surface on iOS).
2. **State as representative entries (deviation from the design's register
   list).** A checkpoint holds, instead of a second register format, the
   smallest set of `(order, payload)` entries whose application to an empty
   phase 1 state rebuilds it exactly: per (set, domain) the last write, the
   greatest removal, and the greatest kind 22; per set and schedule the
   earliest and greatest put (with the greatest's payload); the greatest
   policy and default; every session start (two for a quarantined session);
   breaks with their order; removals, ends, skips, break ends, and kind 19
   without order. Payloads reuse the ADR 0006 payload encoding (set-bearing
   kinds 14, 15, 17, 18 only). Ever-present domains travel as a list. Merge
   is the phase 1 `apply`, so the lattice laws carry over.
3. **Format** (exact text in the proposed ADR 0006 amendment): chunk header
   `PSC1`, format 1, suite 1, checkpoint id, context, horizon `H`, chunk
   index and count (at most 9), salt, ciphertext length (120 bytes, AAD);
   HKDF key with info `app.posato.sync.checkpoint-key.v1`, context,
   checkpoint id, chunk index; AES-256-GCM, zero nonce; Ed25519 over
   `app.posato.sync.checkpoint-signature.v1` and the length-prefixed header
   and ciphertext. The head's plaintext holds the signer author id and each
   other chunk's name and SHA-256; the body (length-prefixed state, zero
   padding to 16-512 KiB) is split over the chunks, every part but the last
   full. State: format, highest understood kind, greatest clock, authors as
   their covered signed bundles, retired author ids, entries (order with an
   author index), ever-present domains, gap and staged bundles (at most
   128), optional-kind bundles (at most 256 KiB), token (at most 16 KiB).
   Lists sorted and unique; a decoded body re-encodes to the same bytes.
   Head name: UUIDv4 form of HMAC-SHA-256 over the name domain, the context,
   and the UTC epoch day.
4. **Reduction.** `MergeableState` gains `export()`, `merge(entries)`, a
   greatest clock, and reduction version 2 for capacity (D2): when more than
   2,048 distinct domains were ever present, the 2,048 present domains whose
   smallest last-write order among live sets comes first stay, the rest
   report capacity. The full replay remains only for a repeated (author,
   sequence) in a replica without a checkpoint. `ReplicaReduction` takes
   merged checkpoints: per author a covered sequence and key; rows at or
   below it apply, the gap release starts above it.
5. **Replica.** Migration 20 adds `sync_replica_checkpoint` (checkpoint id,
   merge ordinal, horizon, merge time, the sealed chunks, the decoded body);
   the content summary gains a checkpoint row kind; removal and the residue
   check include it. The open re-authenticates each stored checkpoint like a
   bundle. Validation accepts an author without a registration row when a
   checkpoint holds it with the same key; the clock bound counts each
   checkpoint's greatest clock.
6. **Writer.** `mergeCheckpoint` (under the writer lock, one store
   transaction): reject author key conflicts; merge; advance the clock;
   promote or purge staged bundles of authors it now knows; apply the
   carried bundles through the ordinary classifier (a covered one becomes a
   row without effect, any rejection rejects the checkpoint); commit the
   checkpoint row, rows, and the token. The classifier treats a feed bundle
   at or below a covered sequence as a covered duplicate (skipped, not
   stored). `sealCheckpoint` exports state, token, and signer (the current
   authoring incarnation) for the seam.
7. **Exchange.** On a first consume (no stored progress) and on
   `TokenExpired` (D5), look for the newest head of the last 730 days,
   newest first, with one new native call that returns the first existing
   record of up to 730 names (batches of 200 inside the native, existence
   first); pass over a head that fails a check, an `H` more than an hour
   ahead, or an unknown version; fetch its chunks by name; merge. A first
   fetch from a checkpoint token that reports `TokenExpired` or an integrity
   failure walks from the empty token. A `PSC1` payload in the feed is
   skipped. The folder transport answers unsupported. The merged row keeps
   `H` and the merge time, so a token's age is recorded on the device.
8. **Natives.** iOS: `fetchFirstRecord` in the provider protocol, the Swift
   provider, and the live backend. Mac: companion operation 13, its Kotlin
   protocol and adapter. Swift tests for both.
9. **Tests first** (`AC-01` to `AC-03`): seeded property tests over the
   phase 1 generators (prefix checkpoints, splits, orders, gaps, staged,
   optional kinds, caps); version 2 at 2,048 and 2,049; codec rejections and
   golden vectors with real crypto on the JVM and iOS; writer merge, crash,
   conflicts, promotion, reopen; exchange fallbacks with a fake mailbox;
   store migration and tampering.
10. **Tooling and docs.** `vm sync-fixture checkpoint` in `posato-control`,
    the verify skill's sync feature map; proposed ADR 0006, ADR 0007, and
    threat-model text; the sync wiki topic and one log entry at closeout.
11. **Devices.** Seed about 2,000 operations from a Mac clone; join the test
    iPhone on `main`; write a checkpoint with the seam; show the `main`
    iPhone stop receiving; join the iPhone on this branch, then a fresh
    clone; measure each with `stats` before and after; clean up.
