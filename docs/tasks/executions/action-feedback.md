# Execution: action feedback

- **Brief:** [../specifications/action-feedback.md](../specifications/action-feedback.md)
- **Status:** `done`
- **Review tier:** `standard`
- **Implementer:** Claude Code with four area agents in separate worktrees
- **Reviewer:** independent agent (completed-change review and focused re-review)
- **Branch:** `audit-action-feedback`
- **Updated:** 2026-12-06

## Plan

1. Design-system foundation: `PosatoButton` busy state, enabled swipe actions,
   a tinted activity indicator.
2. Area fixes in parallel worktrees with disjoint write surfaces: session and
   schedules; targets, pause sets, and transfer; sync and This Mac setup;
   Android bridges and the Mac quit path.
3. Merge, run `quality`, independent review, verify on every target.

## Result

- Every PARTIAL and MISSING finding of the
  [audit](../../wiki/topics/action-feedback-audit.md) is addressed. Notable
  behavior: Sync now waits for its exchange and reports the result with a
  cause class; workspace removal shows progress, failure, and success on every
  device (`DESIGN.md` updated); results of scheduled End early, breaks,
  history, import, and export are no longer discarded; file and folder
  pickers separate failure from cancel; Android keeps picker, grant, and
  disclosure requests through rotation and theme changes.
- Deviation, decided by the agent under the maintainer's delegation: the
  menu bar's **Resume restrictions…** still only opens Session, because
  `DESIGN.md` forbids the menu from raising an administrator prompt.
- Deviation: `PosatoAlertAction` gained no enabled state; no flow needed it.

## Completed-change review

- **Verdict:** approved after corrections.
- **Required findings:** Android answers were still lost when a rotation
  cancelled the waiting screen (fixed with `configChanges` and a recreation
  path that frees the request); the app chooser stayed busy after its
  activity was destroyed (fixed by dismissing on `ON_DESTROY`).
- **Resolution:** corrected in `b13de405`; focused re-review approved.
- **Advisory findings applied:** a mirroring Android test replaced; Sync now
  presses answered in `finally`.

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| `./gradlew quality` | pass | after the area merges; focused lint, compile, and tests after each later correction |
| macOS Tart VM, full action list | pass after two fixes | found the missing "Tried again" caption and accessibility presses of disabled buttons; both fixed in `d60ac2d2` and rechecked |
| Linux Tart clone | pass | install progress, empty app catalog, session, schedules, sets, folder sync with induced failures |
| Windows Tart clone | pass | app scan, login entry, session retry captions, schedules, sets, folder sync |
| Android emulator (own AVD) | pass | rotation and dark mode during pickers, disclosure, app chooser, folder sync, session, schedules, sets |
| iOS Simulator | pass (end states) | most progress states finish under one frame there |
| Test iPhone | pass after one fix | Screen Time allow and refusal, import, scheduled End early and breaks, first iCloud link progress; export hung behind the busy dialog, fixed in `34cb010e` and rechecked with the Mac export |

Fast local writes (schedule rows, set rename, website removal) usually end
before a snapshot can see their progress; their end states and the slow
paths (helper, sync, prompts, folder, file pickers) were observed.

## Blockers and accepted risks

- Not reached on the test iPhone: iCloud linking does not finish there on
  this branch or on `main` (test account or CloudKit zone), so Sync now and
  Remove workspace were verified on the Mac only; Clear history needs a
  finished day, and the driver cannot move the iPhone clock.
- Accepted risk: an Android language change or process death while a picker
  is open drops that pick; the screen returns idle and a new press works.
- Follow-up (exists on `main`): on Windows and likely Linux, a failed Retry in
  an active session reports a failed clear instead of a failed apply.

## Final

- **Status:** `done`
- **Outcome:** met on macOS, Linux, Windows, Android, the Simulator, and the
  test iPhone, with the limits above.
