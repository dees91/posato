# `SYNC-028`: A change reaches an in-use Apple device within seconds by CloudKit push

- **Review tier:** high-risk
- **Tier reason:** account-level signing resources (Push capability on App IDs,
  new profiles), a new signed and entitled macOS process, and an exposed trust
  boundary (an iCloud-entitled process that the JVM launches and trusts).
- **Dependencies:** `SYNC-027`
- **Integration group:** one pull request
- **Authority:** release roadmap revision 56 (`user-confirmed` 2026-12-10, PR #277)
- **Record:** [`../executions/sync-028-cloudkit-push.md`](../executions/sync-028-cloudkit-push.md)

## Outcome

A change made on one Apple device reaches the other within seconds, and at
most a minute, while that device is in use, without opening Posato: an
unlocked iPhone with Posato in the background, and a Mac with only its menu
bar presence.

## Boundaries

- A feasibility spike comes first and settles, with provenance labels:
  (1) a silent CloudKit push wakes the backgrounded iPhone in time to fetch,
  decrypt, reduce, and apply a pause's restrictions within iOS's background
  grant; (2) a Mac process holding only the iCloud container and push
  entitlements, with no Keychain access group, receives the push in a Tart VM;
  (3) whether the writing device receives its own push. A platform where the
  goal proves infeasible stops there and is reported before the other goes on.
- CloudKit zone subscription with silent (`content-available`) pushes on the
  iPhone and the Mac together.
- On the Mac a new small native process that lives with the resident
  presence, holds only the iCloud container and push entitlements, has no
  sync logic, and only tells the JVM that the zone changed; the ADR 0007
  companion keeps the exchange. Not the enforcement helper, not a long-lived
  companion. ADR 0007 gains an amendment; its exact wording waits for the
  maintainer.
- A visible notification only for a pause start and end, and no duplicate of
  the `NOTIFY-001` local notices.
- Polling stays as a 15-minute fallback; folder workspaces (Linux, Android,
  Windows) are out of scope and keep polling.

## Acceptance

- `AC-01` — A pause started or ended on a Mac VM reaches the unlocked test
  iPhone with Posato in the background, and its restrictions are applied,
  within a minute, without opening Posato; measured.
- `AC-02` — A change made on the test iPhone reaches a Mac VM showing only the
  menu bar presence within a minute; measured.
- `AC-03` — The Mac listener is signed with the container and push
  entitlements only, and the package checks refuse any other set.
- `AC-04` — Without push (no registration, listener absent), both devices
  still converge through the polling fallback.

## Verification

- Spike runs on the test iPhone (`-t device`) and a primary Mac clone
  (`--vm primary`), with timestamps from the iPhone system log and the guest.
- One representative real-time run per direction on the final build;
  `./gradlew quality` on the final tip.

## Decisions or blockers

- The ADR 0007 amendment text is `agent-delegated` until the maintainer
  confirms it in the pull request.
