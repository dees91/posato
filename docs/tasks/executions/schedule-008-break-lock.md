# Execution: `SCHEDULE-008`

- **Brief:** [schedule-008-break-lock.md](../specifications/schedule-008-break-lock.md)
- **Status:** `active`
- **Review tier:** `high-risk`
- **Implementer:** agent
- **Reviewer:** pending
- **Branch:** `schedule-008-break-lock`
- **Updated:** 2026-12-03

## Failure modes and why they are tested in isolation

- A Device Activity stop, or a registration of an interval that has already
  begun, made under the compose lock waits for the extension callback it
  delivers, which waits for the lock: a 31 s stall until iOS cancels the
  callback, with the callback's work lost.
- Moving such a call out of the lock releases a break before the deadline
  that restores it is registered, or composes from state that changed while
  the lock was free.

The stall needs iOS 18, which the test iPhone lacks, so Swift tests own the
first mode: the fake centers try the lock without blocking on every stop and
on every start of an interval that has already begun. The second mode is
owned by the existing break tests and by a fake that delivers the nested
callback synchronously, as iOS 18 does.

## Plan

Revised after the plan review. Calls that deliver a callback at once and are
made under the lock today: `A1` `armBreak` (the break interval ends at the
deadline and starts 15 minutes earlier, so it has nearly always begun);
`A4` `retireBreaks` (a stop); `E3` `handleBreakCallback` (the next break
deadline, registered from the break activity's own callback). Website window
registrations (`applySchedule`, `reconcile`, `IosEnforcementProvider`, the
foreground evaluation, and the extension's start, end, and window callbacks)
stay under the lock: `WindowActivities.shape` never registers a window whose
interval has begun, and their stops already run after the lock.

1. Failing tests first (`AC-01`): `FakeScheduleCenter` and
   `RecordingWindowCenter` record stops and already-begun starts made while
   the lock is held (non-blocking `flock` on the store's `compose.lock`). One
   test each for `A1`, `A4`, and `E3` (with a next deadline that differs from
   the current one) asserts that the call happened and that none was under
   the lock; each fails on `main`. A fake mode calls `handleBreakCallback`
   from inside such a start or stop, as iOS 18 does, and the `E3` and `A1`
   tests check what that nested callback composes.
2. `A1`: the wanted deadline is read under the lock and registered after it is
   released; then, under the lock again, the registered deadline is read back
   and `armBreak` returns true only when it covers the deadline asked for.
   Nothing is composed there, and the break is recorded only after success.
3. `A4`: the windows are recorded as over and the composition is applied under
   the lock; the break activity is stopped after the lock is released.
4. `E3`, in three steps. Under the lock: windows that ended are recorded as
   over, the composition is applied with only the deadline already
   registered, and the next deadline is computed. After the lock: the
   registration is read again and the next deadline is registered only if
   the registration is still the one step one consumed. Under the lock
   again, everything is read anew (table, windows over, the registered
   deadline, the time); a failed registration records every open window as
   over, as the `catch` does today, and the composition is applied. When the
   current table wants an earlier deadline than the one registered, one more
   registration and composition follow, with no further round.
5. Window registrations stay under the lock, but a window must also never
   begin before its start call. The time an evaluation uses is read inside
   the lock in `handleIntervalStart`, `handleWindowCallback`, and
   `applySchedule`. `WindowActivities.topUp` registers a boundary less than
   `startMargin` ahead at the boundary plus `fallbackDelay`, which `covers`
   still counts for that boundary. One more `AC-01` case: a top-up whose
   boundary is under 10 s ahead, run while the clock has passed it, makes no
   already-begun start under the lock.
6. `iosSwiftTest`, `qualityLint`; `AC-03` on the test iPhone, Posato open and
   closed, including the chained deadline; `AC-04` on the iOS 18 iPhone with
   the build the maintainer chooses.

Open (`open`): whether iOS 18 delivers a second callback to an extension that
is still inside its first. `E3` registers the break activity from that
activity's own callback, and `TARGETS-013` found that an already-begun
interval registered from its own callback was not monitored. `AC-03` and
`AC-04` check the chained deadline on the device. Switching the break
interval to start at the deadline would avoid the immediate start callback in
`A1`. It would not help `E3`, because replacing an interval that is in
progress delivers its end, so it is not part of this change.

## High-risk plan review

- **Verdict:** changes required in two rounds (2026-12-03); approved once the
  second round's finding was taken as the reviewer wrote it
- **Critical or Required findings:**
  1. Deferred window starts ignore the activity budget.
  2. A second round must re-read its state.
  3. `AC-04` does not exercise `E3`.
- **Resolution:** Findings 1 and 2 fall away, because window registrations
  stay under the lock (the reviewer's recommendation 1, taken as
  `agent-delegated`). `E3` reads all of its state again in its last step.
  `AC-03` and `AC-04` add a chained deadline, and the nested-callback risk is
  recorded as `open`. Recommendations 2 (re-validate before and after
  registering) and 3 (non-vacuous tests and a synchronous nested callback)
  are taken. Second round, Required: the clock that decides a window's
  interval shape can be read before the lock, so a window registered under
  the lock could have begun. The correction is step 5, as the reviewer
  proposed.

## Result

- Pending.

## Completed-change review

- Pending.

## Checks

- Pending.
