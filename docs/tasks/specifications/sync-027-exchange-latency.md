# `SYNC-027`: Changes between linked devices arrive within seconds

- **Review tier:** high-risk
- **Tier reason:** it changes when every synchronization pass runs on every
  platform, the retry pacing of ADR 0007 work, and the CloudKit request rate
  of a resident Mac process.
- **Dependencies:** none; the bounded-join phases change other files.
- **Integration group:** `PR-SYNC-027`
- **Authority:** backlog row `SYNC-027` (idea 68), started outside a release
  at the maintainer's request (`user-confirmed`, 2026-12-07), overnight
  mandate to decide in the product's interest.
- **Record:** [execution](../executions/sync-027-exchange-latency.md)

## Outcome

With two linked devices online and Posato running (in the foreground on iOS,
resident on a desktop with its menu and window closed), a change made on one
reaches the other within about 10 seconds, and a device that returns to the
foreground or wakes catches up at once.

## Boundaries

- One shared mechanism in the exchange loop for every transport (iCloud and
  the shared folder); no platform-specific timers beside it.
- The retry series of `SYNC-020` (5 s, 15 s, 1 min, 5 min, 15 min) stays; a
  timed check never shortens it, and after it ends a live device checks at
  most every 15 minutes.
- A timed check that finds nothing does not show **Sync with iCloud is
  running** or disable buttons.
- Non-goal: CloudKit subscriptions and silent pushes. They need an `aps`
  entitlement, App ID capability, and release-profile change on iOS, and on
  the Mac an iCloud-entitled long-lived process that ADR 0007's companion
  boundary does not have. Recorded as `open` follow-up.
- Non-goal: delivery to an iPhone in the background.

## Acceptance

- `AC-01` - The exchange loop runs a timed pass every 10 s while the device
  is live and its latest pass exchanged; it never runs one while unlinked,
  not live, or inside a retry series.
- `AC-02` - On a Mac clone with the menu and window closed, timed passes run
  and a change written by another device is applied within about 10 s.
- `AC-03` - Two linked devices converge within about 10 s in both
  directions (folder transport between a Mac clone and a Linux clone, and
  the test iPhone with a Mac clone when the iPhone accepts automation).
- `AC-04` - The idle cost of a timed pass on the Mac is measured (companion
  processes and wall time per pass) and stated beside the chosen interval.

## Verification

- Failing tests first for the exchange loop's timing and pacing rules
  (virtual time; E2E cannot observe a skipped or shortened retry).
- Mac clone in Tart (`--vm primary`): latency before (main) and after.
- Folder transport: Mac clone, Linux clone, and `posato-control relay`.
- Test iPhone: one `doctor -t device` attempt; if automation still fails,
  the iPhone legs stay open for the morning.

## Decisions or blockers

- ADR 0009 D4 (one exchange every 30 minutes while the window is closed)
  changes to the live interval; written as `user-confirmed` (2026-12-08,
  accepted by the coordinator under the maintainer's overnight mandate;
  confirmed by the maintainer on 2026-12-08).
