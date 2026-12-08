# Design: join time and everyday sync cost independent of history

- **Status:** design reviewed; decisions D1-D6 `user-confirmed` (2026-12-07),
  each option A, recorded in [the execution record](../executions/sync-bounded-join.md#decisions).
  The proposed ADR and threat-model text stays `agent-delegated` until its
  phase's pull request. Phase 1 is merged (#260); spike S1 is done
  (section 9).
- **Brief:** [sync-bounded-join.md](sync-bounded-join.md)
- **Proposed authority text:**
  [sync-bounded-join-proposed-adr.md](sync-bounded-join-proposed-adr.md)
- **Builds on:** PR #258 (`sync-fast-join`): pages of 100, one transaction per
  page, author-sequence order. Its branch was read at `ad97afc3`.

## 1. Problem and evidence

`observed` (PR #258 and the join measurement of 2026-12-07, test iPhone):

- A fresh join of about 1,970 operations takes 25.7 s from the press to the
  last page (20 pages). `main` took 2,239 s.
- The local cost per page still grows: 0.07 s at the start, 0.65 s near
  2,000 operations, about 0.29 s more per page for each 1,000 operations
  already applied. Round trips cost about 0.45 s each.
- Reading the change feed from an empty token returns every deletion entry.
  The `stats` seam read 1,970 deletion entries in 33 pages of up to 100 with
  no fields, in 23 to 24 s including the app launch in the VM (runs
  `20261207-105906-c738`, `20261207-121734-bb57`). So even a field-free walk
  costs about 7 ms per change.
- The number of deletion entries a fresh token returns has dropped without a
  zone deletion twice (212 to about 90 on 2026-12-06; 3 deletions in `stats`
  against 197 seen by a consumer on 2026-12-07). `hypothesis`: CloudKit
  compacts a zone's change history from time to time. Apple does not document
  how long tokens or deletion entries live; `changeTokenExpired` exists, so
  tokens can expire.

`observed` in the code (branch `sync-fast-join`):

- `SyncWriter.projection()` and `sessionSnapshot` run `SyncReducer.reduce`
  over every accepted operation on each call; a pass calls them from several
  reconcilers (`AppleSync`, `ScheduleSync`, `SessionReconciler`,
  `PolicyReconciler`, `SessionTransitionOwner`).
- Each store mutation reads and compares the whole replica
  (`SqlSyncReplicaStore.mutate`, `SyncCommitReconciler`). A local edit pays
  this too, so an edit gets slower as the workspace ages.
- Every writer open decrypts and verifies the signature of every accepted
  bundle (`SyncReplicaSnapshot.isAuthenticatedBy`). On the iPhone the writer
  opens at least once per launch.
- Native page collectors treat every changed record that is not the anchor
  as a bundle; a record of any other type, or a bundle record whose payload
  does not start with `PSE1`, ends consumption as action required. Removal
  and the fresh-attempt sweep delete only `PosatoEncryptedBundleV1` records
  and the anchor.

### Estimates on `main` after PR #258 (`inferred`)

Model per page of 100: about 0.7 s network plus
`0.07 s + 0.29 s x (applied / 1,000)` local. It gives 21 s for 2,000
(measured 25.7 s), so it is slightly optimistic. Profiles come from the
measurement report (low about 3, typical about 8, heavy about 18 operations
a day). Times exclude the link phase (about 5 to 7 s today).

| Profile | 1 year | 5 years |
| --- | --- | --- |
| low | 1,100 ops: ~10 s | 5,500 ops: ~1.5 min |
| typical | 2,900 ops: ~35 s | 14,600 ops: ~7 min |
| heavy | 6,600 ops: ~2 min | 33,000 ops: ~30 min |

On a poor connection (about 1.5 s per round trip) the network part roughly
triples. The goal is a few seconds on a good connection and at most a few
tens of seconds on a poor one, at any age.

## 2. The key property: format-1 reduction is almost order-insensitive

The checkpoint and the incremental local state below both rest on one
property of the ADR 0006 reduction, checked against
`SyncReducer.kt` (`observed` reading, to be proven by the tests in section 6):

| Part of the projection | Rule | Mergeable summary per key |
| --- | --- | --- |
| Author applicability | contiguous prefix from registration | author id, public key, highest contiguous sequence |
| Website in a set (kinds 2, 3, 14, 15) | last operation in total order wins | greatest operation order and present/absent |
| Website window (kind 22) | greatest kind 22, ignored before the greatest removal | greatest kind 22 and greatest removal order; ruled flag |
| Set name, default, application policy | greatest order wins | greatest put / default / policy operation |
| Set and schedule removal | remove wins whatever the order | removed id set (grows only) |
| Set and schedule caps (10) | puts in total order, removed ids excluded first | earliest put order per id; cap = first 10 by earliest put |
| Schedule content | greatest-order put per id; a refused schedule keeps its latest put | greatest-order put per id |
| Optional kinds 128-255 | retained, no projection | the operations themselves (carried verbatim) |
| Skips, ends, break ends, kind 19 | grow-only sets | the set |
| Break winner | earliest start, then smallest order | minimum register |
| Sessions | starts grouped by id; two distinct starts quarantine; end wins | per id: up to two distinct starts, ended flag |
| Session candidate | greatest-order eligible start with `start <= t` | derived from the per-id summaries |

Every row is a join-semilattice: merging two summaries, or a summary and one
operation, gives the same result in any order, and merging something already
merged changes nothing. The one exception is the **domain capacity** of
2,048 unique domains, which ADR 0006 evaluates sequentially: a refusal
depends on the history, a later removal does not undo it, and a late
operation can reclassify outcomes (`SyncReducer.kt:417-419`). The current
count says nothing about it. What does bound it: the number of distinct
domains that ever had a present operation in the history. While that number
stays below 2,048, no prefix of any delivery order can reach the cap, so
capacity never applies and the reduction is order-insensitive. The local
stores already refuse more than 2,048 unique domains
(`SqlLocalPolicyStatements.kt:131`), so the bound is crossed only when
devices add many domains concurrently near the cap.

Two kinds of accepted operation are not reflected in the per-key summaries
and must travel verbatim: operations of a known author held behind a
sequence gap (`SEQUENCE_GAP`, `SyncReducer.kt:229-252`), which are accepted
rows but not applicable, and optional kinds, which a later release may
interpret.

Consequences:

- A replica can keep this **mergeable state** and update it per operation in
  any arrival order, with the same projection as a full replay, except near
  the domain cap.
- A **checkpoint** that holds this state can be merged into any replica at
  any time, and checkpoints from different writers never conflict.
- Late operations (authored before a checkpoint, published after it) merge
  exactly; nothing needs to be dropped or re-timed.

The per-operation `audit` list is the only history-sized output; its two
consumers need only "a capacity outcome exists" (`PolicyReconciler.kt:151`)
and "this session start is behind a gap"
(`SyncReplicaSnapshotValidation.kt:27`), both derivable from the state.

## 3. Options considered

### Everyday cost

- **E1, incremental mergeable state (chosen).** Keep the section 2 state in
  memory in the writer and in the store; apply each accepted operation in
  O(log n); `projection()` returns the cached value. Replace the full
  before-and-after replica compare with a constant-size summary row: revision,
  counts, an incremental digest of the accepted set, clock and progress. The
  open-time check recomputes the digest over all rows. Exact by section 2;
  falls back to a full replay for good once 2,048 distinct domains were ever
  present. No format or schema change.
- **E2, cache the projection and invalidate on every change.** Smaller, but a
  page or a local edit still pays one full reduce and the full store compare.
  Rejected: it keeps cost growing with age.
- **E3, rely on compaction alone.** Rejected as the first step: it needs the
  format change and still leaves the per-commit compare.

### Bounded join

- **J1, encrypted mergeable checkpoint plus the writer's change token
  (chosen, gated by spike S1).** A device that is caught up writes the
  section 2 state as an encrypted, signed checkpoint, together with the
  CloudKit change token it had reached. A joiner fetches the newest
  checkpoint by name, merges it, and continues the change feed from that
  token, so it reads only the changes since the checkpoint and holds an
  ordinary token for everyday sync. It never walks the history, so deletion
  entries do not matter. A change token is a position in the zone, usable by
  another device of the same account: `observed` by spike S1 (section 9),
  though Apple does not document it, so the J4 fallback stays.
- **J2, checkpoint plus a query for newer records (fallback if S1 fails).**
  Index the bundle record type's creation time (`QUERYABLE`, `SORTABLE`) and
  query records created after the checkpoint, minus a margin, deduplicated.
  Queries never return deletions. The joiner then has no token: it either
  syncs by query permanently (overlap margin, eventual index consistency is a
  residual) or walks the history in the background. Needs a Production schema
  change and an ADR 0007 amendment ("no queryable index").
- **J3, zone generations.** Each generation's zone holds a checkpoint and the
  operations since; the anchor or a directory record names the current one;
  old zones are deleted after a grace period. It bounds the history by
  construction but brings back zone deletion, a mutable or versioned
  directory, migration of late operations between zones, and devices that
  return after their zone is gone. The 2026-12-06 one-zone-per-workspace
  proposal was rejected after an independent review (its six Required
  findings are not in the repository); J3 has the same classes of risk.
  Kept only as the answer if both S1 and J2 fail.
- **J4, checkpoint plus a full field-free walk.** Works without S1 or a
  schema change, but costs about 7 ms per change (about 4 min at 33,000), and
  a field-free walk cannot tell covered records from new ones (author and
  sequence are encrypted), so every record's fields must be read anyway.
  Kept only as the recovery path when no checkpoint is usable.
- **J5, an archive of all bundles.** Exact without semantic work, but grows
  with history (about 12 MB at 33,000 operations). Rejected.

### Compaction

- **C1, local compaction only (chosen, last phase).** After a replica holds a
  merged checkpoint state, it may drop accepted rows the state covers, which
  bounds open-time validation and storage.
- **C2, deleting covered bundle records from the zone.** Each deletion adds a
  deletion entry to the change feed, a device offline past it cannot read
  the deleted operations, and no device registry says when every device has
  passed. With J1 the zone history no longer affects joins, and quota is
  negligible (about 2.3 MB a heavy year, `SYNC-017`). Rejected for now.
- **C3, zone rotation.** See J3.

## 4. Chosen design

### 4.1 Mergeable replica state (phase 1, no format change)

- One shared Kotlin type holds the section 2 summaries, the author table, and
  the staged bundles. `apply(operation)` and `merge(other)` are its only
  mutators. `materialize()` produces today's `SyncProjection` minus `audit`;
  capacity and gap facts become fields.
- Domain capacity: each (set, domain) register carries an ever-present bit,
  merged by OR; the count of distinct domains with the bit set is derived
  from them. Below 2,048 the
  incremental state is exact. From 2,048 on, the replica switches for good to
  replaying the full accepted set with `SyncReducer.reduce` per change
  (today's cost). This keeps format-1 semantics bit for bit in phase 1, and
  the capacity outcome (`PolicyReconciler.kt:150-153`) comes from whichever
  path is active.
- Accepted operations behind a gap and optional kinds stay as rows, as today;
  the state records them as not applicable or not projected.
- Store: a summary row with revision, accepted, staged and pending counts, a
  digest of the accepted set (sum modulo 2^256 of SHA-256 over each accepted
  operation's canonical bytes, updated per row), clock state, and progress.
  A mutation writes only its delta and the new summary, guarded by the
  expected revision and digest. Open reads every row once, recomputes the
  digest and the state, and keeps the existing authentication of every
  bundle until phase 3 removes the need (measured first, see `AC-02`).
- The ADR 0006 writer checkpoint ("exact retained bytes") becomes the
  summary: a missing, regressed, or different accepted set changes the
  digest; a lost transaction that also lost its summary row is caught at the
  next open, as today. Local tampering stays `R-02`.

### 4.2 Checkpoint (phase 2, a format addition)

**Content** (canonical positional encoding as in ADR 0006):

- the horizon `H`: the smaller of the writer's clock and the greatest HLC
  physical time in its state;
- the state of section 4.1 after pruning: author table (unretired authors
  only), all per-key registers with their ever-present bits, removed ids,
  schedule and break facts dated at least `day(H) - 3`, every session start
  whose mandatory end is after `H - 72 h`, and of the older eligible (not
  quarantined) starts the two greatest-order ones of distinct sessions (the
  greatest one shadows every pruned start; the second covers one late
  conflicting start that quarantines it, an equivocation by a key holder);
- verbatim, the bundles of every accepted operation behind a gap and every
  staged bundle, at most 128 together (the staging cap); a writer with more
  writes no checkpoint;
- the highest operation kind the writer understands, and verbatim every
  retained operation of a kind above it (optional kinds today), within a
  separate budget of 256 KiB of the plaintext; a later writer that
  understands a kind summarizes it instead. Over budget, no checkpoint is
  written and the record of that release must say how it will be bounded;
- per unretired author, its highest contiguous covered sequence together
  with the bundle of that operation, signed by the author. A joiner verifies
  that bundle, so a checkpoint cannot claim an author's future sequences
  without that author's key;
- the writer's opaque change token at the moment its state was complete
  (J1), or none;
- the writer's retired authors: its own earlier incarnations whose every
  operation the checkpoint covers. Retired authors leave the author table.

Why pruning keeps evaluation exact (`inferred`, to be property-tested): a
session lasts at most 24 hours, so a start ending at or before `H - 72 h` is
expired at every `t >= H - 24 h`, which includes every joiner whose clock is
not more than a day behind the writer's. It matters only as the candidate
that shadows others: the kept greatest-order older start has its start
before `t` and a greater order than every pruned start, so it dominates them
exactly as in a full replay (Concluded, not None). More than one late
conflicting start against the kept older starts is an `R-01` equivocation
and may change the candidate from Concluded to another start. A
dated fact older than `day(H) - 3` cannot touch an occurrence running at such
a `t` in any time zone. A late operation re-adds an old fact harmlessly. A
joiner rejects a checkpoint whose `H` is more than one hour ahead of its own
clock (a writer with a fast clock), and uses an older head or the full walk.

**Envelope.** A new envelope magic `PSC1`, suite 1 primitives with separate
domain strings: key `HKDF(workspaceKey, salt,
"app.posato.sync.checkpoint-key.v1"
|| context || checkpoint id)`, AES-256-GCM with the header as AAD, Ed25519
signature by the writer's current author key over a
`app.posato.sync.checkpoint-signature.v1` preimage. The signer's public key
is inside the encrypted content. Authenticity therefore equals that of an
operation: workspace-key possession (`R-01`).

**Storage.** Each chunk is a separately sealed `PSC1` envelope of at most
65,536 bytes including its header, tag, and signature, stored in a
`PosatoEncryptedBundleV1` record with a random UUID name. The head chunk's
name is `UUIDv4(HMAC-SHA-256(workspaceKey,
"app.posato.sync.checkpoint-name.v1" || workspaceId || utcEpochDay))`, where
the UTC epoch day is the writer's clock. The head lists the other chunks'
names and SHA-256 values. Using the existing record type means no Production
schema change, and removal and the leftover sweep of every released version
already delete them. The total is padded to the next of 16, 32, 64, 128,
256, 512 KiB. Chunks left by a crash or a lost head race are deleted by
their writer when it can; otherwise removal sweeps them. The additive digest
of section 4.1 detects accidental loss, not tampering.

**Writing** (phase 2b, one release after the reader):

- only after a pass that ended completed, with no pending bundles, at most
  once per UTC day (the head name is the arbiter:
  create-only, the loser deletes its own chunks), and only when at least 100
  operations were applied since the newest known checkpoint or it is older
  than 7 days;
- chunks first, head last, so a visible head always has its chunks.

**Joining** (phase 2a):

1. After the anchor and key, compute the head names for the last 64 days and
   fetch them in one batch by name; take the newest valid head (older
   windows of 64 days when none, up to 2 years). A head with an unknown
   version, an `H` ahead of the joiner's clock, or a failed check is passed
   over for the next older one.
   `H` is in the head's authenticated header, so a head can be passed over
   before its chunks are fetched.
2. Fetch its chunks in one batch (on the Mac one companion request per chunk,
   since a chunk fills the 81,946-byte response frame), check the hashes,
   decrypt, verify, decode, and merge into the empty replica in one
   transaction together with the token. The verbatim bundles go through the
   ordinary ADR 0006 validation as if fetched.
3. Continue the change feed from the token. Covered operations merge as
   no-ops. `PSC1` chunks met in the feed are skipped, always.
4. No usable checkpoint, an expired checkpoint token, or a rejected
   checkpoint: today's walk from the empty token (J4), which stays correct.

`TokenExpired` on an established device may use the same steps (merge the
newest checkpoint, continue from its token) instead of walking from the empty
token; decision D5 in the record.

**Who merges.** Only a joining (empty) replica, and an established replica
whose token expired if D5 allows it. Merging is a join: it adds facts and
raises registers, never removes a fact the replica holds, and covered
sequences come only with the author's own signed operation. A forged
checkpoint from a workspace-key holder can therefore give a joiner a false
state or a token that skips changes, and give an expired replica extra
facts; on a replica that already holds an author, it cannot suppress that
author's future operations (on a joiner this remains residual D6).

### 4.3 Compatibility

- Phase 1 changes nothing on the wire.
- Domain capacity in phase 2: a joiner built from a checkpoint has no history
  to replay. Below 2,048 ever-present domains nothing changes. From 2,048 on,
  every replica of release N and later, with or without history, uses a
  final-state rule (reduction version 2, decision D2): among domains present
  by their last-write register in live sets, the 2,048 whose winning present
  orders first are present and the rest report capacity. Release N-1 keeps
  the sequential rule and still receives until release N+1 writes the first
  checkpoint; in that window, and only above the bound, N-1 and N devices
  can show different capacity outcomes. Stated in D2.
- Phase 2a (release N) reads checkpoints and skips `PSC1` chunks in the feed
  without stopping. Phase 2b (release N+1) writes them. Releases before N
  meet a `PSC1` chunk in the feed as a malformed bundle and stop receiving
  (action required) while still publishing, as with every earlier format
  addition; the release notes say "Update Posato on your other devices to
  keep them in sync."
- The folder transport keeps working unchanged; checkpoint files there are
  a later phase.

### 4.4 What remains linear

- Removal and the leftover sweep still walk the history from an empty token
  (ADR 0007), now about 7 ms per change. Out of scope; J2 or J3 would also
  bound them.
- The author table grows with incarnations that are never retired (devices
  that were uninstalled or crashed for good), and the website registers with
  every website ever removed. Both depend on use, not on time.

## 5. Expected join time (`inferred`)

Good connection: about 0.45 s per round trip. Poor: about 1.5 s per round
trip and 1 Mbit/s. State size: low about 16 KiB, typical about 64 KiB, heavy
about 128 KiB after padding. Times exclude the link phase.

| Profile and age | Today (#258) | Phase 1 | Phase 2 (J1), good / poor |
| --- | --- | --- | --- |
| low, 1 y | ~10 s | ~8 s | ~2-3 s / ~8-12 s |
| typical, 1 y | ~35 s | ~22 s | ~2-3 s / ~8-12 s |
| heavy, 1 y | ~2 min | ~50 s | ~3 s / ~10-15 s |
| low, 5 y | ~1.5 min | ~40 s | ~2-3 s / ~8-12 s |
| typical, 5 y | ~7 min | ~2 min | ~2-3 s / ~8-12 s |
| heavy, 5 y | ~30 min | ~4 min | ~3 s / ~10-15 s |

Phase 2 reads at most about a week of operations after the checkpoint (two
pages for the heavy profile). Phase 1 alone meets the target only for about
the first year of typical use. Everyday cost after phase 1: a local edit or
one incoming page no longer reads the replica; the writer open still
authenticates every bundle until phase 3.

## 6. Correctness and how it is tested

Invariants, each with tests written failing first against stubs:

- **I1 replay equivalence.** For any valid operation set whose distinct
  ever-present domain count is below 2,048, any delivery order, duplicates,
  gaps, staging, and any split into checkpoints merged in any order,
  `materialize(state)` equals `SyncReducer.reduce` without `audit`; at or
  above it, phase 1 equals it by replay and phase 2 equals the version 2
  rule. Randomized generators over every kind 1-22 and optional kinds,
  conflicting session starts, removals before and after puts, gaps (including
  a checkpoint written while a known author's operation sits behind a gap,
  then the missing operation arriving) and late registrations.
- **I2 lattice laws.** `merge` is commutative, associative, idempotent;
  merging an operation equals merging a one-operation state.
- **I3 pruning.** For every `t >= H - 24 h`, evaluation (session candidate,
  schedule occurrence, break, window) over the pruned state equals evaluation
  over the unpruned one, including late operations after the prune, a late
  conflicting start for a kept start, and writer clocks ahead of or behind
  the joiner's.
- **I4 encoding.** Cross-target golden vectors for the checkpoint plaintext,
  envelope, head name derivation, and tamper, truncation, wrong context,
  wrong key, and oversize cases on the JVM and the iPhone.
- **I5 token safety.** A checkpoint is written only with no pending bundles
  after a completed pass, and carries every accepted-but-not-applicable and
  staged bundle; a joiner commits the token only with the merged state; a
  crash between leaves nothing.
- **I6 covered sequences.** A checkpoint whose covered sequence for an author
  is not backed by that author's signed operation is rejected.
- **E2E.** Test iPhone joins of about 2,000 and about 6,000 operations (`-t
  device --udid` of the test iPhone), before and after; a Mac clone joining
  from an iPhone-written checkpoint and the reverse (needs the `peer` golden);
  a device that removes and re-links; a release-before-N device meeting a
  checkpoint (stops receiving, keeps publishing). The Mac-to-Mac and
  iPhone-to-Mac joins need the `peer` golden, which does not exist on this
  machine (`VM_UNAVAILABLE`): a blocker to clear before phase 2a.

## 7. Security notes

- No new key, identifier, or capability. A checkpoint can be written only by
  a workspace-key holder, like an operation (`R-01`). A transport attacker
  cannot forge or alter one (AEAD and signature); it can hide newer heads,
  which only makes the joiner read more of the feed.
- A forged checkpoint can give a joiner a false state or a token that skips
  changes, and give a replica that merges after a token expiry extra facts. It
  cannot remove state from a replica, and it cannot suppress another author's
  future operations on a replica that already holds that author, because
  covered sequences need that author's signature and a merge never removes or
  retires an author the replica holds. On a joiner, a forged checkpoint that
  omits or retires author X stages X's later operations for good (X's
  registration lies before the token); part of D6. A key holder can already
  author any operation (`R-01`); a false token that hides changes from a
  joiner is a new residual for the maintainer to accept.
- Metadata: a checkpoint reveals the padded size of the state (roughly the
  number of websites) and the day pattern of writes. Head names are keyed, so
  the provider cannot predict them; it sees them as ordinary bundle records.
- Cost: every device downloads each checkpoint's chunks in its everyday feed
  and skips them, at most about 128 KiB a day for the heavy profile.
- A checkpoint holds the same `A-01` and `A-02` data as the operations and
  stays out of diagnostics.

## 8. Phases

| Phase | Content | Format or schema | Size (rough) | Risk |
| --- | --- | --- | --- | --- |
| 1 | Mergeable state, summary-row checkpoint, cached projection | none; ADR 0006 amendment for the writer checkpoint | L: about 1,500 lines of Kotlin and 1,500 of tests | High: convergence core |
| S1 | Done 2026-12-07 (section 9). Still open: a token a week old and a token across a history compaction | none (Development, test account) | S | none in product |
| 2a | Checkpoint codec and crypto, head names, batch fetch by name on both platforms, join and `TokenExpired` from a checkpoint, skip in feed | format addition; no Production schema change | XL: about 2,000 Kotlin, 400 Swift, vectors | High: cryptography, cursor |
| 2b | Writing checkpoints: policy, pruning, retirement, padding | none beyond 2a | M | High |
| 3 | Local compaction; open-time check over state plus remaining rows; the terminal-expiry check (`SyncReplicaSnapshotValidation.kt:111-116`) moves to the state's session summaries. Implemented 2026-12-08 as a MAC-authenticated local base (ADR 0006 local compaction amendment); the terminal-expiry check stays on the reduction, which now holds the base | local database migration | M | High: destructive migration |
| later | Folder checkpoints; bounded removal walk (J2 or J3) | separate decisions | | |

Phase 1 can ship alone and helps everyone at once. Phases 2a and 2b must ship
in two consecutive releases.

## 9. Spike S1 result

`observed` (2026-12-07, spike S1, test Apple Account, Development): a change
token written on one device works on the other, in both directions. In a
separate throwaway zone `PosatoSpikeS1` (bundle record type, no schema
change), each side saved a record, read the zone to the end from no token,
saved a second record, and exported the archived token:

- iPhone from the Mac clone's token: exactly the Mac's later record (one
  change, no error); from no token, all three records.
- Mac clone from the iPhone's token: exactly the iPhone's later record.
- Controls: each device's own token returned only its own later record. The
  iPhone's token used after the zone was deleted and recreated failed with
  `changeTokenExpired` (code 21, "client knowledge differs from server
  knowledge"); after the final deletion, `zoneNotFound` (code 26).
- A recreated zone read from no token returned no deletion entries of the
  deleted zone.

What it means for D3 (`user-confirmed` option A): the joiner can continue
from the checkpoint's token, as designed. Not shown: a token that is a week
old or older, a token across a history compaction like the one seen on
2026-12-06, and Production; an expired token falls back as in section 4.2.
Phase 2a keeps the fallback and records the age of every token it uses.
