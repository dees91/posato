# Execution: `SCHEDULE-008`

- **Brief:** [schedule-008-break-lock.md](../specifications/schedule-008-break-lock.md)
- **Status:** `active`
- **Review tier:** `high-risk`
- **Implementer:** agent
- **Reviewer:** pending
- **Branch:** `schedule-008-break-lock`
- **Updated:** 2026-12-03

## Failure modes and why they are tested in isolation

- A Device Activity start or stop made under the compose lock waits for the
  extension callback it delivers, which waits for the lock: a 31 s stall
  until iOS cancels the callback, with the callback's work lost.
- Moving a registration out of the lock opens a website or releases a break
  before the registration that closes it exists.

The stall needs iOS 18, which the test iPhone lacks, so a Swift test owns
the first mode: its fake centers try the lock without blocking on every
start and stop. The existing break and window tests own the second.

## Plan

Call sites that start or stop while holding the lock today, in the app
(`A`) and the extension (`E`):

- `A1` `armBreak`; `A2` `applySchedule` (window top-up through
  `applyComposed`); `A3` `reconcile` (window top-up); `A4` `retireBreaks`
  (stop); `A5` and `A6` `IosEnforcementProvider` `write` and `clear`
  (window top-up); `A7` the foreground evaluation in `iosApp.swift`.
- `E1` `handleIntervalStart`, `E2` `handleIntervalEnd`, `E4`
  `handleWindowCallback` (window top-up); `E3` `handleBreakCallback` (the
  next break deadline).

Steps:

1. Failing test first (`AC-01`): `FakeScheduleCenter` and
   `RecordingWindowCenter` record starts and stops made while the lock
   is held (non-blocking `flock` on the store's `compose.lock`); one test per
   call site asserts none, and fails on `main` for each.
2. Window top-up (`A2`, `A3`, `A5` to `A7`, `E1`, `E2`, `E4`): under the lock
   the evaluation gets a deferring center. It reads what is registered and
   records each start instead of making it, and the start counts as
   refused, so nothing it would close opens. After the lock is released the
   recorded starts are made. If one succeeded, the evaluation runs once more
   under the lock and opens what the new registrations now close; starts
   that round records are made after it, with no third round, which leaves
   their websites blocked until the next callback, as a refusal does today.
3. Break (`A1`): the wanted deadline is read under the lock and registered
   after it is released. Nothing is composed there, and a break is recorded
   only after a successful registration, as today.
4. Break callback (`E3`): under the lock, windows that ended are recorded as
   over and the composition is applied with only the deadline already
   registered, so nothing is released that the next deadline would close.
   After the lock, the next deadline is registered. Then, under the lock,
   either the composition is applied again with what is registered, or, when
   the registration failed, every open window is recorded as over first and
   then composed, as the `catch` does today.
5. `A4`: the break activity is stopped after the lock is released, after the
   windows are recorded as over and the composition is applied.
6. `iosSwiftTest`, `qualityLint`; `AC-03` on the test iPhone with Posato open
   and closed, plus one website-window break (`TARGETS-013`) run; `AC-04` on
   the iOS 18 iPhone with the build the maintainer chooses.

## High-risk plan review

- **Verdict:** pending
- **Critical or Required findings:** pending
- **Resolution:** pending

## Result

- Pending.

## Completed-change review

- Pending.

## Checks

- Pending.
