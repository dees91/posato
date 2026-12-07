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

- **Purpose.** A checkpoint carries a replica's mergeable state so that a
  device can reach the current state without the operation history. It is
  not an operation: it has no author sequence and no total-order position.
- **Envelope.** Magic `PSC1`, envelope format 1, algorithm suite 1, a 16-byte
  random checkpoint identifier, the horizon `H` (head chunk), the workspace,
  transport-epoch, and key-epoch identifiers, a 32-byte random salt, and the
  ciphertext length, as the authenticated header. The content key is
  HKDF-SHA-256 of the workspace key and salt with info
  `app.posato.sync.checkpoint-key.v1`, the three context identifiers, and the
  checkpoint identifier. AES-256-GCM with a zero nonce, one seal per key. An
  Ed25519 signature over `app.posato.sync.checkpoint-signature.v1`, the
  length-prefixed header, and the ciphertext, by the writing author's key,
  whose public key is inside the plaintext. No plaintext or unsigned path.
- **Plaintext.** Canonical positional encoding: the horizon `H`, the smaller
  of the writer's clock and the greatest HLC physical time in its state; the
  author table without retired authors; every per-key register; removed set
  and schedule identifiers; the ever-present bits; schedule skips, ends,
  breaks, and break ends dated at least `day(H) - 3`; every session start
  whose mandatory end is after `H - 72 h`, and of the older ones the two
  greatest-order starts of distinct sessions; verbatim, the bundles of every
  accepted operation behind a gap and every staged bundle, at most 128
  together; the highest kind the writer understands and, verbatim within
  256 KiB, every retained operation of a higher kind; per unretired author
  the highest contiguous covered sequence and the bundle of that operation;
  the writer's retired authors; an opaque transport token of at most 16 KiB or
  none. Lists are sorted and unique; trailing bytes and unknown versions are
  rejected; a decoded checkpoint re-encodes to the same bytes.
- **Bounds.** At most 512 KiB of plaintext, padded to 16, 32, 64, 128, 256, or
  512 KiB.
- **Merge.** Only an empty replica merges a checkpoint, and an established
  replica whose token expired if the maintainer allows it (decision D5). A
  merge is a join: it can add facts and raise registers, never remove one. A
  merge never removes or retires an author the replica holds. A covered
  sequence is accepted only with that author's operation at that sequence,
  validated as an ADR 0006 bundle. The verbatim bundles go through ordinary
  validation. A checkpoint whose `H` is more than one hour ahead of the
  receiver's clock is not used. Author keys in a checkpoint must equal any key
  the replica already holds for that author; otherwise the checkpoint is
  rejected as a `sequence-conflict`. Staged bundles behind a gap stay staged.
- **Retirement.** A writer lists as retired only its own earlier authoring
  incarnations whose every operation the checkpoint covers. The replica keeps
  the identifiers of earlier incarnations locally for this; they are never
  diagnosed.
- **Writing.** Only after a pass that ended completed with no pending
  bundles; at most once per UTC day; only when at least 100
  operations were applied since the newest known checkpoint or it is older
  than 7 days. Writing starts one release after reading.
- **Domain capacity, reduction version 2.** Every replica of a
  checkpoint-reading release, once 2,048 distinct domains were ever present,
  make present the 2,048 domains whose winning present operation orders first
  among domains present by their last-write register in live sets, and report
  capacity for the rest (decision D2). Until the first checkpoint is written,
  the previous release still receives and keeps the sequential rule, so above
  the bound the two can show different capacity outcomes.
- **Evaluation.** Pruned facts cannot change the evaluation at any instant
  `t >= H - 24 h`; replicas holding more old facts
  than others may expose different projections only in facts no evaluation
  reads.
- **Compatibility.** Releases before the reader meet a checkpoint chunk as a
  malformed bundle: they stop receiving and still publish, until they
  update.
- **Security notes.** As for operations, a checkpoint proves only
  workspace-key possession (`R-01`). A forged checkpoint can give a joining
  device a false state or a token that skips changes, and an expired replica
  extra facts; it cannot remove state or claim another author's future
  sequences. Equivocation
  inside a covered range is not detected by a replica that never held those
  operations.

## ADR 0007 amendment: checkpoint records and joining from a checkpoint (phase 2a)

- **Records.** A checkpoint is stored in chunks, each a separately sealed
  `PSC1` envelope of at most 65,536 bytes in a create-only
  `PosatoEncryptedBundleV1` record. Chunk names are random canonical UUIDs.
  The head chunk's name is the UUIDv4 form of `HMAC-SHA-256(workspaceKey,
  "app.posato.sync.checkpoint-name.v1" || workspaceId || utcEpochDay)` and
  lists the other chunks' names and SHA-256 values. Chunks are saved first and
  the head last. A head that already exists with other bytes means another
  writer won that day; the loser deletes its own chunks, best effort. No new
  record type, field, or index: the Production schema does not change.
- **Join.** After the anchor and key steps, a fresh replica fetches the head
  names of the last 64 days in one request by name, takes the newest valid
  head that passes every check (older heads otherwise), fetches its chunks,
  and commits the merged state and the token in one
  transaction. It then continues the change feed from that token. Without a
  usable checkpoint or token it reads from the empty token as before.
- **Token expired.** If decision D5 allows it, an established replica whose
  token expired merges the newest checkpoint and continues from its token,
  instead of reading from the empty token.
- **Feed.** A `PSC1` chunk in the change feed is always skipped; it never
  stops consumption. A chunk of
  another context is skipped like a foreign bundle.
- **Removal and sweep.** Unchanged: they delete every
  `PosatoEncryptedBundleV1` record, chunks included.
- **Condition.** This amendment depends on spike S1 showing that a change
  token from one device is accepted by another device of the same account and
  returns only later changes. If it fails, the join uses the creation-time
  query of the design's option J2, which needs a separate amendment.

## Threat model rows (proposed changes)

- **`T-02`**, add to controls: "checkpoint envelopes validated like bundles
  (header, context, AEAD, signature, canonical decoding, bounds) before any
  merge; chunk hashes from an authenticated head."
- **`T-03`**, add to controls: "an incremental summary checkpoint with an
  accepted-set digest; checkpoints merge as a join that never removes state;
  a token is committed only with the merged state; covered sequences only
  with the author's signed operation." Add to residuals: "a joining device
  trusts the state a workspace-key holder wrote in a checkpoint, including a
  token that may skip changes, or an author table that leaves out an author
  whose later operations then stay staged on the joiner; this exceeds `R-01`
  only in that it hides changes from the joiner, and needs the maintainer's
  acceptance."
- **`T-06`**, add to residuals: "the padded size of a checkpoint and the days
  on which checkpoints are written."
- **`T-14`**, add to controls: "checkpoint chunks are bundle records, so
  removal and the leftover sweep delete them; a chunk of another workspace is
  skipped."
- **`A-04`**, add: "the replica's mergeable state, its summary row, and the
  identifiers of this device's earlier authoring incarnations."
