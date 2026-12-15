# Execution: `QUALITY-025`

- **Brief:** [quality-025-evidence-commands.md](../specifications/quality-025-evidence-commands.md)
- **Status:** `active`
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

- **Verdict:** `changes-required`, then folded.
- **Critical or Required findings:** a removal on the iPhone skipped the
  protected-fixture guard and ignored `--destroy-fixture`. Resolved in
  `6deba57e`: the guard runs on the device and the README says so.
- **Advisory findings:** accepted and folded: the row now counts as open
  once a button id is reached, because a running sync relabels the button;
  the README describes `status`, a launch on another phone, and the
  two-hour limit precisely. Declined: renaming the console copy
  `desktop-app.log` on the device.

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| `vm sync-fixture delete-zone` with no clone, `main` | fail as reported: `PRECONDITION_NOT_MET`, "not signed in" | run `20261215-122125-da48` |
| the same on the branch | pass: `VM_UNAVAILABLE`, names the missing clone | run `20261215-125111-f9d3` |
| iPhone, `launch --system-log`, then `launch`, `main` | fail: the reader stopped, no `systemLogPath` | runs `20261215-122319-d34f`, `-122337-0870` |
| the same on the branch | pass: the reader lives and keeps the relaunched app's lines | runs `20261215-122810-bacc`, `-122815-41ed`, `-123339-7be0` |
| iPhone after a relaunch, `flow icloud remove` and `tap --id sync_remove_workspace`, `main` | fail: `UNSUPPORTED_ON_TARGET`, `ELEMENT_NOT_FOUND` | runs `20261215-122349-3b69`, `-122350-c47c` |
| iPhone after a relaunch, `flow icloud remove`, then `link`, branch | pass: one press each, `not linked`, then `sync completed` | runs `20261215-123345-70e5`, `-123607-ea10` |
