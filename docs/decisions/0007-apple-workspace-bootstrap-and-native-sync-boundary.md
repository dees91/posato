# ADR 0007: Define Apple Workspace Bootstrap and the macOS Native Sync Boundary

## Status

- **Status:** Accepted
- **Date:** 2026-08-28
- **Decision owner:** Project maintainer
- **Provenance:** `user-confirmed`

## Context

[ADR 0002](0002-synchronization-trust-and-workspace-modes.md) selects one
personal Apple workspace, CloudKit Private Database transport, synchronizable-
Keychain workspace-key delivery, and Apple Account plus iCloud Keychain trust.
[ADR 0006](0006-apple-mvp-encrypted-operation-and-convergence.md) freezes the
opaque encrypted bundle and its workspace, transport-epoch, and key-epoch
context. Neither decision defines the exact CloudKit mailbox, Keychain item,
concurrent bootstrap arbitration, or macOS access path.

The macOS product host is a JVM process and cannot call CloudKit or Keychain
directly. The existing `app.posato.macos.helper` is an enforcement process with
proxy, application-observation, and later browser-presentation responsibilities.
Giving it synchronization entitlements would expose the workspace key to a
larger parser and enforcement attack surface and would contradict its accepted
ownership.

`observed`: the read-only feasibility checkout at revision
`bcdc8ce9b91ecb7569c2d98b568d5fd64c25455c` proved synchronizable-Keychain and
private-CloudKit exchange on one physical Mac and iPhone, create-if-absent
secure-item behavior, delayed-key outcomes, bounded native errors, and exact
cleanup. Its combined helper, persistent device identity, schema, identifiers,
and runtime remain prototype choices rather than product authority.

The MVP needs the smallest contract that lets `SYNC-004` through `SYNC-010`
implement independently without inventing another workspace, replacing a
missing key, or exposing Apple framework types to common Kotlin.

## Decision

### Native ownership

The iOS application calls its narrow native CloudKit and Keychain adapters
directly. The macOS JVM application uses a separate signed Swift synchronization
companion with bundle identifier `app.posato.macos.sync`.

The companion is embedded at one fixed application-owned path, runs with normal
user privilege only for a bounded synchronization request, and exits afterward.
It owns only native CloudKit and Keychain mechanics. It has no enforcement,
product-policy, merge, root, installation, background-agent, listener, shell,
or general command responsibility.

The JVM launches the companion with private inherited pipes. The application
verifies the expected embedded companion before use, and the companion verifies
the signed parent and package relationship before accepting a frame. The
protocol uses one bounded major version, allowlisted operations, bounded frame
and field sizes, request identity, deadlines, cancellation, and structured
outcomes. Secrets never enter arguments, environment variables, logs, native
error text, or diagnostics. No custom pipe encryption is added to the fixed
signed process relationship.

Shared Kotlin owns bootstrap state, validation, candidate persistence,
reconciliation, and user-visible semantic status. Native adapters return only
platform-neutral values and outcomes. Apple objects, raw account identifiers,
provider exceptions, and raw error descriptions stay inside the native edge.
The only account-derived value that crosses this boundary is the local opaque
binding defined below.

The new companion requires one explicit App ID. `SYNC-003` registers
`app.posato.macos.sync`, enables iCloud/CloudKit, and associates only the
existing `iCloud.app.posato.sync` container. It creates no App Group or second
container. `SYNC-006` and `SYNC-008` own the target, packaging, entitlements,
provisioning, signing, signed-artifact verification, and concrete IPC schema.

### CloudKit mailbox

Apple synchronization uses only the current account's private database in the
existing `iCloud.app.posato.sync` container. Format 1 owns one custom record
zone named `PosatoSyncV1` with the current-user owner.

Zone existence and anchor existence are separate provider facts. Before any
anchor read, the native adapter fetches that exact zone under the expected
account binding. If it is definitively absent and no local workspace is
established, bootstrap may save only that same zone and must confirm it with an
exact fetch before continuing. A successful save, duplicate response, timeout,
or lost response is reconciled by fetching the same zone; retry may save only
that fixed identity while its absence is proven under the expected binding. No
additional bootstrap zone state is persisted. A crash resumes by fetching the
fixed zone again, and concurrent creators converge on that zone while the
anchor remains the sole workspace arbiter.

If the exact zone is definitively absent after a local workspace is established,
the common coordinator reports `action-required`. It does not recreate the zone,
treat the anchor as absent, create a candidate, or clear local or pending work.

The zone contains two record types:

| Purpose | Record type and identity | Exact fields |
| --- | --- | --- |
| Workspace anchor | `PosatoWorkspaceV1`, fixed record name `workspace` | `workspaceId`, `transportEpochId`, and `keyEpochId`, each `BYTES` of exactly 16 bytes |
| Encrypted mailbox bundle | `PosatoEncryptedBundleV1`, record name equal to the canonical lowercase UUID text of the 16-byte ADR 0006 bundle identifier | `payload`, `BYTES` containing the complete immutable ADR 0006 bundle, at most 65,536 bytes |

Both record types are immutable and create-only. Creating an absent record uses
the server-record-unchanged save policy. An existing byte-identical record is an
idempotent success; the same record identity with different fields or bytes is
an integrity conflict. Every field set, type, length, record name, record type,
zone, and owner is validated before common code constructs state.

The schema has no duplicated bundle identifier, format field, queryable index,
plaintext operation or policy field, `CKAsset`, shared/public database record,
general metadata map, or transport-owned merge rule. Record-type names carry
the version. Production schema deployment, subscriptions, engine-state
persistence, retry timing, quota policy, and mailbox retention remain with
their named implementation and release tasks.

### Synchronizable-Keychain item

The iOS application and macOS synchronization companion share one versioned
generic-password item contract:

| Attribute | Format 1 value |
| --- | --- |
| class | `kSecClassGenericPassword` |
| service | `app.posato.sync.workspace-key.v1` |
| account | canonical lowercase UUID text of `workspaceId` |
| access group | signed value whose public suffix is `app.posato.sync`; the resolved team prefix is never recorded |
| synchronizable | `kSecAttrSynchronizable = true` |
| accessibility | `kSecAttrAccessibleAfterFirstUnlock` |
| macOS keychain | `kSecUseDataProtectionKeychain = true` on every add, read, and delete query |

The value is exactly 84 bytes:

```text
workspaceId[16]
transportEpochId[16]
keyEpochId[16]
workspaceKey[32]
crc32[4]
```

The identifiers use the raw UUIDv4 bytes accepted by ADR 0006. The final four
bytes are CRC-32/ISO-HDLC over the preceding 80 bytes: width 32, polynomial
`0x04C11DB7` represented as reflected `0xEDB88320`, initial value
`0xFFFFFFFF`, input and output reflected, and final XOR `0xFFFFFFFF`. The
unsigned result is stored in network byte order. The checksum detects accidental
corruption; it is not authentication and adds no security claim beyond
fail-closed parsing. Keychain and the accepted Apple trust boundary protect the
item, while authenticated ADR 0006 bundles validate use of the workspace key.

Every query includes the exact class, service, account, access group, and
synchronizable selector, plus the macOS data-protection selector where
applicable. The adapters expose only exact read, create-if-absent, and exact
delete-and-verify-absent:

- absent followed by a successful add is `created`;
- an existing byte-identical value is `identical` and succeeds;
- an existing different value is an integrity conflict and is never replaced;
- `SecItemUpdate`, persistent references, broad deletion, and a synchronized or
  persistent authoring key are forbidden.

### Local account binding

Before workspace-provider access, the native adapter fetches the current
CloudKit user record ID and derives this exact 32-byte value:

```text
SHA-256(
  UTF8("iCloud.app.posato.sync|account-binding|v1")
  || 0x00
  || UTF8(currentUserRecordID.recordName)
)
```

The value is a local equality token, not authentication or product identity.
The raw CloudKit record ID remains native. Shared Kotlin may persist the opaque
binding only in the app-private local database with a bootstrap attempt or the
established local workspace binding. It is never stored in CloudKit or
Keychain, synchronized as application data, displayed, logged, or included in
diagnostics.

Every private-CloudKit operation and every synchronizable workspace-key
create, read, delete, and delete-and-verify operation accepts the expected
binding. Bootstrap and exact cleanup of a losing candidate use the candidate
binding; after establishment, mailbox access and every workspace-key read or
destructive removal use the established binding. Device-local Keychain items
are outside this workspace account gate. The native edge resolves and compares
the current binding immediately before and after provider access. An
unavailable preflight value keeps its unavailable or restricted outcome, while
a different value returns `account-changed`; neither invokes the requested
operation or any `SecItem` query. Before returning any definitive `found`,
`missing`, `created`, `identical`, or `conflict` result, exposing workspace-key
bytes, or acknowledging deletion or verified absence, the adapter requires an
exact postflight match. An unavailable or different postflight value, or an
account-change signal observed during the operation, returns `unknown-outcome`,
discards any read bytes, and does not confirm cleanup. Common code may reconcile
only the same exact selector after the expected binding is current again.

For ongoing mailbox exchange, the native edge performs the preflight before it
starts an explicit fetch or send or supplies an outgoing `CKSyncEngine` batch.
It performs the postflight before it exposes fetched records, accepts engine or
cursor state, acknowledges a sent record, or lets common code clear pending
work. A failed check leaves pending work and the last accepted cursor and engine
state unchanged.

Each `CKSyncEngine` instance belongs to one established binding. Every automatic
delegate event, including a state update, is accepted only while that instance
remains valid and passes the same account check. A failed check or account-change
event cancels and invalidates the instance and discards its buffered events; the
instance is never reused. After the original binding returns, a fresh instance
starts from the last accepted serialization and common code restages the
unchanged pending work.

### Deterministic bootstrap

Bootstrap runs only after the explicit **Sync with iCloud** action and an
available account outcome. One serialized coordinator follows this protocol:

1. Resolve the current account binding. If a local attempt or established
   binding exists, require an exact match before any workspace-provider access;
   otherwise fix the resolved value as the binding for this new attempt.
2. Fetch the exact CloudKit zone under that expected binding. If it is absent
   and no local workspace is established, save only that same zone and require
   an exact binding-checked fetch to confirm it. Reconcile every duplicate,
   timeout, lost response, or unknown save outcome with that fetch, and retry
   only the fixed zone while absence is proven. Never classify the anchor as
   absent before the zone is confirmed. Definitive zone absence after local
   establishment is `action-required`.
3. Read and validate the fixed CloudKit anchor under that expected binding
   before inspecting or creating a candidate key.
4. If the anchor exists, read only its exact Keychain account under the same
   binding. A missing item produces `waiting-for-workspace-key`; it never
   generates a key, replaces the anchor, interprets the workspace as empty, or
   creates another workspace.
5. If the anchor is absent and no local attempt exists, generate one workspace
   identifier, transport-epoch identifier, key-epoch identifier, and 32 random
   workspace-key bytes in memory. The key is never stored in the local database.
6. Create the candidate's exact Keychain item under the expected binding and
   reconcile duplicate or indeterminate results by reading that same selector.
   After identical bytes are confirmed, atomically persist the three non-secret
   candidate identifiers and the opaque binding. Anchor creation is forbidden
   until that local candidate commit succeeds.
7. A crash before candidate persistence may leave only an inert, unanchored
   Keychain item. Restart does not enumerate or adopt such items and may create
   a fresh candidate. A persisted candidate whose exact item later becomes
   unavailable waits or fails action-required; it never regenerates the key.
8. Reconcile every anchor timeout or lost response by reading the fixed
   anchor under the persisted binding. Retry only the same candidate and bytes
   while absence is proven under that binding; never mint a replacement because
   an outcome is unknown.
9. If another valid anchor won, retain the winner, delete and verify absence of
   only the locally recorded losing candidate item under the same binding, then
   read the winner's exact Keychain item. A failed losing-item cleanup remains
   retryable and does not authorize a broad query or deletion.
10. Commit the established local workspace and account binding only when anchor
   fields, Keychain account, decoded item identifiers, item length, and checksum
   all match. That binding is the only workspace that the local replica may
   open.

This conditional fixed-record creation is the sole concurrent-first-run
arbiter. CloudKit does not merge policy or choose operation winners; after
bootstrap it remains the ADR 0006 opaque mailbox.

### Amendment: consented second-install continuation (2026-09-10)

`user-confirmed`: after an explicit Sync with iCloud attempt finds an existing
anchor but its key item is missing and the local store remains empty, the
process may retain that account binding and anchor context in memory. Manual
Check again and foreground may continue that same join. Both recheck the local
store and expected account before exact zone, anchor, and key reads; neither
may create a zone, candidate, anchor, or key item, or delete any resource.
A different account or anchor ends the attempt. Definitive absence returns to
an explicit Sync with iCloud action before any new setup.

While waiting, only reads occur. A valid item matching the retained context
permits the established-row commit from step 10, followed by normal exchange.
Storage failures and cancellation require local-state reconciliation before
another adoption. Overlapping opportunities must not duplicate adoption or
resume a stale attempt. Existing candidate recovery and established exchange
retain their separate protocols.

The continuation is not persisted, scheduled, or polled. Relaunch returns to
local-only and explicit consent; preserving waiting across restart is deferred.
Construction, launch, and foreground without prior consent remain free of
workspace-provider access. This amendment extends the opportunities to finish
a consented join; it does not authorize automatic bootstrap creation.

### Amendment: refuse a removed workspace (2026-09-11)

`user-confirmed`: after an explicit **Remove workspace** that clears the
established row, the device records that workspace identifier in a
device-local tombstone. The row holds only the identifier, never
synchronizes, diagnoses, or displays it, keeps the most recent 32, never
expires on time, and is not cleared on an account change. It is written in
the same transaction that clears the established row for every clearing
outcome (ready, zone missing, different anchor).

A later **Sync with iCloud** consults that tombstone after the fixed-zone
step of a fresh attempt and at the start of losing-candidate adoption,
before any key-item read or deletion. A found tombstoned anchor is
retryable: no candidate, anchor, or key is created, and a persisted
candidate is not deleted. The fixed zone save that step 2 may already have
performed is not a violation. Own-anchor confirmation, the established
check, and the established key read stay unguarded. The join-only
continuation refuses a tombstoned retained anchor as defense in depth.

No legitimate re-join of a tombstoned workspace exists: every tombstoning
outcome saw the anchor gone or replaced, and every establish mints fresh
identifiers. A fresh install without a tombstone can still join a ghost
anchor during CloudKit's purge window; that residual is recorded in the
threat model and is not closed by this amendment. Unique zone or anchor
identities per establish, and an anchor creation-date comparison, remain
separate decisions.

### Amendment: record-based removal without zone deletion (2026-09-11)

`user-confirmed`: **Remove workspace** deletes the anchor record and every
bundle record of the exact `PosatoSyncV1` zone under the established binding
and keeps the zone, which is never deleted by the app. Bundle records go
first and the anchor last, so a partial removal leaves the anchor in place
and the retry repeats the whole deletion from ready instead of taking the
anchor-missing path. Records are deleted in bounded idempotent batches,
enumerated and absence-verified through the looped changes traversal from an
empty token, never a query; enumeration and verification count records by
type and name without payload validation, so a malformed or foreign bundle
never blocks its own removal. A fresh attempt that finds the zone with no
anchor sweeps every remaining bundle record before minting: it enumerates,
re-reads the anchor, and deletes the enumerated set only while the anchor is
still missing; if an anchor appeared, it deletes nothing and takes the
found-anchor path. A linked peer whose established check finds the zone but
no anchor reports anchor-missing action-required; removal on that peer skips
record deletion and clears only its own key item and local state, ending
local-only.

### Amendment: verification-only zone deletion and history seeding (2026-10-09)

`user-confirmed` (2026-10-09, `SYNC-021` decision D4, and D1 if seeding is
used): verification builds of Posato may delete the exact `PosatoSyncV1` zone
of the test Apple Account. When the long-history fixture needs it, they may
also write and then delete bundle records in that zone. Product behavior does
not change: no release or candidate build can delete the zone or seed records,
and **Remove workspace** still never deletes the zone. Controls:

- **Build.** Both operations exist only in a companion built with the
  `POSATO_VERIFICATION` Swift condition. One Gradle property sets it, and it
  is a declared input of the companion build. Configuration fails whenever
  that property is combined with Developer ID signing or the Production
  container environment, on any update channel.
- **Release proof.** The release packaging check and the DMG check refuse the
  verification `Info.plist` key and the seams' marker string in the companion
  binary. The check is shown to fail on a verification-flag package and to
  pass on a release-configuration package.
- **Runtime environment.** The companion refuses both operations unless it
  carries no `icloud-container-environment` entitlement (Development) and its
  signing leaf is Apple Development rather than Developer ID.
- **Runtime state.** The Posato app's verification handler holds the
  synchronization lock for the whole operation and runs only while no local
  workspace is established. The companion refuses zone deletion while the
  zone's anchor record is present, and refuses seeding unless the anchor reads
  as missing.
- **Seeded records** are ordinary bundle records: canonical UUID names, and a
  non-empty payload of at most 64 KiB that passes the companion's bundle
  validation. No new record type is added, so no Development schema change can
  reach a Production deploy.
- **Entry.** A verification-only launch argument of the Posato app, honored
  only when the development package's verification `Info.plist` key is
  present. It runs inside the single running instance, or refuses while
  another instance runs. The operations live in a separate verification client
  with its own operation set and decoder, outside the product operation set.
  That client and the launch-argument handler ship in every build and stay
  inert without the key; the companion operations themselves exist only in
  verification builds.
- **Use.** The agent runs them only in a Tart clone whose signed-in Apple
  Account equals the configured test account. Before running them, the
  workspace must be removed, no Tart VM in any state may exist other than that
  clone and the configured golden images, and the test iPhone must read as not
  linked. After a zone deletion, the agent waits at least 15 minutes with
  recorded timestamps before the next link, and that link must pass the
  `SYNC-014` ten-minute survival check.
- **Zone statistics** (`user-confirmed` 2026-12-07, retro of 2026-12-06):
  verification builds may also count the zone's changes read from an empty
  token, one page per request, by record type and deletion, without record
  names or fields. The operation is read only and keeps the Build, Release
  proof, Runtime environment, Entry, and local-only Runtime state controls
  above; it needs the test account but not the deletion's Tart VM condition.

### Amendment: resumable history traversal (2026-12-06)

`user-confirmed` (2026-12-06): the record-based removal and the fresh attempt's leftover sweep
still traverse the zone's change history from an empty token, but one
traversal may span presses and launches.

- **Checkpoint.** After each bounded pass, the device stores the provider's
  opaque change token, with the delete phase byte where removal has one, in
  the local sync database: one row per operation, bound to the account
  binding it was read under. It holds no record content, and the zone stays
  the only bootstrap zone state the provider sees. A later press of the same
  operation under the same binding resumes from it; a row of another binding
  or of an impossible length is dropped and the traversal starts from an
  empty token.
- **Clearing.** A final outcome other than a retryable one clears the row,
  and so does a token the provider rejects (invalid or malformed, or one
  repeated within a pass while more changes remain). Committing or clearing the established workspace
  deletes every row in the same transaction. A retryable end without a new
  token and a cancellation keep it.
- **Bound.** One press continues while each pass reaches a new checkpoint and
  ends as retryable after three passes without progress or 20 minutes.
- **Enumeration.** The traversals read pages of up to 100 changes with no
  record fields, since they count records by type and name only. The change
  fetch that applies bundles keeps one change per page (`superseded` by the
  2026-12-07 amendment below).
- Safety rests on the existing rules: change tokens only move forward, the
  gates re-read the anchor before each deletion, deletion is idempotent, and
  absence verification still follows the anchor deletion.

### Amendment: applying pages of many changes (2026-12-07)

`user-confirmed` (2026-12-07): the maintainer asked on 2026-12-07 for much
faster joins without a format change and accepted this amendment. The
change fetch that applies bundles now reads pages of up to 100 changes on
iOS and the Mac companion.

- **Page.** Both platforms ask CloudKit for up to 100 changes, with every
  field.
- **Mac frame.** The companion response keeps its 81,946-byte bound. Its
  page frame now carries a one-byte bundle count, at most 100, where it
  carried a present byte, so a page of zero or one bundle keeps its earlier
  bytes. When a page does not fit, the companion reads once more from the
  same token, limited to the leading records that fit and at least one
  (`superseded` by the **Mac frame** point of the checkpoint amendment
  below).
- **Order.** CloudKit returns the records of one page in no particular
  order: on the test iPhone a registration came 99th in its page
  (`observed` 2026-12-07). The replica therefore classifies a page's
  bundles in author-sequence order, a stable sort that keeps transport order
  between equal sequences, under the unchanged ADR 0006 rules, each against
  the state the earlier ones left. Each author's operations in sequence
  order are an order the transport could have delivered one by one. A
  staged bundle signed with another key than its author's registration is
  therefore purged only when an earlier page staged it; in the
  registration's own page it is a sequence conflict.
- **All or nothing.** The replica commits the page's accepted and staged
  bundles, the clock, and the page's change token in one transaction.
- **Failure inside a page.** Any rejected bundle, including one past the
  staging caps, commits nothing of the page. The token therefore never moves
  past a change that was not applied or staged, and the next fetch reads the
  page again from the same state. A crash inside the page leaves the replica
  and the token before it.
- **Unchanged.** These rules do not change:
  - the staging caps, 32 per author and 128 in total;
  - their at-cap outcome: `deferred-capacity`, with the cursor pinned;
  - duplicate handling;
  - the foreign-context skip, which no longer commits progress on its own;
  - the absence of an exact refetch.

  An invalid record still pins the cursor, now at the start of its page.
- **Residual risk.** A page of 100 maximum-size bundles is 6.4 MiB on iOS.
  Only a device that holds the workspace key can write bundles that large
  (`R-01`).

### Amendment: checkpoint records and joining from a checkpoint (2026-12-07)

`user-confirmed` (2026-12-07, accepted by the coordinator under the maintainer's overnight mandate; confirmed by the maintainer on 2026-12-08). Bounded join phase 2a; see the
[execution record](../tasks/executions/sync-bounded-join-phase-2a.md).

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

### Amendment: verification checkpoint seam (2026-12-07)

`user-confirmed` (2026-12-07, accepted by the coordinator under the maintainer's overnight mandate; confirmed by the maintainer on 2026-12-08).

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

### Amendment: devices write checkpoints (2026-12-08)

`user-confirmed` (2026-12-08, accepted by the coordinator under the
maintainer's overnight mandate; confirmed by the maintainer on 2026-12-08).
Bounded join phase 2b; see the
[execution record](../tasks/executions/sync-bounded-join-phase-2b.md).

- **Writing records.** iOS and the Mac write checkpoints from the ordinary
  exchange as ADR 0006 **Writing** says, through the ordinary bundle save:
  the chunks first, the head last under today's name. The writer's lookup
  is one request for the head names of today back 8 days (the lookup of
  the 2a amendment); the folder transport answers unsupported and never
  writes.
- **Deleting a lost checkpoint's chunks.** One native request takes the
  checkpoint identifier and at most nine record names, never the anchor.
  The native side reads every named record first and deletes the existing
  ones only when each is a `PosatoEncryptedBundleV1` record whose payload
  starts with `PSC1` and carries that checkpoint identifier; otherwise it
  deletes nothing. A missing record needs no deletion. iOS runs it in the
  provider; the Mac companion adds operation 14. Nothing retries it.
- **Device-local writing state.** Per workspace, the UTC day of the last
  sealed attempt, the horizon of the newest checkpoint known, and the author
  identifiers of this device's incarnations (at most 512), each under the
  device marker of ADR 0006 **Retirement**. Kept on the
  device, never synchronized, cleared when the workspace is removed.
- **Mac feed.** The companion leaves every record whose payload starts with
  `PSC1` out of an applying page and out of the frame fit, so a page that
  held checkpoint chunks takes one CloudKit read instead of one per chunk
  (`observed` 2026-12-07: the 2a join spent 19.8 s, 19 reads after the
  lookup). Kotlin keeps skipping `PSC1`. Removal and sweep are unchanged.
  A lookup of a single name (each chunk of a joined checkpoint) reads the
  record directly instead of asking first whether it exists, one round
  trip per chunk instead of two (`observed` 2026-12-08: a fresh Mac join of
  about 3,000 records took 9.1 s from the first CloudKit call to the last
  page, against 10.2 s before this change and 19.8 s in phase 2a).
- **Release gate.** `CheckpointWritingGate` names the reader release
  (1.8.0) and the first writing release (1.9.0). Writing is on only when
  the running application's marketing version is at least the first writing
  release. A verification build may switch it on for one launch with
  `POSATO_VERIFICATION_CHECKPOINT_WRITING=1` in the launch environment,
  honored on iOS only in a debug Kotlin binary and on the Mac only in a
  package that carries the verification-seams key, which release packaging
  refuses. The quality check `verifyCheckpointReleaseGate` fails unless the
  first writing release is the reader release with the minor raised by one
  and patch 0, and, once the application version is past the reader
  release, the reader release's tag exists and skips `PSC1` in its feed.

### Amendment: pause signal and push notices (2026-12-10)

Direction `user-confirmed` (2026-12-10): a visible push notice on the
iPhone for a pause start and end, the Mac on polling. The wording below is
`agent-delegated` and awaits the maintainer's confirmation in the
`SYNC-028` pull request. See the
[execution record](../tasks/executions/sync-028-cloudkit-push.md).

- **Signal zones.** Two more zones in the same private database,
  `PosatoPauseStartedV1` and `PosatoPauseEndedV1`, each hold one record:
  `pause-started` of type `PosatoPauseStartedV1` and `pause-ended` of type
  `PosatoPauseEndedV1`. Each has one field, `n`, of 16 random bytes, so that
  every save changes it. No workspace, session, set, target, account, or
  device data is in them. The workspace zone and its change feed are
  unchanged, so a client that predates the signal never reads them. A zone
  per kind lets a zone subscription carry that kind's text; a query
  subscription on the record types sent no push in the Development
  environment (`observed` 2026-12-10).
- **Writing.** A device writes the signal after a completed pass that
  published a pause the person started here, or ended early here, in this
  process, while that is still true and at most 2 minutes old. A start and
  its own end that meet in one pass write nothing. Expiry and scheduled
  pauses write nothing. The write is best effort, saves with `.allKeys`,
  creates the zones when they are missing, and never changes the pass's status
  or retry. It runs under the binding pre- and postflight: on the Mac the
  companion's operation 15 (`pauseSignal`, binding plus one action byte:
  1 started, 2 ended, 3 clear); on iOS the CloudKit provider.
- **Notices.** Each iPhone saves two account-wide zone subscriptions,
  `posato-pause-started-zone-v1` and `posato-pause-ended-zone-v1`, one per
  signal zone, with a localized title and body key from the app's
  `Localizable.strings`, the default sound, a category per kind, and no
  content-available flag or record fields. It saves them after a pass that
  completed under the binding, once per process, and registers for remote
  notifications only while its last pass completed under the binding and
  the Posato pause notices are on; it registers again when notification
  permission is granted, because iOS keeps no push token for Posato before
  that (`observed` 2026-12-10). A pass ending in local-only,
  waiting-for-key, or action-required, which an account change leads to,
  and Remove workspace unregister it; `CKAccountChanged` is not used,
  because iOS posts it without a change. The writer gets no notice for its
  own signal. The Mac never subscribes or registers.
- **No duplicates.** In the front, the iPhone does not show the push
  notice: the `SYNC-027` check applies the change and `NOTIFY-001`
  announces it. When the iPhone later adopts a pause, it skips the
  `NOTIFY-001` "started elsewhere" notice if a push start notice was shown
  since 2 minutes before the pause began (still listed, or tapped or
  dismissed).
- **Removal.** Remove workspace also deletes both signal zones and both
  subscriptions, best effort, under the binding checks.
- **What a notice does.** A notice carries no workspace data and runs no
  code: the change still arrives through the exchange when Posato opens. A
  forged or repeated signal can only show a generic notice; any device of
  the account can write one, bounded by CloudKit's rate limits.

### Failure, account, and cleanup semantics

Provider edges distinguish at least `found`, `missing`, `created`, `identical`,
`conflict`, `retryable`, `action-required`, `account-changed`,
`unknown-outcome`, and `integrity-failure`. Product state collapses those only
into truthful ready, waiting, retryable, or action-required behavior. Raw Apple
status values and error text are not control flow outside the adapter.

A definitive malformed or unsupported anchor/item, context mismatch, different
duplicate, or inconsistent local binding is an integrity failure. No invalid
input replaces the last established binding. Account unavailable, restricted,
or changed; entitlement or signing mismatch; and definitive anchor difference,
anchor absence, or zone absence after establishment stop synchronization
without deleting or merging local pending work. An account-binding failure is
never interpreted as provider absence and authorizes no create, replacement,
cleanup, deletion, fetched-bundle acceptance, cursor advancement, engine-state
acceptance, or publication acknowledgement. Re-entering the original account
may resume only after its opaque binding and the exact existing anchor and item
match again.

Disabling synchronization preserves the local replica, anchor, mailbox, and
Keychain item. Removing a workspace is a separate explicit destructive action.
It passes the established binding to each exact CloudKit and synchronizable-
Keychain delete, may delete only anchor and bundle records of the exact Posato
zone and exact known workspace-key items, never the zone itself, must verify
absence independently, and must preserve unrelated CloudKit and Keychain data. An account failure or indeterminate
provider result stops subsequent destructive steps, retains the established
local state, and permits reconciliation only for the same exact resource after
the original binding returns. Automatic orphan enumeration, garbage
collection, rotation, recovery codes, remote wipe, and total-key-loss recovery
are absent from the Apple MVP.

## Consequences

- `SYNC-004` can implement one restart-safe state machine with deterministic
  fakes before either Apple adapter exists.
- `SYNC-005` through `SYNC-008` can share exact persisted identifiers, bytes,
  and semantic outcomes while keeping platform mechanisms independent.
- `SYNC-010` can preserve pending work and transport progress across account
  changes by reusing the established binding rather than adding transport state.
- The macOS application gains one additional signed and provisioned process,
  but the workspace key stays outside the enforcement helper and root daemon.
- Concurrent creation needs one small plaintext routing anchor and temporarily
  may create one losing Keychain item. Exact losing-item cleanup is part of the
  protocol; a crash before candidate persistence or uninstall before cleanup
  may leave inert provider-retained data and does not justify automatic broad
  deletion.
- CloudKit can observe the accepted routing metadata, record identities, sizes,
  counts, timing, and service use. It cannot read the encrypted operations.
- The contract adds no dependency, server, pairing flow, background agent,
  second cloud container, generic serialization layer, or production schema
  deployment.

## Alternatives considered

### Reuse `app.posato.macos.helper`

Rejected. Enforcement parsing, browser processing, application observation,
and root-daemon communication do not need the workspace key or CloudKit
entitlements. Combining them enlarges both compromise impact and lifecycle
coupling for no MVP capability.

### Call Apple frameworks in the JVM or replace the macOS host

Rejected. JNI/JNA adds an in-process native ABI and does not remove signing or
packaging, while replacing the accepted Compose Desktop host expands the
product architecture. One narrow Swift companion is the existing native-
boundary pattern with the smallest new surface.

### Use one fixed Keychain account without a CloudKit anchor

Rejected. Two devices can create different values for the same synchronizable
selector before propagation, and Keychain conflict behavior would become the
workspace arbiter. Per-workspace selectors plus one conditional CloudKit anchor
make the winner explicit and let the loser delete only its own candidate.

### Copy the PoC schema or add a general schema layer

Rejected. Duplicate metadata, indexes, batching, device identity, portable
membership, configuration, and schema tooling have no format-1 consumer. Two
record types and one secure-item format are sufficient.

## Required downstream evidence

Before the Apple provider contract is implemented and claimed:

- `SYNC-004` contract tests cover both creator platforms, concurrent first run,
  a fresh database with no custom zone, an existing zone, concurrent zone
  creation, a crash after zone save, zone-save timeout or lost response, zone
  absence after establishment, every persistent crash boundary, delayed key,
  exact duplicate, different duplicate, unknown provider outcome, corruption,
  account change before and after an indeterminate zone or anchor save, a
  postflight switch whose account-change event arrives after the provider
  result, return to the original account, and no replacement or parallel
  workspace;
- `SYNC-005` and `SYNC-006` prove identical item bytes and selectors, delayed
  propagation, exact cleanup, locked/unavailable behavior, entitlements,
  signed target access, and established-binding preflight and postflight around
  every workspace-key read and delete on a physical iPhone and Mac; an account
  switch after the Keychain result exposes no read bytes, confirms no deletion
  or absence, and retains the established state for exact reconciliation;
- `SYNC-007` and `SYNC-008` prove identical exact-zone fetch, save, and
  confirmation semantics, record types, fields, immutable retries, change
  exchange, malformed/oversized rejection, and the established-binding
  preflight and postflight around every mailbox operation, including automatic
  delegate events and an account switch whose notification arrives after a
  fetched or sent batch; a failed check invalidates the engine and a fresh
  instance starts from only the last accepted serialization;
- `SYNC-006` and `SYNC-008` prove the fixed companion/parent relationship,
  bounded IPC, wrong-peer and malformed-frame rejection, timeout reconciliation,
  cancellation, and absence of secrets in arguments, environment, logs, and
  diagnostics;
- `SYNC-009` proves one controlled physical Mac-and-iPhone bootstrap in both
  directions from a private database without the custom zone, simultaneous
  opt-in, restart, delayed Keychain, account failure, losing-candidate cleanup,
  and destructive removal under the established binding without manual repair,
  cross-account deletion, or a second workspace; and
- `SYNC-010` proves that an account switch exposes no fetched bundle to common
  code, advances no cursor or accepted engine state, acknowledges no sent
  bundle, and preserves and restages unchanged pending work only after the
  established binding returns.

This ADR and the `SYNC-003` resource check verify only the contract and resource
availability. They do not claim those controls are implemented.

## Evidence and sources

- `observed`: `.research/blocker` revision
  `bcdc8ce9b91ecb7569c2d98b568d5fd64c25455c`, especially the final Apple sync
  report, `WorkspaceBootstrap.kt`, `AppleDirectCloudDatabase.swift`,
  `KeychainStore.swift`,
  `SyncEngineDriver.swift`, and their tests, supports physical feasibility,
  exact-zone fetch and save, exact create/read/delete behavior, bounded failure
  mapping, delay handling, and the checksum-as-corruption-check pattern. It does
  not prove this contract's zone-save reconciliation or persisted-account gating
  for established Keychain access when an account-change event is delayed.
- [Synchronizable Keychain items](https://developer.apple.com/documentation/security/ksecattrsynchronizable)
  define the cross-device secure-item attribute.
- [Keychain accessibility](https://developer.apple.com/documentation/security/ksecattraccessibleafterfirstunlock)
  defines the selected background-compatible accessibility class.
- [CloudKit record zones](https://developer.apple.com/documentation/cloudkit/ckrecordzone)
  define the private custom-zone boundary and require a custom zone to be saved
  before records can be saved in it.
- [CloudKit save policy](https://developer.apple.com/documentation/cloudkit/ckmodifyrecordsoperation/recordsavepolicy/ifserverrecordunchanged)
  defines conditional save against unchanged server state.
- [CloudKit record value limits](https://developer.apple.com/documentation/cloudkit/ckrecord)
  permit the bounded inline byte fields selected here.
- [CloudKit current-user record ID](https://developer.apple.com/documentation/cloudkit/ckcontainer/fetchuserrecordid%28completionhandler%3A%29)
  supplies the native input for the current-account binding.
- [CloudKit account-change events](https://developer.apple.com/documentation/cloudkit/cksyncengine-5sie5/event/accountchange)
  require the application to reconcile local persistence after account changes.
