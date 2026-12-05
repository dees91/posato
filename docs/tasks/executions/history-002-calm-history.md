# Execution: `HISTORY-002`

- **Brief:** [history-002-calm-history.md](../specifications/history-002-calm-history.md)
- **Status:** `active`
- **Review tier:** `high-risk`
- **Implementer:** agent
- **Reviewer:** independent agent (plan and completed change)
- **Branch:** `history-002-calm-history`
- **Updated:** 2026-12-05

## Plan

1. **Failure inventory, then failing tests.** E2E cannot reach the
   boundary instants, the 7-day bound, 53-week retention, daylight-saving
   days, a zone change, a clock rollback, or a late received End early, so
   these are shared tests against the real SQLite schema with an injected
   clock and zone (`ScheduleHistoryTest`), plus the migration test. Each
   case of the decision's delivery plan is one test; all fail first.
2. **Data.** Migration 17 adds `local_history_day` (epoch day, outcome
   `kept` or `ended`) and `local_history_state` (one row: last final epoch
   day, nullable, and `collapsed`), and a nullable
   `local_schedule.changed_epoch_millis`: the instant the plan's days,
   times, or on-off state last changed on this device (save, turn on,
   import, or a synced change), kept as it is when only the name or set
   changes. Nothing touches sync intents, operation kinds, export, or
   diagnostics.
3. **Derivation.** A pure `ScheduleHistory` in the schedules domain: from
   the plans, facts, zone, now, and last final date it walks the dates from
   `max(lastFinal + 1, today - 7)` to yesterday and stops at the first date
   that is not final (an occurrence that started on it by the current plan,
   enabled and not skipped, has neither reached its planned end nor been
   ended early). Only runnable plans count, never one the workspace
   refused, and only occurrences that started at or after their plan's last
   change. A final date is `ended` when one of its counted occurrences was
   ended early, `kept` when it has any counted occurrence, and has no row
   otherwise. The first check on a device records no day: it sets the last
   final date to yesterday. The read, the rows, and the last final date
   are one transaction; `kept` is insert-or-ignore, `ended` replaces, and
   the last final date only moves forward. Rows older than 53 weeks are
   deleted when it advances.
4. **Ended early at once.** In the transaction that writes an `end` fact
   (End early here in `recordFact`; received or pending ends in
   `materialize`, which gains today's date), an `ended` row is written for
   the occurrence's start date when that date already has a row, or when it
   is after the last final date and within `today - 7 .. today + 1`;
   otherwise, or before the first check, it is ignored. Received ends are taken from every `synced.ends`
   before `writeSyncedFacts` filters them to the schedules shown, so they
   count even for schedules the workspace removed.
5. **Evaluation points.** `ScheduleHost.evaluate` (launch, minute ticks,
   foreground and wake refreshes, store changes after sync) calls the
   `advanceHistory` port first, before any early return; a failure is
   caught there and never changes the pause. `advance` writes nothing and
   sweeps no retention unless a date became final or a row must go, and it
   signals only on the history store's own change flow, which the host does
   not collect, so it never wakes the host or adds a write each minute.
6. **Interface.** A **History** disclosure row in the shared Schedules list
   (open by default; the collapse is stored), the caption, the grid as
   `DESIGN.md` describes (weeks that fit up to 53, current week at the
   right, platform first weekday and short names), the legend, the empty
   caption, **Clear history** with its confirmation, one accessibility
   element per week. Every shipped language in the same commit.
7. **Tooling.** `posato-control flow history` (read, `--date --expect`,
   and `--clear`, which presses **Clear history** and its confirmation),
   the schedules feature map, and a tracked scenario for the section.
8. **Documents.** `PRIVACY.md`, `DESIGN.md` and the decision page marked as
   delivered, the manifest recheck, one wiki-log entry at closeout.
9. **Verification.** `qualityLint` per commit, `quality` on the final tip,
   one real-time run per target, then the completed-change review.

## High-risk plan review

- **Verdict:** changes-required (independent agent, 2026-12-05), then
  folded.
- **Critical or Required findings:**
  - R1: counting the current plan's occurrences also counts one the plan
    placed in time already past when it was created, turned back on, or
    moved earlier the same day, so that day reads as kept although nothing
    ran; the decision says a plan change is not an outcome.
  - R2: a history failure inside `evaluate` could skip the check through an
    early return or turn a running pause into Retrying, and a write or
    change signal each minute would add contention and wake the host.
  - R3: received ends are filtered to the shown schedules before they are
    written.
- **Resolution:** R2 and R3 are folded into steps 4 and 5 with failing
  tests (the host test with a refused history write, and a received end
  for a removed schedule). The Recommended findings (runnable plans only,
  one transaction with forward-only writes, the first check stated and
  tested, a stored day keeps the section shown, the scenarios) are folded.
  R1: the maintainer chose (`user-confirmed` 2026-12-05) the local
  plan-change instant with its stated limit for changes received after a
  device was off, one `PRIVACY.md` sentence for it, and a history that
  starts at the first check with no catch-up; the failing tests were
  adjusted first (plan created, turned on, or moved earlier after its
  time; a rename or a later move still counts; a received change leaves
  caught-up days blank; the first check records nothing).
