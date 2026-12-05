# `SESSION-012`: Received pauses and early ends survive a busy database on the desktops

- **Review tier:** Standard
- **Tier reason:** It changes how the shared session store and the session
  owner react to a refused SQLite write, on the path every pause takes; it
  touches no authorization, data format, or decision about what is paused.
- **Dependencies:** None. Release 1.7, wave 1.
- **Integration group:** PR-DESKTOP-WRITES
- **Authority:** [Release roadmap](../release-roadmap.md) revision 43, row
  `SESSION-012`; the defects and their likely cause are in the
  [`RELEASE-010` record](../executions/release-010-release-1-6.md); the
  maintainer asked for the row to be delivered on 2026-12-05.

## Outcome

On the Mac, Linux, and Windows, a pause received through the folder is
enforced without **Retry**, and **End early** on a scheduled pause ends a
manual pause that runs beside it, even while another database connection
writes at that moment.

## Boundaries

- `observed` in code: the desktop opens one SQLite connection per database
  thread (`Dispatchers.IO`); a transaction that reads and then writes is
  refused at once (`SQLITE_BUSY`, no busy wait) while another connection
  holds the write lock. Android and iOS run their database work on one
  thread and are not affected.
- `observed` in code: the session intents read and the retained expiry
  markers read sweep retention, so they write; a refused read halts the
  session reconcile, and `readDesiredLocked` turns that halt into
  `APPLY_FAILED`, which the owner treats as settled until **Retry**.
- `observed` in code: **End early** on a scheduled pause starts the manual
  end and the scheduled end at the same time; a refused manual end shows
  `END_FAILED`, and the next session status replaces it.
- The fix stays in shared code. A halt that keeps failing still asks for
  **Retry**, as `CORRUPTION` and a failure that persists do now.
- Non-goals: serializing the desktop database dispatcher, the schedule
  store's own writes, the expired session the Linux and Windows helpers
  report (`SESSION-011`), and the iPhone and Android checks (`RELEASE-011`).

## Acceptance

- `AC-01`: Failing-first tests that fail on `main` and pass with the
  change: the session intents and expiry markers read while another
  connection holds the write lock; an early end while another connection
  holds the write lock for a moment; a received pause whose reconcile halts
  once is enforced on the next tick with no **Retry**; **End early** on a
  scheduled pause starts the scheduled end only after the manual end
  finished; and `END_FAILED` stays while the session still runs.
- `AC-02`: The existing session, sync, and schedule tests pass unchanged.
- `AC-03`: In Tart, repeated pauses received from another device through
  the folder are enforced without **Retry** on Windows, Linux, and the Mac.
- `AC-04`: In Tart, repeated **End early** presses on a scheduled pause
  received from another device, with a manual pause running, leave no
  manual pause and nothing enforced.

## Verification

<!-- Unattended by default (AGENTS.md): macOS in a Tart VM with --vm, never on the host Mac. -->

- `./gradlew quality` for `AC-01` and `AC-02`.
- `AC-03` and `AC-04` with `posato-control`: Posato's own Android emulator
  creates the folder workspace and sends the pauses and schedules; each
  desktop guest (`--vm primary`, the Linux clone, the Windows clone) joins
  in turn through `relay`. Five received pauses per desktop; three early
  ends on Windows, where `RELEASE-010` saw the defect, and one each on Linux
  and the Mac.

## Decisions or blockers

- A session store transaction that SQLite refuses tries once more after
  500 ms, as the import writer already does; a halt that the next tick
  clears raises no lasting notice; the scheduled end waits for the manual
  end: `agent-delegated` 2026-12-05 under the maintainer's request to
  deliver the row.
