# Apple MVP Threat Model

## Status and authority

- **Status:** Accepted
- **Proposed:** 2026-08-26
- **Accepted:** 2026-08-26
- **Decision owner:** Project maintainer
- **Provenance:** `user-confirmed`, informed by accepted Posato authorities and
  bounded feasibility evidence
- **Task:** [`SECURITY-001`](../tasks/specifications/security-001-mvp-threat-model.md)

The maintainer explicitly accepted this authority and its original five
residual risks on 2026-08-26. The later user-confirmed MACOS-002 amendment adds
`R-06`. This authority governs Apple MVP security work together with the
accepted product and architecture authorities.

`user-confirmed` (2026-08-26): exact-domain policy is active product
configuration and has no time-to-live. Its canonical domain rows remain in the
app-private local replica until the person edits or removes them. Replacing the
policy with an empty set removes every domain row atomically. MODEL-001 does
not add a separate reset flow, guarantee secure physical erasure, or define a
custom backup policy; those lifecycle claims remain with their future owners.

## Scope

The model covers the accepted Apple MVP on one supported Mac (arm64, or x86-64
since `MACOS-015`) and one
supported iPhone. The person uses the same Apple Account on both devices and
chooses **Sync with iCloud** on each Posato installation.

The security outcomes are:

1. keep policy, session, selection, and key material out of cloud plaintext,
   diagnostics, and public artifacts;
2. authenticate and validate external input completely before it can replace
   the last valid local state;
3. constrain helpers, extensions, secure storage, cloud storage, and cleanup
   to exact Posato-owned resources;
4. preserve local safety and truthful status when storage, enforcement, IPC,
   CloudKit, Keychain, or application lifecycle fails; and
5. state residual risk honestly instead of presenting feasibility as
   production security.

This model does not claim resistance to the device owner with administrator or
equivalent access, a compromised operating system or Posato process, metadata
anonymity, guaranteed cloud availability or delivery, remote wipe, total-key-
loss recovery, arbitrary-browser coverage, or public-distribution readiness.

## Control and evidence policy

Every external byte, native response, opaque platform value, local database
value, IPC frame, domain input, and dependency artifact is untrusted at its
boundary. The threat register applies the STRIDE lens: spoofing (`S`),
tampering (`T`), repudiation (`R`), information disclosure (`I`), denial of
service (`D`), and elevation of privilege (`E`). It uses no numeric score that
would imply unsupported precision.

An untrusted local database value must be validated on read into typed state
and fail closed on inconsistency. This does not require defending against
modification of the app-private file or schema by a local actor, which `R-02`
accepts.

A **required control** is a downstream acceptance condition, not an
implemented or verified feature. Its named owner keeps the capability disabled
or incomplete until proportionate tests and review prove the control. An
**accepted residual** may remain only after maintainer acceptance and truthful
product disclosure. A PoC `PASS` supplies test ideas and feasibility evidence;
it never changes a production control to verified.

## Actors and trust assumptions

- The person who owns the devices is authorized to change policy, end a
  session early, disable synchronization, or remove Posato. The product adds
  friction against habitual use, not administrator-resistant control.
- Every correctly entitled Posato installation admitted by Apple to the same
  Apple Account and iCloud Keychain trust domain is an Apple-workspace member.
  Posato adds no per-installation approval or revocation in the MVP.
- CloudKit, Keychain, local storage, native APIs, browsers, and operating-
  system lifecycle services may delay, fail, or return malformed state. They
  are not domain authorities, and their raw errors are not product control
  flow or diagnostic output.
- CloudKit and network observers are not trusted with payload plaintext. Apple
  remains trusted for Apple Account, private-database, Keychain, entitlement,
  signing, and operating-system enforcement boundaries selected by the MVP.
- A local unprivileged process may attempt to call the helper, replay IPC, read
  weakly protected files, exhaust parsers, or race system-state changes.
- A process with Posato-equivalent privileges, a debugger, administrator/root,
  or a compromised operating system can read plaintext in use or bypass
  enforcement. That capability is an explicit residual, not a control target.
- Installed Posato code and approved dependencies are trusted only after their
  owning build, review, signing, and release gates pass.

## Assets and data classification

| ID | Asset or data | Purpose | Location and movement | Class and required protection | Lifecycle owner |
| --- | --- | --- | --- | --- | --- |
| `A-01` | Exact domain and semantic application policy, and pause set names, identifiers, and default (`SCHEDULE-003`) | Express shared blocking intent | App-private local replica; only inside authenticated encrypted CloudKit bundles off-device | Sensitive configuration: validate, minimize, encrypt off-device, exclude from diagnostics; exact-domain rows have no TTL and remain until edited or removed | `MODEL-001`, `TARGETS-001`, `TARGETS-002`, `SYNC-001` |
| `A-02` | Active-session intent, bounded timing, and terminal local expiry marker | Apply and converge the current manual session without revival after observed expiry | App-private local replica and encrypted synchronization operations; the marker stays local | Sensitive configuration: bind a marker to the encrypted session identifier, store no observation timestamp, exclude it from synchronization and diagnostics, retain it only with referenced start operations, and never turn it into usage history | `SESSION-001`, `SESSION-002`, `SYNC-001`, `SYNC-012` |
| `A-03` | macOS application mapping and opaque iOS selection, per pause set | Bind semantic policy to a local platform target | App-private or platform-protected local storage only; never synchronized | Sensitive platform capability: no portable conversion, logging, public evidence, or silent replacement | `TARGETS-003`, `TARGETS-004`, `IOS-001`, `MACOS-005` |
| `A-04` | Immutable operations, projected policy, pending publication, cursor, policy base and intents, session intents and origin, bootstrap state, and device-local removed-workspace identifiers, the replica's merged checkpoints (sealed chunks, their decoded state, horizon, merge time) and the identifiers of retired authors they carry | Preserve the local-first replica and retry work | App-private database; complete encrypted bundles cross the cloud boundary; removed-workspace identifiers stay local, unsynchronized, and undiagnosed | Security state: bounded, authenticated, atomic, idempotent, migration-safe, and never silently reset after corruption | `MODEL-001`, `SYNC-002`, `SYNC-004`, `SYNC-010`, `SYNC-011`, `SYNC-012`, `SYNC-014` |
| `A-05` | Workspace key, ephemeral authoring key, Keychain selectors, and ephemeral IPC authentication material | Decrypt/authenticate the workspace, sign one local writer incarnation, and protect local channels | Exact workspace-key secure item selected by the owning task; the key crosses only the private signed macOS sync-companion boundary when needed; authoring and IPC keys exist only in their owning process memory; only the workspace key may use synchronizable Keychain | Secret: least-accessible compatible storage, no plaintext fallback, persistence of the authoring key, arguments, environment, logs, or public artifacts | `SYNC-001`–`SYNC-006`, `SYNC-008`, `MACOS-003` |
| `A-06` | Encrypted mailbox bundles and bounded routing fields | Exchange immutable operations through CloudKit Private Database | Private CloudKit records and local transport state | Protected payload plus provider-visible metadata: authenticate context, bound fields and size, minimize metadata, reject unknown versions | `SYNC-001`, `SYNC-007`, `SYNC-008`, `SYNC-015` |
| `A-07` | macOS proxy snapshot, helper ownership state, selected process identity, and iOS Managed Settings/App Group state | Apply and safely remove only Posato-owned enforcement | Local helper, protected application storage, named Managed Settings store, and minimum App Group state | Security state: exact scope, least privilege, versioning where shared, independent apply/restore verification, repeatable cleanup | `MACOS-001`–`MACOS-005`, `IOS-001`, `IOS-002` |
| `A-08` | Diagnostic, crash, support, and test evidence | Explain failures without reconstructing behavior | Permitted surfaces only: current safe status, explicit bounded local capture, previewed user export, and synthetic tracked evidence | Accepted allowlisted support data with bounded local expiry and cleanup; no automatic remote collection or domains, applications, accounts, devices, keys, tokens, URLs, content, browsing, or usage events | `DIAGNOSTICS-001`, every producing task, `RELEASE-001` |
| `A-09` | User networking, transient macOS enforcement traffic, unselected applications/domains, and unrelated Apple or local data | Make bounded on-device deny and presentation decisions while preserving system availability and non-Posato resources | Operating-system settings plus volatile normal-user helper buffers for HTTP relay, HTTPS tunneling, and one current-tab check; never root durable state or diagnostics | Operational and sensitive transient data: bound processing, avoid semantic inspection beyond routing and presentation, release promptly, mutate exact owned fields, preserve concurrent unrelated changes, and restore safely | `MACOS-001`–`MACOS-005`, `IOS-001`, `IOS-002` |
| `A-10` | Application, helper, synchronization companion, extension, build graph, signing relationship, and dependency graph | Ensure installed code matches reviewed Posato code and privileges | Source, CI, signed artifacts, installed processes, Apple provisioning and distribution | Integrity asset: minimal dependencies and entitlements, pinned reviewed inputs, reproducible checks, no tracked private signing values | `QUALITY-001`, `CI-001`, every dependency or target owner, `RELEASE-001` |
| `A-11` | Daily limit windows (`TARGETS-015`): which website a person asked Posato to open during a pause, the window's start, local date, length, applied limit, authoring writer, and an early close | Open a website on every device for a window and keep one daily allowance | App-private local replica and encrypted synchronization operations, at least 8 days as rows and pruned from checkpoints and the compacted base after two days, kept as encrypted bundles in the iCloud zone or folder like other history; as open times in the helpers' plans (Linux and Windows state files, Android saved pause, iOS extension table, Mac helper memory) until the pause ends | Sensitive activity record: a request to open, never whether or what was loaded; encrypt off-device, exclude from diagnostics, logs, notifications (no website name), and exports; at most 375 minutes in any 24 hours per website on a device that holds the windows | `TARGETS-015` |

Browsing history, allowed navigation events, full URLs, paths, query strings,
page content, cookies, headers, TLS plaintext, application-use timelines,
behavioral analytics, provider credentials, and unrelated process or device
inventory are outside every stored, synchronized, diagnostic, and public
product model. The daily limit windows of `A-11` are requests to open a website, not
loads or use, and are the one exception to the timeline rule. ADR 0005 permits only two volatile normal-user helper processing
exceptions: bounded cleartext HTTP transit buffers required for safe relay and
one current top-level URL after a host-free blocked signal required for guarded
Safari or Chrome presentation. Those values are never retained as records,
sent to the root daemon, or exposed through IPC outcomes or diagnostics.
Browser-owned history and runtime copies remain outside Posato control. Raw
opaque platform values are outside the shared, synchronized, diagnostic, and
public models; `A-03` permits only the minimum local protected selection or
mapping required for enforcement. Exception (`user-confirmed` 2026-09-30,
`SCHEDULE-004`): on the Mac, the local policy database keeps the display
name and designated requirement of an application a running pause still
holds after it left its set, only until that pause ends; it is never
synchronized or diagnosed. An owning task must update this authority
before collecting, retaining, or adding another processing exception for any
excluded class.

## Trust boundaries

| Boundary | Data or capability crossing | Required boundary behavior | Primary owners |
| --- | --- | --- | --- |
| `TB-01` Person or system picker → application | Domains, semantic policy, session intent, opaque platform selection | Bound and validate input; keep canceled, partial, or invalid input from replacing prior valid state | `TARGETS-001`–`TARGETS-004`, `SESSION-001` |
| `TB-02` Application → local database and Keychain | Plaintext policy, replica state, keys, identities, selectors | Use app-private/exact storage, atomic transactions, explicit corruption and account outcomes, no plaintext secret fallback | `MODEL-001`, `SYNC-002`–`SYNC-006` |
| `TB-03` Shared application → iOS native APIs and activity-monitor extension | Semantic commands, opaque selections, minimum expiry state, native outcomes | Keep Apple types native; use a versioned minimum App Group contract; authenticate ownership by entitlement; clear only Posato state | `TARGETS-004`, `IOS-001`, `IOS-002` |
| `TB-04` Desktop JVM application → signed native helper | Enforcement commands and structured results over local IPC | Fixed helper, peer authentication and authorization, bounded versioned allowlist, freshness/replay defense, timeouts, redacted failures; an opted-in standing Apply grant bound to the peer's user, account, Mac, and console session, with no bearer material (ADR 0004 `MACOS-014` amendment) | `MACOS-001`, `MACOS-003`, `MACOS-014` |
| `TB-05` macOS helper/proxy → operating system, browsers, and applications | Proxy settings, bounded host decisions, bounded HTTP transit and opaque tunnel chunks, one transient current-tab URL, fixed browser presentation, and process actions | Loopback only; no TLS interception; transient data never becomes a record or diagnostic; exact owned mutation and identity; safe coexistence, rollback, cleanup, and no general command surface | `MACOS-001`, `MACOS-002`, `MACOS-004`, `MACOS-005` |
| `TB-06` Applications and macOS sync companion → CloudKit and synchronizable Keychain | Encrypted bundles, bounded metadata, workspace key | Treat transport input as hostile; match the expected local-only account token around every private-CloudKit and synchronizable workspace-key operation; isolate accounts and exact resources; represent unavailable/delayed services truthfully | `SYNC-003`, `SYNC-005`–`SYNC-010` |
| `TB-07` Apple-trusted installation → shared workspace | Workspace-key access and signed operations | Treat Apple trust as membership, validate automatic authors, and never imply independent Posato admission or revocation | `SYNC-001`, `SYNC-003`, `SYNC-009` |
| `TB-08` Source/dependency/signing chain → installed process | Code, build tools, dependencies, entitlements, signatures, updates | Review and pin inputs, minimize entitlements, verify identities and artifacts, keep credentials outside source and routine CI; Mac updates accept only a Sparkle feed and archive whose EdDSA signatures verify against the key embedded in the running build, from a notarized Developer ID release whose feed the release task validated before publication; each architecture reads only its own feed (`appcast.xml` for arm64, `appcast-intel.xml` for x86-64), and a release package cannot carry the verification-only Rosetta switch | `QUALITY-001`, `CI-001`, target owners, `RELEASE-002`, `MACOS-011`, `RELEASE-003`, `MACOS-015` |
| `TB-09` Desktop JVM application → signed synchronization companion | Workspace-key records, opaque mailbox bytes, bounded routing metadata, local-only account binding, and semantic outcomes over private IPC | Fixed embedded peers, mutual signed-relationship checks, bounded versioned allowlist, request identity, timeouts, redacted outcomes, and no enforcement or general command surface | `SYNC-003`, `SYNC-006`, `SYNC-008` |

## Threat and control register

| ID | STRIDE | Threat or abuse case | Required control outcome | Owner | Residual after control |
| --- | --- | --- | --- | --- | --- |
| `T-01` | `T/D` | Malformed or ambiguous domain input, Unicode/host normalization, or request parsing broadens or bypasses an exact rule | One bounded canonical exact-domain contract; fail closed on invalid or ambiguous input; test blocked and unselected controls on each backend | `TARGETS-001`, `MACOS-004`, `IOS-001` | A client that does not use the accepted backend is outside that backend's support claim |
| `T-02` | `S/T/D/E` | A record, peer, or transport supplies malformed, oversized, wrongly signed, wrong-context, unknown-version, or unauthorized operations | Bounded canonical decoding, authenticated encryption, signatures, author/context/version validation, and no state construction before complete validation; checkpoint chunks validated like bundles (header, context, AEAD, signature, canonical decoding, bounds, signer among the checkpoint's authors) before any merge; chunk hashes from an authenticated head (bounded-join checkpoint amendments of ADR 0006 and ADR 0007, 2026-12-07) | `SYNC-001`, `SYNC-002`, `SYNC-007`, `SYNC-008` | Cryptography does not restore ciphertext that the provider deletes |
| `T-03` | `T/R` | Duplicate, replayed, reordered, stale, rolled-back, corrupt, or partially stored data regresses policy or loses pending work, reuses a local author sequence, overflows HLC, or lets wall-clock rollback revive an observed-expired session | Fresh process-memory authoring incarnations, retained replay/sequence state, exact ambiguous-commit reconciliation, serialized local/remote checkpoint advancement and same-open footprint checks, fail-closed HLC exhaustion, deterministic full reduction, conflicting-start quarantine, terminal local expiry keyed to the session identifier, one atomic apply, base-kept converged apply with durable intents, durable session intents coupled to the local session commit, session adoption by identity with receiver-side frozen summary, and no silent empty initialization; checkpoints merge as a join that never removes state or an author; a token is committed only with the merged state; covered sequences only with the author's signed operation; a covered duplicate with another key is a sequence conflict (bounded-join checkpoint amendments of ADR 0006 and ADR 0007, 2026-12-07) | `MODEL-001`, `SESSION-001`, `SESSION-002`, `SYNC-002`, `SYNC-004`, `SYNC-010`, `SYNC-011`, `SYNC-012` | A restored or fresh replica cannot infer data or a local expiry observation absent from every retained source; a terminal HLC blocks local authoring, and Apple MVP availability still depends on surviving data; a joining device trusts the state a workspace-key holder wrote in a checkpoint, including a token that may skip changes, or an author table that leaves out or retires an author whose later operations then stay staged on the joiner, or that binds an author the joiner has not seen to another key so that author's real operations stop the joiner's sync; this exceeds `R-01` only in that it hides changes from the joiner (decision D6, accepted as an `R-01` extension, `user-confirmed` (2026-12-07, accepted by the coordinator under the maintainer's overnight mandate; confirmed by the maintainer on 2026-12-08)) |
| `T-04` | `S/T/D` | CloudKit zone or workspace state races delayed Keychain delivery, account change, reset, entitlement mismatch, or concurrent first run | Deterministic one-workspace bootstrap, binding-checked exact-zone establishment before anchor absence, action-required zone loss after establishment, exact Keychain item, durable local-only account binding checked around bootstrap, every workspace-key operation, destructive removal, and ongoing mailbox access, binding-scoped sync-engine invalidation, waiting state, fail-closed account change, restart-safe retry, a device-local tombstone that refuses re-adoption of a workspace this device removed, and never a replacement key, parallel workspace, cross-account read or deletion, cross-account bundle acceptance, or false publication acknowledgement | `SYNC-003`–`SYNC-010`, `SYNC-014` | Losing all workspace-key access is irreversible in the MVP |
| `T-05` | `S/T/I/E` | A malicious or compromised Apple-trusted installation reads or changes the workspace | Authenticate signed authors and operations without weakening Apple admission; state that workspace-key possession authorizes decryption | `SYNC-001`, `SYNC-003`, `SYNC-009` | Accepted: Posato cannot independently exclude or revoke one Apple-trusted installation in the MVP |
| `T-06` | `I/D` | Apple or the network observes metadata, or CloudKit/account/network/quota/background lifecycle delays or denies synchronization | Encrypt author identifiers, public keys, sequences, operations, policy, and session data; expose only format and suite, per-operation bundle identifier and salt, workspace and epoch identifiers, ciphertext size, and transport-required metadata; keep durable local work; expose retry/wait/action-required states; make local enforcement independent of delivery | `SYNC-003`, `SYNC-004`, `SYNC-007`–`SYNC-010`, `SYNC-012` | Accepted: account association, timing, sizes, record counts, stable workspace and epoch routing identifiers, per-operation random identifiers and salts, and service availability remain observable or provider-controlled; no author-level metadata, anonymity, delivery SLA, or wake promise; the padded size of a checkpoint and the days on which checkpoints are written |
| `T-07` | `S/T/I/D/E` | A local process substitutes a helper or synchronization companion, or sends malformed, replayed, stale, oversized, unknown, unauthorized, or hanging IPC | Fixed signed process relationships; authenticate and authorize every request; bounded/versioned allowlists, freshness, request identity, timeout, structured redacted outcomes, and bounded cancellation or recovery of only the authenticated Posato-owned endpoint or process selected by its owning ADR | `MACOS-001`, `MACOS-003`, `SYNC-003`, `SYNC-006`, `SYNC-008`, `MACOS-014` | A compromised correctly authorized native process can exercise its granted capabilities and read plaintext entrusted to it. With a standing Apply grant, code running as the grantee that the person has given Accessibility access can start a session without an administrator; the attach mechanism is disabled and Java option variables disable the grant. Under the automatic-start consent a linked device can make this Mac apply a received manual pause again without local action, as a schedule already can (`MACOS-029`) |
| `T-08` | `T/D/E` | Helper privilege, a crash, or concurrent system changes leave a proxy active, overwrite unrelated settings, kill the wrong process, or become an arbitrary command path | Least privilege per operation; no shell surface; exact identities and fields; snapshot/apply/verify/restore ownership; preserve unrelated edits; repeatable recovery and removal; a standing grant covers Apply with the fixed host and the helper's own listener port only and is revoked by the switch, Disable, and Remove | `MACOS-001`, `MACOS-003`–`MACOS-005`, `MACOS-014` | Administrator/root can bypass or alter enforcement; abrupt termination of a selected app may still affect unsaved work and needs truthful product treatment |
| `T-09` | `I/E` | The macOS proxy or browser presentation becomes browsing surveillance, decrypts TLS, exposes private URLs, or permits traffic when presentation fails | Loopback-only bounded parsing and relay; no TLS interception; promptly discard HTTP transit and current-tab URL state; no navigation records, counters, or logs; host-free signal and fixed target-free presentation separated from denial | `MACOS-002`, `MACOS-004`, `DIAGNOSTICS-001` | Cleartext HTTP necessarily exposes bounded request transit data to the normal-user helper, the guarded adapter sees one current top-level URL, browser/runtime copies cannot be completely erased, and presentation retains a narrow Apple Events race |
| `T-10` | `T/I/E` | Opaque iOS selection or App Group state is synchronized, logged, exposed to the wrong target, partially replaced, or cleared outside Posato ownership | Keep opaque values local and protected; minimum versioned App Group schema; entitlement-bound access; named Managed Settings ownership; preserve prior valid selection; idempotent exact cleanup | `TARGETS-004`, `IOS-001`, `IOS-002` | Apple owns framework authorization and callback availability; exact wall-clock expiry execution is not guaranteed |
| `T-11` | `T/D/E` | Enforcement affects an unselected domain/application, conflicts with another proxy/VPN, or cannot restore unrestricted behavior | Explicit support/coexistence contract, exact allowlists, complete no-fallback proxy-chain checks, independent controls, fail-before-mutation preflight, truthful degradation, and cleanup after every failure path | `MACOS-001`, `MACOS-002`, `MACOS-004`, `MACOS-005`, `IOS-001`, `IOS-002` | ADR 0005 limits browser, port, proxy, VPN, captive-portal, cache, and lifecycle coverage; MACOS-004 must prove each positive claim |
| `T-12` | `R/I` | Secrets, policy, domains, applications, account/device identity, opaque tokens, or behavior leak through logs, crash reports, support bundles, process metadata, tests, or public evidence | No secret arguments/environment; stable redacted error categories; explicit field allowlist, purpose, consent, retention, deletion, processor review, and user preview before any support export | `DIAGNOSTICS-001`, every producing task, `RELEASE-001` | The accepted policy permits only safe current status, explicit bounded local capture, and previewed user-controlled export; automatic telemetry, analytics, crash upload, support storage, and processors remain disabled |
| `T-13` | `S/T/I/E` | A compromised dependency, build input, signing path, update, or over-entitled binary defeats application checks | Minimal reviewed dependencies; pinned reproducible inputs; credential-free CI; least entitlements; native-process/parent identity checks; signing, update, license, and security review before release; Sparkle pinned by SHA-256, required signed feed and archive, update key only in the maintainer's Keychain with an encrypted backup outside the repository, and Sparkle's installer admitted only after the maintenance gate closes; feed generation rejects an archive whose architecture, minimum macOS, or embedded feed does not match its feed. Accepted residual risk (`user-confirmed`, 2026-10-10): the maintainer pre-grants Keychain access to the Developer ID and update keys, so any process running as the maintainer, with the logged-in `gh`, could publish a signed update that installations accept | `QUALITY-001`, `CI-001`, every dependency/target owner, `RELEASE-002`, `MACOS-011`, `MACOS-015` | Compromised installed code has the plaintext and privileges of its process; Posato does not claim protection from itself |
| `T-14` | `T/I/D/E` | Reset, deletion, uninstall, account change, or recovery removes unrelated resources, leaves protected data behind, or is described as remote wipe | Exact namespaces and selectors; explicit destructive intent; idempotent deletion; independent absence and outside-scope preservation checks; safe account isolation and uninstall recovery; a device-local tombstone so this device does not re-adopt the workspace it just removed while CloudKit still surfaces it; `SYNC-015` record-based removal (bundles first, anchor last, looped absence verification, the zone is never deleted), fresh-attempt sweep while no anchor exists, and foreign-context skip; a removal or sweep resume checkpoint kept on the device per operation and account binding, dropped on another binding or a rejected token, and cleared with the workspace state (ADR 0007 amendment of 2026-12-06, `user-confirmed`); verification-only zone deletion and history seeding (ADR 0007 amendment of 2026-10-09). They are compiled only into Development-signed verification builds, and the release packaging and DMG checks refuse them, with a positive control. At runtime the companion refuses them outside the Development environment, and refuses zone deletion while the anchor is present; the app's handler refuses them while a local workspace exists. The app-side client and handler ship in every build and stay inert without the verification key. They are run only against the test Apple Account, with no other device linked; checkpoint chunks are bundle records, so removal and the leftover sweep delete them; a chunk is skipped in the feed whatever its workspace (bounded-join checkpoint amendments of ADR 0006 and ADR 0007, 2026-12-07) | `MODEL-001`, `SYNC-003`, `SYNC-005`–`SYNC-010`, `SYNC-014`, `SYNC-015`, `MACOS-001`, `IOS-001`, `IOS-002`, `RELEASE-001` | Provider or backup retention may outlive immediate deletion; data already copied to another device cannot be remotely erased; a fresh install without a tombstone can still observe recently deleted records during provider propagation (narrowed to provider anomalies); no product zone purge exists, so the purge-window residual stays closed for every person's account; a verification-only zone deletion reopens it for the test Apple Account in the Development environment, until the recorded wait and the survival check pass, and Production and people's accounts are unaffected, and the late-publish window is closed by the foreign-context skip |
| `T-15` | `S/T/I/D/E` | The device owner, administrator/root, debugger, compromised OS, or equivalent-privilege process reads plaintext, disables controls, or removes Posato | Minimize plaintext and privilege, clean up owned mutations, and keep product language aligned with the intentional early-end and removal contract | `MACOS-001`, `MACOS-003`, `IOS-001`, `IOS-002`, `SYNC-005`–`SYNC-009`, `MVP-001`, `RELEASE-001` | Accepted: this MVP interrupts habitual use and is not administrator-resistant or unremovable |

Repudiation controls apply to security-relevant state changes through signed
operations and request identity. Posato must not create a browsing or
application-use audit trail merely to satisfy generic logging guidance.

## Accepted residual risks

The maintainer accepts these MVP limits:

| Residual | MVP disposition | Owner and recheck |
| --- | --- | --- |
| `R-01` Apple Account, iCloud Keychain, or an Apple-trusted installation is compromised | Apple trust remains the complete MVP membership boundary; no per-installation Posato revocation | `SYNC-001`, `SYNC-003`, and `SYNC-009` preserve the boundary; `RELEASE-001` rechecks disclosure |
| `R-02` Administrator/root, debugger, compromised OS, or equivalent Posato process reads plaintext or bypasses enforcement | Accepted product limit; Posato remains removable and early end remains intentional | `MVP-001` verifies truthful behavior; `RELEASE-001` rechecks public claims |
| `R-03` Apple or network infrastructure observes bounded metadata or denies/delays service | No anonymity, delivery, wake, or provider-availability guarantee; author identifier, public key, and sequence remain encrypted | `SYNC-001`, `SYNC-003`, `SYNC-007`–`SYNC-010`, and `SYNC-012` minimize exposure and preserve local safety; `RELEASE-001` rechecks disclosure |
| `R-04` Ciphertext or plaintext already copied elsewhere cannot be remotely erased, and every workspace key may be lost | No remote-wipe or total-key-loss recovery claim in the MVP | `SYNC-003`, `SYNC-005`, `SYNC-006`, `SYNC-009`, `ONBOARDING-001`, and `ONBOARDING-002` preserve truthful states; `RELEASE-001` rechecks disclosure |
| `R-05` Managed runtimes or platform frameworks retain secret copies outside an application's complete erasure control | Minimize lifetime and clear owned mutable buffers where supported; do not claim guaranteed memory erasure | `SYNC-002`, `SYNC-005`, `SYNC-006`, `SYNC-008`, `MACOS-003`, and `MACOS-004` apply the rule; `RELEASE-001` rechecks the claim |
| `R-06` System-proxy coverage, browser state, cached content, or Apple Events behavior escapes the bounded macOS claim | Accept only Safari and Chrome on verified versions, ports 80 and 443, no content-erasure or administrator-resistance promise, and one disclosed presentation race | `MACOS-004` proves the exact matrix and failure paths; `RELEASE-001` rechecks versions and public disclosure |

These are not accepted blanket support claims. `user-confirmed` (2026-08-26):
[ADR 0004](../decisions/0004-macos-helper-ownership-and-lifecycle.md) accepts
the macOS helper ownership, privilege, authorization, lifecycle, and recovery
architecture, while
[ADR 0005](../decisions/0005-macos-browser-enforcement-and-coexistence.md)
accepts the narrow Safari and Chrome browser, exact-domain, coexistence,
transient-data, presentation, and network-transition contract. Their production
controls and positive browser claims remain unverified until MACOS-003,
MACOS-004, and the named downstream enforcement tasks supply their required
evidence. Application termination, iOS entitlement/distribution, App Group
schema, and non-diagnostic lifecycle rules other than the accepted local
exact-domain policy remain blocked on their named tasks. ADR 0006 accepts the
cryptographic format and automatic signed-author contract, but `SYNC-002` must
still prove its implementation and cross-target behavior before the controls
are verified. [ADR 0007](../decisions/0007-apple-workspace-bootstrap-and-native-sync-boundary.md)
accepts the Apple bootstrap and macOS synchronization-companion boundary, but
`SYNC-004` through `SYNC-010` must still implement and prove it. Diagnostic producers remain unimplemented and must satisfy the
accepted diagnostic policy in their own tasks. `RELEASE-001` must recheck the
residuals and feature gates before any public-release claim.

`observed` (2026-09-25, `MACOS-011`): Mac update checks and downloads reveal
to GitHub and its delivery providers the IP address, request time, requested
resource (an artifact address identifies the version), the fixed User-Agent
`PosatoUpdater`, `Accept-Language: en`, and connection metadata. They carry no
cookie, installation identifier, system profile, or product data, and the
updater refuses GitHub's cookies. They occur only after consent or a manual
check. This provider-visible metadata falls under `R-03`.

`user-confirmed` (2026-12-10, `SYNC-028`; direction and wording
confirmed by the maintainer in the pull request): on an
iCloud workspace, a device writes a content-free pause signal when a pause
starts or ends early there, and each iPhone that is linked and keeps pause
notices on registers for Apple push notifications to show a generic notice
for it (ADR 0006 and ADR 0007 amendments of 2026-12-10). Apple then learns,
beyond `T-06`, that a write is a pause start or an early end, and holds a
push token for each such iPhone. The signal carries no workspace, session,
set, target, or device data, and a notice runs no code. Any device of the
account, or anyone holding the account under `R-01`, can raise a notice;
CloudKit's rate limits bound how often. The writer gets no notice for its
own signal. This metadata falls under `R-03`.

## Change and review rule

An owning task must update or explicitly remain within this model when it adds
a data class, trust boundary, entitlement, privileged operation, external
service, diagnostic field, persistent store, cryptographic key, or public
security claim. A newly discovered threat that lacks a bounded owner and
verification keeps the affected capability disabled. Security-relevant
implementation requires the task's focused tests and proportional independent
review; this document alone verifies no control.

`user-confirmed` (2026-12-07, accepted by the coordinator under the maintainer's overnight mandate; confirmed by the maintainer on 2026-12-08): bounded join phase 2a adds checkpoints, encrypted
and signed state carried in bundle records, to `T-02`, `T-03`, `T-06`,
`T-14`, and `A-04` (ADR 0006 and ADR 0007 checkpoint amendments). Release
builds read them; only `--verification-seams` builds write them until the
following release.

`user-confirmed` (2026-12-08, accepted by the coordinator under the
maintainer's overnight mandate; confirmed by the maintainer on 2026-12-08):
bounded join phase 2b lets iOS and Mac devices write checkpoints from the 1.9.0
release (ADR 0006 and ADR 0007 phase 2b amendments).

- `T-02`: a writer signs only as its own incarnation whose registration
  the checkpoint covers, with nothing pending; what a writer seals passes
  the reader's checks (tested), and `H` is the smaller of its clock and the
  greatest clock, so one fast-clock author cannot spoil every checkpoint.
- `T-03`: retirement lists only this device's earlier incarnations with no
  held or staged operation, never the signer, and carries a merged
  retirement only for an author the writer does not hold; own author ids
  are kept under a per-device marker that a backup or migration does not
  carry, so a copied database cannot retire the source device's live
  incarnation; pruning leaves
  out only facts no evaluation at or after `H - 24 h` reads (tested by
  property over random histories, with late operations). A wrong prune or
  retirement would still reach only joiners, never a replica that holds
  the facts.
- `T-14`: the loser of a day deletes its own chunks through a request that
  names the checkpoint identifier and at most nine records, never the
  anchor; each native side reads every record first and deletes nothing
  unless all are chunks of that checkpoint, so a wrong name cannot delete an
  operation. Chunks a process leaves behind are removed with the workspace.
- `A-04`: the device keeps, per workspace and never synchronized, the day of
  its last attempt, the newest known horizon, and its own author
  identifiers (at most 512) with a SHA-256 marker of a per-device value (the
  raw value is not stored); removal clears them.
- Release gate: a build before the first writing release never writes and
  never looks up for writing, unless it is a verification build switched on
  for one launch; a quality check keeps the reader and writing releases
  consecutive, so no release writes before every release that can receive
  a chunk skips it.

`user-confirmed` (2026-12-08, accepted by the coordinator under the
maintainer's overnight mandate; confirmed by the maintainer on 2026-12-08):
bounded join phase 3 lets every device compact its replica locally (ADR 0006
local compaction amendment). Nothing crosses a boundary; it changes `A-04`,
`T-03`, and `R-02` only.

- `A-04`: one more local row, the compacted base: a checkpoint state of
  the replica's authors and entries, the horizon, the replica clock at
  compaction, and a MAC. It holds the same data as the rows it replaces,
  stays out of diagnostics, and removal clears it.
- `T-03`: the base needs workspace-key possession like a row (HMAC-SHA-256
  under the workspace key over a domain string, the context, the horizon,
  the clock, and the stored state), and every writer open checks it, its
  structure, and the clock bound it carries. A compaction commits nothing
  unless the compacted replica passes the open check and evaluates like
  the current one; it is one transaction guarded by the revision.
- `R-02` residuals: a local actor who restores an older base with newer
  rows loses the facts between them, and deletes the base like any row;
  an accidental change is caught by the content summary. After a
  compaction, an operation that repeats a dropped (author, sequence) with
  the same key is treated as covered rather than reported as a sequence
  conflict, as on a joiner (`R-01`). A clock set more than 30 days ahead
  and back after a compaction loses the schedule facts of the days
  between (ADR residual).

`user-confirmed` (2026-12-10, `MACOS-025`; confirmed by the maintainer): the Mac helper takes a running pause's new websites on its
live listener through Replace, a helper-only pipe operation (ADR 0004
in-place replacement amendment). It adds no privileged operation, daemon
input, data class, or store; it changes `T-07` and `T-08` only.

- `T-07`: Replace is bounded like configure (the configure payload,
  validation, and deadline) and allowlisted only while the helper owns an
  applied Apply and runs a domain session; anything else changes nothing.
  Residual: code that controls the application during an applied pause can
  change which websites that pause blocks, fewer included, and the end its
  pause page shows, without a new authorization and while the pause still
  reads as applied. It could already end the pause through Restore.
- `T-08`: the grant still covers Apply only; Replace never reaches the
  daemon, so the system proxy, ownership record, and lease are unchanged.

`user-confirmed` (2026-12-12, `PLATFORM-007`): the Linux and Windows
pausing services run a local resolver on `127.0.0.153` and, while a pause
holds websites, route the system's name lookups to it (ADR 0010 local
resolver amendment). It adds a privileged loopback listener and a routing
change, and no data class or store; it changes `T-01`, `T-08`, `T-11`, and
`T-12`.

- `T-01`: the resolver reads only standard queries with one uncompressed
  question within the label and name limits and answers nothing else. A
  name is covered only when it equals a held website or ends in a dot and
  that website, so a name that merely ends in the same letters stays open
  (tested).
- `T-08`: the listener is bound to loopback; another local process can
  learn only whether a name is blocked now. The service writes only its own
  routing (a runtime drop-in on Linux, a volatile NRPT rule on Windows) and
  removes it at the pause end, at start, at stop (`ExecStopPost=` on Linux),
  and at removal; a restart of the computer removes it. A bounded pool and
  queue drop excess queries, and a reply is accepted only from a server
  asked, with the query's id and question; TCP has its own small cap and a
  lifetime per connection.
- `T-11`: the routing is not written when it would change who answers
  names (no `systemd-resolved` stub, a link for every name, global
  servers for some domains only beside a link's servers, DNS over TLS, or
  strict DNSSEC on Linux; Group Policy NRPT, another rule for every
  name, DNS over HTTPS, or a loopback DNS proxy on Windows); the earlier
  block then works alone. Other names go to the servers the system chose,
  split DNS kept, read again within seconds of a network change.
  The routing fails open: a crashed service never leaves names
  unanswered (Linux `ExecStopPost=`; on Windows the system's servers
  after the resolver in the rule and a failure action that deletes the
  rule). Until the restart only `/etc/hosts` blocks on Linux and nothing
  on Windows, as before.
- `T-12`: the resolver keeps, caches, and logs no name and never sends a
  blocked name anywhere.

`user-confirmed` (2026-09-11): `SYNC-014` adds a device-local tombstone of
removed workspace identifiers only. It adds no transport, key, or diagnostic
surface and strengthens `T-04` and `T-14` on the device that performed the
removal. A fresh install without that row can still join a ghost during the
provider purge window, and a fresh workspace established minutes after
removal can be lost when the provider purges the same-name zone; the
`SYNC-014` physical gate observed that second case once, and the fix
direction stays `open`.

## Feasibility provenance and limits

The model consulted the read-only `.research/blocker` checkout at final
feasibility revision `bcdc8ce9b91ecb7569c2d98b568d5fd64c25455c`, including:

- `docs/security/apple-sync-poc-threat-model.md` for bounded remote-input,
  atomic-apply, helper-IPC, exact-cleanup, and privacy abuse cases;
- `evidence/apple-sync-poc/report.md` and `privacy-contract.md` for the final
  one-Mac/one-iPhone synchronization and evidence limits; and
- `evidence/apple-enforcement-spike/report.md` for the final macOS/iOS
  mechanism, control, cleanup, privacy, and distribution limits.

`observed`: those experiments passed their synthetic development matrices and
exact cleanup. They did not establish the production cryptographic format,
helper protocol, privilege model, browser support, entitlement eligibility,
bypass resistance, distribution readiness, or this threat model. No PoC code,
protocol version, dependency choice, private identifier, signing value, raw
evidence, or `VERIFIED` status is imported by this model.

## Authoritative inputs

- [MVP scope](../product/mvp-scope.md)
- [ADR 0002: synchronization trust and workspace modes](../decisions/0002-synchronization-trust-and-workspace-modes.md)
- [ADR 0003: MVP application architecture baseline](../decisions/0003-mvp-application-architecture-baseline.md)
- [ADR 0006: Apple MVP encrypted operation and convergence contract](../decisions/0006-apple-mvp-encrypted-operation-and-convergence.md)
- [ADR 0007: Apple workspace bootstrap and macOS native sync boundary](../decisions/0007-apple-workspace-bootstrap-and-native-sync-boundary.md)
- [Engineering quality contract](../development/engineering-quality-contract.md)
- [MVP roadmap](../tasks/mvp-roadmap.md)
- [Diagnostics and support-data policy](diagnostics-and-support-data.md)
- [Maintained privacy and trust synthesis](../wiki/topics/privacy-and-trust-model.md)
- [Synchronization synthesis](../wiki/topics/cross-device-synchronization.md)
- [macOS enforcement synthesis](../wiki/topics/macos-enforcement.md)
- [iOS enforcement synthesis](../wiki/topics/ios-enforcement.md)
