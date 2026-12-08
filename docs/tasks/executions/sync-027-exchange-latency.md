# Execution: `SYNC-027`

- **Brief:** [sync-027-exchange-latency.md](../specifications/sync-027-exchange-latency.md)
- **Status:** `done`
- **Review tier:** high-risk
- **Implementer:** agent (overnight mandate, 2026-12-08)
- **Reviewer:** independent agents (plan and completed change)
- **Branch:** `sync-027-exchange-latency`
- **Updated:** 2026-12-08

## What starts an exchange today (`observed`, `origin/main` 267d457e)

| Trigger | Where | Platforms |
| --- | --- | --- |
| Local edit, import, schedule change, session transition | `SyncTargetPolicyStore.kt:68`, `ImportWriter.kt:96`, `SyncScheduleStore.kt:89`, `ScheduleSync.kt:178`, `SessionTransitionOwner.kt:209,239` -> `AppleSync.syncNow` | all |
| Root composition resumes (iOS and Android foreground, desktop window) | `SyncBootstrapUiState.kt:260` -> `AppleSync.onForeground` | all with a window |
| Menu opens | `DesktopPresence.kt:62-65` | macOS, Linux, Windows |
| Every 30 minutes while resident | `DesktopPresence.kt:58,73`, `PresenceMenu.kt:102-116` | desktops |
| Android alarm wake | `AndroidApplicationGraph.kt:265-268` | Android |
| Retry series 5 s, 15 s, 1 min, 5 min, 15 min after a retryable pass | `ExchangeLoop.kt:10-44` | all |

There is no CloudKit subscription, silent push, `aps-environment` entitlement,
or `registerForRemoteNotifications` anywhere (`iosApp/iosApp/Posato.entitlements`;
the Mac's main process has no iCloud entitlement, only the short-lived
companion has). So a receiving device learns of a change only at its own next
trigger: the iPhone in the foreground never, until it is reopened; the Mac
after up to 30 minutes or when its menu opens. This is the behavior ADR 0009
D4 and the `SYNC-020` retry narrowing accepted, not a defect; the latency it
gives is what idea 68 found unacceptable.

## Plan

1. Failing tests first (`AppleSync` level, virtual time, two peers sharing
   a fake mailbox), then the timed check in `ExchangeLoop`.
2. `AppleSync.live` (`LiveDevice`) counts holders: the root composition
   while resumed, the resident desktop for its lifetime.
3. Measure the Mac's cost per pass; amend ADR 0009 D4 and ADR 0010, the
   sync topic, idea 68, and the verification feature maps.

## High-risk plan review

- **Verdict:** changes-required, resolved before implementation (independent
  agent, 2026-12-08).
- **Required findings, all resolved before code:** a device becoming live
  again could wait forever (the wait now watches the live count); the
  10 s wait would have held iOS background time (it never does); a stale
  status decided "exchanged" (the pass reports it); the 30-minute desktop
  tick reset the retry series (it no longer does); the ADR label (kept as
  the coordinator's brief prescribes, as in #261; confirmed by the
  maintainer on 2026-12-08).
- **Recommended, taken:** timed passes are told so and stay quiet unless a
  **Sync now** press waits; retries of a timed series stay quiet.

## Result

- A live device (an application in the front, or the resident desktop
  process) checks its linked workspace 10 s after every pass that
  exchanged; the check is quiet, holds no iOS background time, never
  shortens the retry series, and after an exhausted series runs every
  15 minutes. One mechanism in `ExchangeLoop` covers iCloud and folders.
- The desktop's 30-minute timer continues a pending join and exchanges only
  after a pass that ended in neither an exchange nor a retry series; the
  folder's one-minute poll runs unless the device is live and its last
  pass exchanged.
- Deviation: no CloudKit push. It stays `open` (iOS entitlement, App ID
  capability, and profiles; on the Mac an iCloud-entitled long-lived
  process). Nothing in provisioning changed.

## Completed-change review

- **Verdict:** changes-required (independent agent), resolved.
- **Required findings and resolution:** missing evidence (recorded below);
  the ADR provenance label (kept as the coordinator's brief prescribes,
  listed for the maintainer's review in the pull request; confirmed by the
  maintainer on 2026-12-08); a wiki paragraph split in the middle
  (repaired).
- **Recommended, taken:** the 30-minute tick still retries a pass that
  ended in neither an exchange nor a retry series; the 15-minute check
  needs a linked workspace; the folder poll steps aside while live.
- **Advisory, declined:** a timed pass may still show a retryable failure
  from the zone check, which is true; a refused schedule's status and the
  last-sync write now repeat every 10 s on a live device.

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| `AppleSyncLiveExchangeTest` against `origin/main` with stub entry points | 6 of 10 fail, 4 are guards (retry pace, not live, background time, removal) | local run, 2026-12-08 |
| `./gradlew --no-daemon quality` | pass | final head |
| Mac clone, iCloud, window and menu closed: idle cost (AC-04) | a check every about 11.5 s: 4 companion processes, 1.2-1.5 s wall per pass; the JVM used 0.78 s CPU in 120 s (0.65 % of a core); about 7,500 checks and 30,000 companion requests a day while awake | run `20261208-033939-9a26`; link `20261208-033844-d743` |
| Folder, Android emulator in front to a resident Mac clone with window closed (AC-02, AC-03) | 5.4, 7.6, 8.1, 12.4 s from the sender's commit to the receiver's row, including the relay's 3 s rounds and about 2 s polling granularity | links `20261208-034801-7668`, `20261208-035149-6e02` |
| Folder, Mac clone to Android in front | 6.7, 9.3, 10.4, 17.0 s, same method | same clones |
| Folder, both directions again on the final head | Android to Mac 14.0 s, Mac to Android 10.2 s | same clones, rebuilt |
| Cleanup | folder removed (`20261208-042929-e8a6`), emulator app reset and stopped, relay stopped, clone destroyed (`20261208-042941-e21f`); Posato was never installed on the iPhone | |
| Test iPhone: `doctor -t device` once | `device.automation`: xcodebuild did not finish within 60 s | run `20261208-034333-9e37` |
| Review head (cheap check), Mac clone, iCloud, window and menu closed (AC-04) | a quiet check every 10.6-11 s is one companion process (was 4); a change starts the full pass at the next check | launch `20261208-130954-894f`; link `20261208-131002-3b58` |
| Review head, test iPhone in front to resident Mac clone, window and menu closed (AC-02, AC-03) | set saved on the iPhone during `flow set` (13:26:45-13:27:19); the Mac's check at 13:27:15 found it and applied it | `20261208-132645-de4f` |
| Review head, Mac clone to test iPhone in front (AC-03) | saved on the Mac by 13:27:59; present on the iPhone at its first look, about 13:28:13 | `20261208-132752-cbba`, `20261208-132809-94e1` |
| Review head cleanup | Mac workspace removed (`20261208-132821-2258`), app uninstalled from the test iPhone, zone 5 changes and 0 live records, then deleted; clone destroyed; `resources` was refused by the host ledger (another project's VM ran), so CPU was not sampled | |
| Final head (cheap check only after an exchange), Mac clone with window and menu closed and test iPhone in front | quiet checks one companion process every 10.5-11 s; iPhone to Mac: the Mac's check at 14:00:02 found the set saved during `flow set` (13:59:10-14:00:10); Mac to iPhone: saved by 14:00:31, on the iPhone by about 14:00:41; workspace removed, app uninstalled, zone (5 changes, 0 live) deleted, clone destroyed | `20261208-135625-792c`, `20261208-135630-9fdc`, `20261208-135812-1b41`, `20261208-135910-054b`, `20261208-140025-f322`, `20261208-140034-43a0`, `20261208-140044-4236` |
| iCloud zone before and after | `zone-absent` before; after removal 3 changes, 0 live records; `delete-zone` done | `20261208-033829-c4bd`, `20261208-034550-579d`, `20261208-034557-7e54` |

Before (`origin/main`): a receiver learned of a change only at its own next
trigger, at most 30 minutes on a resident Mac, a minute on a folder
desktop, and never on an iPhone in the front until it was reopened
(runs of 2026-12-07 cited in idea 68: 12 and 6 minutes).

## Blockers and accepted risks

- The iPhone legs were open while the test iPhone refused UI automation;
  cleared on the review head (`doctor` run `20261208-131130-36b8`) and run
  in both directions above.
- Superseded by the pull request review (maintainer decision, 2026-12-08):
  the steady cost above was not accepted. The timed check is now one change
  fetch from the stored position (`AppleMailboxExchange.unchangedSince`),
  and the full pass runs only when it shows a change or fails. A virtual-time
  test proves one fetch and no account, zone, or anchor request per quiet
  check; it failed before the change.
- Review correction: a retry series that ended before the writer opened
  (account undetermined, folder unmounted) left a resident desktop without
  any further check. The 15-minute check now follows the linked state, and
  the folder poll skips only a live device whose last pass exchanged; a
  virtual-time regression test failed before the fix.
- Review correction: the cheap check kept a device whose retry series had
  ended in `RETRYABLE` at a 15-minute pace, because an empty fetch skipped
  the full pass. The cheap path now runs only after a pass that exchanged;
  a virtual-time regression test with a stored cursor failed before the fix.

## Final

- **Status:** done
- **Outcome:** met on the Mac, iPhone, and folder transports; the folder
  runs predate the review head.
