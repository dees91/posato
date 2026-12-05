# `HISTORY-002`: Show a calm history of scheduled pauses in Schedules

- **Review tier:** High-risk
- **Tier reason:** It adds a behavioral record on the device (which days
  scheduled pauses ran as planned or were ended early) and changes
  `PRIVACY.md`, which `docs/tasks/README.md` treats as sensitive data. It
  changes no synchronization, export, or enforcement.
- **Dependencies:** None. Release 1.7, wave 1. `SESSION-012` runs in
  parallel and owns the shared session write path; this row adds migration
  17 and touches the schedule store, host, and Schedules screen only.
- **Integration group:** PR-HISTORY
- **Authority:** [Release roadmap](../release-roadmap.md) revision 43, row
  `HISTORY-002`; [the history decision](../../product/history-decisions.md)
  (`user-confirmed` 2026-10-30 and 2026-11-03, PR #219) owns what a day
  records, when it is written, where it lives, and the visual form;
  `DESIGN.md` "Calm history of scheduled pauses". The maintainer approved
  delivery end to end on 2026-12-05.
- **Record:** [history-002-calm-history.md](../executions/history-002-calm-history.md)

## Outcome

On every platform, Schedules shows a **History** disclosure below the list:
a grid of recent weeks in which a day whose scheduled pauses all ran to
their end shows a filled square, a day with an **End early** shows a ring,
and every other day a quiet dot, with no totals. **Clear history** deletes
the recorded days after a confirmation. Each device keeps its own day record
locally; it is never synchronized or exported.

## Boundaries

- A local table of day rows (date and one of two outcomes), one state row
  (the last final date and whether the section is collapsed), and the
  instant each schedule's plan last changed on the device, written
  from the existing plans and facts as the decision says: ended early at
  once when End early is authored here or received, ran as planned when the
  day is final, a 7-day catch-up bound, 53-week retention, and **Clear
  history** that keeps the last final date.
- The `PRIVACY.md` text the decision accepted, and one sentence on the
  plan-change instant; the privacy manifests and App
  Store label are rechecked, not changed.
- `posato-control flow history` reads the section through the accessibility
  tree and can clear it; the `verify-posato` schedules map gains the recipe.
- Non-goals: sync intents, operation kinds, export, diagnostics, manual
  sessions, counts or streaks of any kind, notifications, the translated
  website privacy pages and public packaging (`DOCS-008`).

## Acceptance

- `AC-01`: Failing-first derivation and store tests with an injected clock
  and zone cover each case the decision's delivery plan lists, fail before
  the implementation, and pass after it.
- `AC-02`: On the Mac in Tart, Linux and Windows Tart clones, the test
  iPhone, and Android, one real-time run per target: a schedule ends
  naturally and, once its day is over, `flow history` reads that day as
  **Ran as planned**.
- `AC-03`: On the Mac in Tart, **Clear history** asks first, then the grid
  shows no recorded day, and the next check does not catch the cleared days
  up again.
- `AC-04`: `PRIVACY.md` holds the accepted history text; nothing new
  reaches sync, export, or diagnostics.

## Verification

<!-- Unattended by default (AGENTS.md): macOS in a Tart VM with --vm, never on the host Mac; iOS on the test iPhone. -->

- `./gradlew quality`, which runs the shared tests for `AC-01`.
- `AC-02` and `AC-03` through `posato-control` as the decision plans: Tart
  guests (Mac on line `peer`, Linux, Windows) move the guest clock past
  midnight after a 15-minute occurrence; the test iPhone and Android run a
  23:50 to 00:05 schedule and read the history after 00:05.

## Decisions or blockers

- `agent-delegated` 2026-12-05, within the decision: day names and month
  names come from the platform's locale (first weekday, short standalone
  names); a week's accessibility label names its start date with the year
  and lists its days separated by commas; a day row written for a date that
  is not final yet (an End early today) is shown only once the day is
  final; the section shows while there is a schedule or a stored day.
- `user-confirmed` (2026-12-05, plan review R1): each device records, on
  the device only, when each schedule's days, times, or on-off state last
  changed; a run counts only if it started after that change. Days caught
  up for a schedule changed on another device while this one was off stay
  blank. `PRIVACY.md` names this instant in one sentence.
- `user-confirmed` (2026-12-05): the history starts at the first check on
  the device (a fresh install or the update to 1.7); earlier days stay
  dots, with no catch-up from the current schedules.
