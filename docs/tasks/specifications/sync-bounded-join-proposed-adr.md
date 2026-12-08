# Proposed authority text: bounded join

`agent-delegated` (2026-12-07). Nothing below is accepted. Each block becomes
`user-confirmed` only when the maintainer accepts it, and then moves into the
named authority in the pull request of its phase. The design and the rejected
options are in [sync-bounded-join-design.md](sync-bounded-join-design.md).

## ADR 0006 amendment: incremental reduction and summary checkpoint (phase 1)

`user-confirmed` 2026-12-07 and moved verbatim into ADR 0006 as the
"Bounded-join incremental reduction amendment"; the text below is history.

- **Supersedes.**
  - "applicable domain operations are reduced from scratch in ascending global
    total order whenever the complete applicable operation set changes" now
    reads: the projection must equal that reduction; an implementation may
    maintain it incrementally.
  - "Every successful serialized local or remote transaction atomically
    advances the writer's in-memory checkpoint to the exact retained
    accepted-operation bytes, author sequence state, and durable HLC/exhaustion
    state" now reads: to a summary of them, below.
- **Mergeable state.** Each replica may keep, per key, the summaries listed in
  the design's section 2 table (greatest-order registers, minimum break
  register, remove-wins and grow-only sets, earliest put per set and schedule,
  up to two distinct starts and an end flag per session, and per author the
  public key and highest contiguous sequence). Applying an operation and
  merging two states are order-independent and idempotent.
- **Domain capacity stays sequential.** Each (set, domain) register carries
  an ever-present bit, merged by OR; the count of distinct domains with the
  bit set is derived. From 2,048 on, the replica
  derives the projection by the full ordered reduction for good; below it no
  delivery order can reach the cap.
- **Not summarized.** Accepted operations behind a sequence gap and
  optional-kind operations stay as retained rows.
- **Summary checkpoint.** The durable summary holds the revision, the accepted,
  staged, and pending counts, the accepted-set digest (the sum modulo 2^256 of
  SHA-256 over each accepted operation's canonical bytes), the clock state,
  and the transport progress. Every store mutation is guarded by the expected
  summary and commits its rows and the new summary in one transaction. Open
  recomputes the digest and the state from every row and fails closed on any
  difference. A same-open loss, regression, or change of the accepted set,
  sequences, or clock still freezes the writer.
- **Unchanged.** Wire bytes, validation order, staging caps, atomic apply, and
  every reduction rule.

## ADR 0006 amendment: checkpoints (phases 2a and 2b)

`user-confirmed` (2026-12-07, accepted by the coordinator under the maintainer's overnight mandate; confirmed by the maintainer on 2026-12-08), and moved verbatim into ADR 0006 as the "Bounded-join checkpoint amendment"; the text below is history.

Revised for phase 2a after its plan review (2026-12-07).

- **Purpose.** A checkpoint carries a replica's state so that a device can
  reach the current state without the operation history. It is not an
  operation: it has no author sequence and no total-order position.
- **Chunks.** A checkpoint is one to nine chunks. Each chunk is a sealed
  envelope of at most 65,536 bytes: a 120-byte header, the ciphertext with
  its tag, and a 64-byte signature. The header, which is the AEAD's
  associated data, is: magic `PSC1`, envelope format 1 and algorithm suite 1
  (16 bits each), a 16-byte random checkpoint identifier, the workspace,
  transport-epoch, and key-epoch identifiers, the horizon `H` (64-bit
  milliseconds), the chunk index and the chunk count (16 bits each), a
  32-byte random salt, and the ciphertext length (32 bits). The content key
  is HKDF-SHA-256 of the workspace key and the salt with info
  `app.posato.sync.checkpoint-key.v1`, the three context identifiers, the
  checkpoint identifier, and the 16-bit chunk index. AES-256-GCM with a zero
  nonce, one seal per key. Every chunk carries an Ed25519 signature by the
  signer over `app.posato.sync.checkpoint-signature.v1`, the
  32-bit-length-prefixed header, and the 32-bit-length-prefixed ciphertext.
  No plaintext or unsigned path.
- **Head and body.** Chunk 0, the head, starts with plaintext format 1, the
  signer's author identifier, and for every other chunk in index order its
  record name and the SHA-256 of its complete envelope. The body is the
  32-bit length of the state, the state, and zero bytes up to exactly 16, 32,
  64, 128, 256, or 512 KiB. It is split in order over the head's remaining
  plaintext and the other chunks; every part but the last fills its chunk.
  Every chunk carries the head's checkpoint identifier, horizon, and count.
- **State.** Canonical positional encoding: state format 1; the highest
  operation kind the writer understands; the greatest clock; the authors, as
  the signed bundle of each unretired author's highest contiguous covered
  operation, sorted by author; the retired author identifiers, sorted; the
  entries; the bundles of accepted operations behind a gap and of staged
  operations, at most 128 together; the bundles of retained operations of a
  kind above the highest understood one, at most 256 KiB together; and the
  writer's opaque transport token, 1 to 16,384 bytes. Lists are sorted and
  unique; trailing bytes and unknown versions are rejected; a decoded state
  re-encodes to the same bytes.
- **Entries.** An entry is an order (clock and operation identifier, its
  author given by an index over the authors, then the retired authors) or no
  order, and an ADR 0006 operation payload. Applying a checkpoint's entries
  to an empty replica state gives the writer's state. A writer emits: per
  (set, domain) its last write, its greatest removal, and its greatest
  kind 22; per set and per schedule its earliest and its greatest put, both
  with the greatest put's payload; the greatest policy and the greatest
  default; every retained session start, two for a quarantined session;
  each occurrence's winning break; and, without order, set and schedule
  removals, session ends, skips, occurrence ends, break ends, and kind 19.
  Set-bearing payloads use kinds 14, 15, 17, and 18 only; kinds 1, 2, 3, 6,
  8, and 128 to 255 are not entries. Two entries never share an operation
  identifier. A kind 20 start is not after its own
  entry's clock. Entries are sorted by their encoded bytes.
- **Checks.** A reader uses a checkpoint only when: every chunk opens and
  verifies, carries the head's identifier, horizon, and count, and matches
  the head's hash; the head is the record of the head name it was fetched
  by; the body decodes canonically within 512 KiB; the highest understood
  kind is not above the reader's; a token is present; every author bundle
  validates as an ADR 0006 bundle of that author; the signer is an unretired
  author whose bundle carries the signing key; every entry's author exists
  and its clock is not above the greatest clock; the greatest clock equals
  the greatest clock of the entries and of every bundle the checkpoint
  carries; `H` is not above the greatest clock's time and not more than one
  hour ahead of the reader's clock. Otherwise the reader passes over it.
- **Merge.** Only a replica that has never stored transport progress, and
  an established replica whose token expired (decision D5), merges a
  checkpoint. A merge is a join: it can add facts and raise registers, never
  remove one, and applying something already held changes nothing (session
  starts are identified by operation). An author key in a checkpoint must
  equal any key the replica already holds for that author, or the
  checkpoint is rejected as a `sequence-conflict`. A merge never removes,
  rekeys, or retires an author the replica holds. Each author's covered
  sequence becomes its applied prefix; held operations up to it apply, and
  the release of later ones starts above it. Staged bundles of an author the
  merge makes known are promoted with the same key and purged otherwise.
  The carried bundles then go through ordinary validation, a covered one
  stored without effect; any rejection, the staging caps included, rejects
  the checkpoint. The clock advances past the greatest clock. The state,
  the rows, and the token commit in one transaction. The replica keeps the
  sealed chunks with the decoded state; the store, which holds no workspace
  key, checks their structure and content summary, and every writer open
  opens the chunks again with the workspace key and requires the result to
  equal the stored state, or the open fails closed.
- **Covered operations.** A received bundle at or below its author's
  covered sequence, after the existing identifier and sequence checks, is a
  covered duplicate and is not stored when it carries the checkpoint's key
  for that author, and a `sequence-conflict` otherwise. A retired author is
  treated like an unknown author: its operations are staged, and its
  registration, when received, is accepted and promotes them.
- **Retirement.** A writer lists as retired only its own earlier authoring
  incarnations whose every operation the checkpoint covers. A reader keeps
  the list and carries it forward.
- **Writing.** Only after a pass that ended completed with no pending
  bundles, with nothing committed since; signed by an incarnation whose
  registration the checkpoint covers; at most once per UTC day; only when at
  least 100 operations were applied since the newest known checkpoint or it
  is older than 7 days. Writing starts one release after reading.
- **Domain capacity, reduction version 2.** Every replica of a
  checkpoint-reading release reduces capacity by the final state: among
  domains present by their last-write register in live sets, ordered by the
  smallest such last write, the first 2,048 are present and the rest report
  capacity. It equals the sequential rule while at most 2,048 distinct
  domains were ever present. Until the first checkpoint is written, the
  previous release still receives and keeps the sequential rule, so above
  the bound the two can show different capacity outcomes (decision D2).
- **Evaluation.** Pruned facts cannot change the evaluation at any instant
  `t >= H - 24 h`; replicas holding more old facts than others may expose
  different projections only in facts no evaluation reads.
- **Compatibility.** Releases before the reader meet a checkpoint chunk as a
  malformed bundle: they stop receiving and still publish, until they
  update.
- **Security notes.** As for operations, a checkpoint proves only
  workspace-key possession (`R-01`). A forged checkpoint can give a joining
  device a false state or a token that skips changes, and an expired replica
  extra facts; it cannot remove state. For an author the joiner has not
  yet seen, it can bind that author to the forger's key up to a covered
  sequence, so the author's real operations then stop the joiner's sync as
  sequence conflicts. Equivocation inside a covered range is not detected by a
  replica that never held those operations.

## ADR 0007 amendment: checkpoint records and joining from a checkpoint (phase 2a)

`user-confirmed` (2026-12-07, accepted by the coordinator under the maintainer's overnight mandate; confirmed by the maintainer on 2026-12-08), and moved verbatim into ADR 0007 as "Amendment: checkpoint records and joining from a checkpoint (2026-12-07)"; the text below is history.

- **Records.** Each checkpoint chunk is a create-only
  `PosatoEncryptedBundleV1` record. Chunk names are random canonical UUIDs.
  The head chunk's name is the UUIDv4 form (version and variant bits set) of
  the first 16 bytes of `HMAC-SHA-256(workspaceKey,
  "app.posato.sync.checkpoint-name.v1" || workspaceId || transportEpochId ||
  keyEpochId || utcEpochDay)`, the day as 32 bits. Chunks are saved first
  and the head last. A head that already exists with other bytes means
  another writer won that day; the loser deletes its own chunks, best
  effort. No new record type, field, or index: the Production schema does
  not change.
- **Lookup.** One native request takes up to 732 record names in order and
  returns the first that exists, with its payload. Natives check existence
  in batches of at most 200 names, without fields, and stop at the first
  batch with a hit. A missing zone answers not found on the Mac, where the
  change fetch that follows reports it, and zone missing on iOS.
- **Join.** A replica that never stored transport progress looks up the
  head names from the day after its clock's UTC day back 730 days, newest
  first, after the anchor and key steps and its own first publication. It
  passes over a head that fails the checks for the next older one, fetches
  the chunks of the first usable head by name, one request each, merges,
  and continues the change feed from the checkpoint's token. Without a
  usable checkpoint it reads from the empty token as before; a failed lookup
  leaves the pass retryable.
- **Token expired.** An established replica whose token expired does the
  same lookup and merge (decision D5).
- **Already merged.** A checkpoint whose identifier the replica already
  merged is passed over like one that fails a check.
- **Checkpoint token.** While the stored progress equals the token of the
  newest merged checkpoint, a `TokenExpired` or integrity failure on it
  reads from the empty token instead, without another lookup.
- **Feed.** A `PSC1` payload in the change feed is always skipped; it never
  stops consumption.
- **Removal and sweep.** Unchanged: they delete every
  `PosatoEncryptedBundleV1` record, chunks included.
- **Folder transport.** Unchanged; it has no lookup and never merges.
- **Mac frame (correction of the page amendment of 2026-12-07).** CloudKit
  does not keep the order of a zone's changes between reads with different
  limits (`observed` 2026-12-07: a read of 100 placed four small records
  first, the reread of four returned three 64 KiB chunks and the head). When
  a page does not fit the 81,946-byte response, the companion therefore reads
  again from the same token, each time limited to the records that fit and
  at least one fewer than before, until the page fits; one record always
  fits. It replaces "reads once more ... limited to the leading records that
  fit".
- **Condition.** Spike S1 showed a change token from one device accepted
  by another device of the same account (design section 9); tokens a week
  old, across a history compaction, and in Production are not shown, so the
  fallbacks stay.

## ADR 0007 amendment: verification checkpoint seam (phase 2a)

`user-confirmed` (2026-12-07, accepted by the coordinator under the maintainer's overnight mandate; confirmed by the maintainer on 2026-12-08), and moved verbatim into ADR 0007 as "Amendment: verification checkpoint seam (2026-12-07)"; the text below is history.

- Verification builds of the Mac app may write a checkpoint of the
  established workspace of the test Apple Account, so that phase 2a can be
  verified before release writers exist. Product behavior does not change:
  no release or candidate build writes a checkpoint.
- **Controls.** The Build, Release proof, Entry, and Use controls of the
  2026-10-09 amendment apply. The launch-argument handler holds the
  synchronization lock and runs only while a workspace is established.
  Before any write it asks a verification-only companion operation, which
  answers only in a companion built with `POSATO_VERIFICATION`, without the
  Production container entitlement and signed Apple Development; a release
  companion rejects its code as unknown. It then runs one exchange pass,
  which must end completed, and writes through the ordinary bundle save.
- **Writer.** When its process has not authored yet, the seam first authors
  one kind 19 change, so the signer is a registered author of this process.
  It seals only at the revision the completed pass left, with nothing
  pending. It neither prunes nor retires authors and does not apply the
  daily and 100-operation rules of **Writing**. A head that already exists
  ends the seam; its chunks stay in the zone until the workspace is
  removed.
- **Use.** Only in a Tart clone on the test account, while every other
  linked device is a verification device of that account; never while a
  release build of the account is expected to keep receiving.

## Threat model rows (proposed changes)

`user-confirmed` (2026-12-07, accepted by the coordinator under the maintainer's overnight mandate; confirmed by the maintainer on 2026-12-08), and moved verbatim into the Apple MVP threat model; the text below is history.

- **`T-02`**, add to controls: "checkpoint chunks validated like bundles
  (header, context, AEAD, signature, canonical decoding, bounds, signer
  among the checkpoint's authors) before any merge; chunk hashes from an
  authenticated head."
- **`T-03`**, add to controls: "checkpoints merge as a join that never
  removes state or an author; a token is committed only with the merged
  state; covered sequences only with the author's signed operation; a
  covered duplicate with another key is a sequence conflict." Add to
  residuals: "a joining device trusts the state a workspace-key holder wrote
  in a checkpoint, including a token that may skip changes, or an author
  table that leaves out or retires an author whose later operations then
  stay staged on the joiner, or that binds an author the joiner has not
  seen to another key so that author's real operations stop the joiner's
  sync; this exceeds `R-01` only in that it hides changes from the joiner
  (decision D6, accepted as an `R-01` extension)."
- **`T-06`**, add to residuals: "the padded size of a checkpoint and the days
  on which checkpoints are written."
- **`T-14`**, add to controls: "checkpoint chunks are bundle records, so
  removal and the leftover sweep delete them; a chunk is skipped in the
  feed whatever its workspace."
- **`A-04`**, add: "the replica's merged checkpoints (sealed chunks, their
  decoded state, horizon, merge time) and the identifiers of retired authors
  they carry."
