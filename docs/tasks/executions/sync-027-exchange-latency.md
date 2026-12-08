# Execution: `SYNC-027`

- **Brief:** [sync-027-exchange-latency.md](../specifications/sync-027-exchange-latency.md)
- **Status:** `active`
- **Review tier:** high-risk
- **Implementer:** agent (overnight mandate, 2026-12-08)
- **Reviewer:** different agent; pending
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

1. Failing tests first (`AppleSync` level, virtual time, two peers sharing a
   fake mailbox): a change reaches a live peer within 10 s with no trigger on
   that peer; a timed pass shows no running state; it never shortens the retry
   series; after the series ends a live device checks every 15 min; no timed
   pass while unlinked or not live.
2. `ExchangeLoop`: after a pass that exchanged, wait for an opportunity or
   10 s, and run a timed pass at expiry only if the device is live; after an
   exhausted retry series, the same with 15 min. A timed pass does not reset
   the failure count.
3. `AppleSync.live` (`LiveDevice`) counts live holders; the root composition holds it
   while resumed (`repeatOnLifecycle(RESUMED)`), the resident desktop process
   for its lifetime. A timed pass with no **Sync now** press waiting skips the
   `SYNCING` publication.
4. Measure on a Mac clone: companion processes and wall time per idle pass;
   adjust the interval only if the cost is unreasonable.
5. Amend ADR 0009 D4 and the sync topic; idea 68 status; one wiki-log entry.

## High-risk plan review

- **Verdict:** changes-required, resolved before implementation (independent
  agent, 2026-12-08).
- **Required findings and resolution:**
  - a device that becomes live again after its check came due waited for an
    opportunity forever: live is a holder count the wait watches, and
    becoming live starts a fresh 10 s wait (test `...becomes live then it
    checks within the interval`);
  - the 10 s wait would have held iOS background time: the check wait never
    holds it (test with a counting `SyncBackgroundTime`);
  - "exchanged" was read from a possibly stale status: a pass reports it
    explicitly (writer opened, linked, no join or removal, completed or
    refused for capacity only); test after **Remove workspace**;
  - the desktop's 30-minute `onForeground` reset the retry series: it now
    only continues a pending join (`onForeground(exchange = false)`); the resident start
    still exchanges once;
  - the ADR label: kept as the coordinator's brief prescribes ("accepted by
    the coordinator under the maintainer's overnight mandate; for morning
    review"), the same form the maintainer's mandate accepted for #261.
- **Recommended, taken:** the pass is told it is timed, and quietness is
  decided from the presses it took; retries of a timed series stay quiet.
  Measuring the Mac's cost per pass and per day (AC-04).
- **Recommended, declined:** one publication for a refused schedule, and
  fewer last-sync writes (outside this change; neither is new per pass).

## Result

- pending

## Completed-change review

- **Verdict:** pending

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |

## Blockers and accepted risks

- pending

## Final

- **Status:** active
