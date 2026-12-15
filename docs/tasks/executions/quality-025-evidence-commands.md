# Execution: `QUALITY-025`

- **Brief:** [quality-025-evidence-commands.md](../specifications/quality-025-evidence-commands.md)
- **Status:** `done`
- **Review tier:** `standard`
- **Implementer:** coding agent
- **Reviewer:** a separate review agent
- **Branch:** `quality-025`
- **Updated:** 2026-12-15

## Plan

1. Reproduce each defect with the driver built from `main` and record its
   error code.
2. Fix the four commands and update the driver README and `verify-posato`.
3. Rerun each failing command on the branch, then one iCloud pass with a
   Mac clone and the test iPhone.
4. Completed-change review, `./gradlew quality`, closeout.

## Result

- `db query`: the statement runs inside a temporary view, and each BLOB
  comes back as its literal (`X'0A1B'`). The macOS guest's `sqlite3` prints
  a BLOB's raw bytes, and the strict read of that output failed the
  command. The driver now reads every command's output as UTF-8 with U+FFFD
  for bytes that are not, so a statement no view can hold, such as a
  `PRAGMA`, still returns, with `replacedBytes: true`.
- Deviation: the first branch build only read the output leniently. On the
  guest that returned the row, but the envelope carried raw control
  characters that a strict JSON reader refused, so BLOBs became literals.
- `vm sync-fixture`: every action first checks that the line's clone exists
  and runs, and otherwise stops with `VM_UNAVAILABLE` and names the clone,
  before the disk guard. A wrong sign-in now says whether the guest has no
  account, another one, or several. `RELEASE-012` showed that a fresh clone
  needs no onboarding (`zone-deleted` on a clone created minutes before),
  so the message does not ask for it.
- `flow icloud link|remove` runs on the test iPhone. A new
  `PhoneICloudRow` goes to Session, scrolls to one of the row's buttons by
  id, and taps the row only when none can be reached, since a tap on an
  open row closes it. It reads the row again after each scroll, and
  presses the removal alert's button by its title, because that alert has
  no ids and hides the row. A removal there takes the protected-fixture
  guard of a Mac removal, with the configured test account standing for
  the phone's.
- `launch -t device` without `--system-log` or `--fresh` keeps a live
  reader on the same phone and names its file.
- Deviation: the first iPhone removal on the branch left the alert open,
  because the confirmation was looked up by tree path. The alert is now
  pressed by its title.

## Completed-change review

- **Verdict:** `changes-required` twice, each folded; no Critical finding.
- **Critical or Required findings:** a removal on the iPhone skipped the
  protected-fixture guard and ignored `--destroy-fixture` (folded in
  `6deba57e`: the guard runs on the device and the README says so). The
  re-review asked for the `db query` runs in this record and for the
  iPhone flows rerun after `6deba57e` (both below).
- **Advisory findings:** folded: the row counts as open once a button id is
  reached, because a running sync relabels the button; a missed reveal
  keeps no failure capture; two statements in one `--sql` run as given; the
  README covers `status`, another phone, the two-hour limit, and repeated
  column names. Declined: renaming the console copy `desktop-app.log` on
  the device.

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| `vm sync-fixture delete-zone` with no clone, `main` | fail as reported: `PRECONDITION_NOT_MET`, "not signed in" | run `20261215-122125-da48` |
| the same on the branch | pass: `VM_UNAVAILABLE`, names the missing clone | run `20261215-125111-f9d3` |
| iPhone, `launch --system-log`, then `launch`, `main` | fail: the reader stopped, no `systemLogPath` | runs `20261215-122319-d34f`, `-122337-0870` |
| the same on the branch | pass: the reader lives and keeps the relaunched app's lines | runs `20261215-122810-bacc`, `-122815-41ed`, `-123339-7be0` |
| iPhone after a relaunch, `flow icloud remove` and `tap --id sync_remove_workspace`, `main` | fail: `UNSUPPORTED_ON_TARGET`, `ELEMENT_NOT_FOUND` | runs `20261215-122349-3b69`, `-122350-c47c` |
| iPhone after a relaunch, `flow icloud remove`, then `link`, branch | pass: one press each, `not linked`, then `sync completed` | runs `20261215-123345-70e5`, `-123607-ea10` |
| Mac clone joined from a checkpoint, `db query --sql "select * from sync_replica_checkpoint"`, `main` | fail as reported: `COMMAND_FAILED`, `MalformedInputException` | run `20261215-134419-f6c7` |
| the same on the branch (`33ebd404`) | pass: one row, each BLOB as an `X'…'` literal, `replacedBytes: false`; `pragma user_version` runs as given | runs `20261215-134614-bada`, `-134616-4283` |
| `vm sync-fixture status` on a clone that was never onboarded | pass: `local-only` | run `20261215-133706-7791` |
| iPhone after a relaunch, `flow icloud remove`, then `link`, at `6deba57e` | pass: `not linked` with no press needed, then one press, `sync completed` | runs `20261215-130412-9ee5`, `-130527-9822` |
| Mac removal, then `delete-zone` in the running clone, then `vm destroy` | pass: one press, `zone-deleted` | runs `20261215-134625-6697`, `-134905-b9b4`, `-134921-8309` |
| at `4421d485` with a protected fixture listed for the test account, `flow icloud remove -t device` | pass: `REFUSED_WITHOUT_CONFIRMATION` before the phone is touched | run `20261215-141433-654c` |
| at `4421d485`, iPhone `launch --system-log`, relaunch, `flow icloud link`, relaunch, `flow icloud remove` | pass: one press each; the reader keeps the lines of the last relaunched instance | runs `20261215-141434-db22`, `-141437-dfcb`, `-141619-67bb` |
| `./gradlew quality` | pass at `4421d485` | local |

## Blockers and accepted risks

- Two waits: the host fell below the 20 GB reserve for about an hour, and
  another session's runs drove the test iPhone at the same time as one
  iPhone run, which then failed with `DRIVER_FAILED` (runs
  `20261215-124638-927c`, `-124838-4b37`); those runs are not counted.
- The test iPhone started this row linked to a leftover workspace. It ends
  unlinked, and the test zone is deleted.
- Following `RELEASE-012`, the first clone was destroyed with
  `--keep-workspace` while the iPhone stayed linked, so a fresh clone could
  join from its checkpoint; the workspace was removed on every device
  afterwards.

## Final

- **Status:** `done`
- **Outcome:** met.
