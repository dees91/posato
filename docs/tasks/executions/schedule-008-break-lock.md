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

The stall seemed absent on the test iPhone when this plan was written
(Checks show it was there), so Swift tests own the
first mode: the fake centers try the lock without blocking on every stop and
on every start of an interval that has already begun. The second mode is
owned by the existing break tests and by a fake that delivers the nested
callback synchronously, as iOS does where the stall occurs.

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
   from inside such a start or stop, as iOS can, and the `E3` and `A1`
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

Open (`open`): whether iOS delivers a second callback to an extension that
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

- `A1`, `A4`, and `E3` decide under the compose lock and call Device Activity
  after releasing it, then read the table, the windows over, the registered
  deadline, and the clock again under the lock. `E3` registers the next
  deadline only while the consumed one is still registered.
- Window boundaries are computed from a clock read inside the lock in
  `applySchedule`, `handleIntervalStart`, `handleIntervalEnd`, and
  `handleWindowCallback`; a boundary less than `startMargin` ahead goes to its
  fallback. A website whose opening falls under `startMargin` after a first
  scheduled start now opens at the fallback, up to 20 seconds late, and
  stays blocked until then; the existing test for that start was updated.
- The freeze is not tied to one iOS version. The reporter of #236 saw it
  with 1.6.0 on iOS 27.2.1, and the test iPhone (iOS 26.5) had it too with
  the code before the fix: the driver waited 31 seconds for the app to
  answer after the tap, which the first reading of those runs missed
  because the break then showed. The change makes no such call under the
  lock on any version, so no run per version was added (`user-confirmed`,
  2026-12-03).
- `AC-01`: the three break tests failed on the code before the fix with
  callbacks delivered under the lock, and pass after it. The window case
  failed before step 5 and passes after it.
- `AC-03`, chained deadline: not reachable from the interface on one device.
  While one scheduled pause is on a break, an occurrence that starts during
  it offers no **Take a break**, and a break taken while both run gives both
  the same end, so different ends arise only from a break synced from another
  device. The maintainer's two-device run (2026-12-04, Mac in a Tart VM and
  the test iPhone) failed it: the later break was shielded about 7 minutes
  early. `observed` in the iPhone's system log: the extension chained the
  next deadline under the break activity's own name inside that name's end
  callback, and iOS then deleted the ended one-shot activity, with the new
  deadline under it. 1.6.0 has the same chain (`inferred`). Fixed as the
  maintainer decided (`user-confirmed`, 2026-12-04): a deadline is
  registered under whichever of two break names holds none and is not the
  name whose callback runs, the replaced name is stopped outside the lock,
  the latest registered deadline is the armed one, and a callback of either
  name is a break callback. A failing-first test reproduces the deletion.
  The review's P3 is folded in: the extension's earlier registration first
  checks that the registered deadline has not changed since it was read.
  The same two-device run on the fix passed (2026-12-04, `ab37446b`, Posato
  closed on the iPhone): the earlier break's site was shielded again at its
  own end, and the later break's site stayed allowed until the later end and
  was shielded right after it (runs `181141-4605`, `181337-deec`,
  `182134-52ec`, `182152-cb79`, `182917-7422`).
- `AC-04` ran on the maintainer's iOS 18 iPhone with a development build of
  this branch, with the maintainer's approval: Posato open only, no chained
  deadline. The development build reached that iPhone by mistake before the
  approval (the driver chose the wired iPhone; the test iPhone was paired
  over the network); the maintainer kept it there.

## Completed-change review

- One independent review: changes required. Required 1, the window margin
  of 1 second instead of the plan's `startMargin`: fixed as planned.
  Recommended 2 (no registration counts as later than the wanted deadline),
  3 (a refused chain no longer ends a break a deadline the app registered
  meanwhile covers, with a failing-first test), and 7 (the end callback
  reads its clock inside the lock): fixed. Recommended 4 (step 1 composes
  with the consumed deadline): declined, the gap predates this change and
  closing it would briefly shield a window still on its break. Recommended 5
  (tests for the new race paths): one test for 3; 2 cannot be ordered with
  the fake center. Optional 6 and 8: declined. Decisions `agent-delegated`.

## Checks

- `./gradlew iosSwiftTest`: 251 tests, 7 skipped, 0 failures;
  `./gradlew qualityLint`: passed.
- `AC-03` on the test iPhone (iOS 26.5), development build of this branch:
  **Take a break**, 5 minutes, showed "On a break until" about 1.2 seconds
  after the tap with Posato open (run `20261203-153504-bb54`); the driver's
  wait for the app to answer after the tap took 0.4 seconds, against 31.4
  seconds on the same iPhone with the code before the fix (runs
  `20261203-084431-988b`, `20261203-092746-b070`). Again on the head after
  the iOS-version correction: 0.4 seconds, break shown (run
  `20261203-195012-f322`). With one
  scheduled pause: the website blocked before the break
  (`20261203-154506-fbff`), the break started (`20261203-154519-4c37`), allowed with Posato closed during
  the break (`20261203-154531-a61d`), and blocked again at the first check
  one second after the deadline, Posato still closed
  (`20261203-155026-7266`).
- `AC-04` on the iOS 18.7 iPhone: the 5-minute break answered at once, the
  application idle 0.5 seconds and "On a break until" shown 1.2 seconds after
  the tap (run `20261203-152215-f9b9`), against a 31-second hang with 1.6.0 on
  the same iPhone; the break ended by itself at its end.
