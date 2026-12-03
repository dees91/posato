# `SCHEDULE-008`: Take a break without freezing the iPhone

- **Review tier:** High-risk
- **Tier reason:** It changes how the app and the monitor extension share the
  App Group compose lock while they register Device Activity, the path that
  decides when restrictions open and close; a wrong order can release a
  website or app during a pause with no registration to restore it.
- **Dependencies:** None. Release 1.7, wave 1.
- **Integration group:** PR-BREAK-LOCK
- **Authority:** [Release roadmap](../release-roadmap.md) revision 44, row
  `SCHEDULE-008`; issue [#236](https://github.com/dees91/posato/issues/236);
  the maintainer named the row and asked for implementation on 2026-12-03.

## Outcome

**Take a break** answers at once on every supported iPhone, and the break
releases and restores the scheduled pause as before.

## Boundaries

- `observed` 2026-12-03 on the maintainer's iPhone (iOS 18.7.8, App Store
  1.6.0): the app's main thread stopped for 31.10 s while the monitor
  extension, called for the break's interval start, waited at the compose
  lock; iOS cancelled the extension request and the app continued. The
  reporter of #236 saw the same freeze on iOS 27.2.1, and the test iPhone
  (iOS 26.5.2) showed it too: a 31 s wait for the app to answer after the
  tap, which a first reading of those runs missed. It is not tied to one
  iOS version.
- `inferred`: `armBreak` registers the break activity while it holds the
  compose lock. Its interval already started, so the registration can
  return only after the extension's start callback, which needs the lock.
  `TARGETS-013` met the same 31 s wait for stops (2026-11-01) and moved them
  out of the lock; registrations of an interval that already started were
  not covered.
- No Device Activity stop, and no registration of an interval that has
  already begun, is made while the compose lock is held, in the app or the
  extension: both deliver a callback at once, and the callback waits for the
  lock. Website window registrations stay under the lock, because their
  interval never starts before the start call (`WindowActivities.shape`,
  with the time read inside the lock) and delivers no callback; narrowing the rule to these calls is `agent-delegated` from
  the plan review on 2026-12-03.
- Nothing is released whose return is not registered: a break is still taken
  only after its deadline is registered, and a deadline that cannot be
  registered still ends every open break.
- Non-goals: the Kotlin host, the break rules of `SCHEDULE-007`, the Mac.

## Acceptance

- `AC-01`: Failing-first Swift tests record every stop, and every
  registration of an interval that has already begun, made while the
  compose lock is held, through the app's break arming, its retirement of
  breaks, and the extension's break callback; they fail on `main` and pass
  with the change.
- `AC-02`: The existing break and window tests pass unchanged in what they
  assert about what is released and restored.
- `AC-03`: On the test iPhone a 5-minute break starts at once and the pause
  returns at its end, with Posato open and with Posato closed, including a
  chained deadline: two scheduled pauses on a break with different ends,
  each returning at its own end while Posato is closed.
- `AC-04`: On an iPhone where 1.6.0 freezes, **Take a break** answers at once, the
  break starts, and the pause returns at its end; once with a chained
  deadline as in `AC-03`.

## Verification

<!-- Unattended by default (AGENTS.md): macOS in a Tart VM with --vm, never on the host Mac; iOS on the test iPhone. -->

- `iosSwiftTest` for `AC-01` and `AC-02`; `flow break start` runs on the test
  iPhone (`-t device`) for `AC-03`.
- `AC-04` is the one attended step. It was chosen while the freeze seemed
  absent on the test iPhone; the record shows it was there.

## Decisions or blockers

- Which build reaches the maintainer's iPhone for `AC-04` (an internal TestFlight
  build or a development build) is decided with the maintainer before that
  step, because that iPhone holds the maintainer's real Posato data.
