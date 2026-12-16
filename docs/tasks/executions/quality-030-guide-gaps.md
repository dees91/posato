# Execution: `QUALITY-030`

- **Brief:** [`../specifications/quality-030-guide-gaps.md`](../specifications/quality-030-guide-gaps.md)
- **Status:** `done`
- **Review tier:** `standard`
- **Implementer:** implementation agent
- **Reviewer:** independent review agent
- **Branch:** `quality-030`
- **Updated:** 2026-12-16

## Plan

1. Add the missing element ids in the shared user interface.
2. Show each driver fault failing with the driver from `main`, then fix it: a regression test where only one device setting shows the fault, an E2E run where the emulator or the iPhone does.
3. Add `flow schedule --start-in`, use the new ids in the flows that pressed English labels, and close the Windows OneDrive reminder in the clone.
4. Rewrite each gap screen's `setup` and `reach`, then capture the changed guides on the emulator, the Linux, Windows, and Mac clones, and the test iPhone, in English and Polish.
5. Independent completed-change review, then the closeout.

## Result

- `HELP-004` left 64 `gap` lines in `docs/help/en/guides`; 3 remain, all on the Mac, each with its cause in the guide.
- New element ids, with no change to a label or layout: `session_sync_row`, `mac_setup_row`, `mac_standing_grant`, `notification_setting`, `action_more_pause_sets`, and `pause_set_menu`. The flows that pressed the English labels of the sync row and the export menu now use the ids.
- `flow set --make-default` on iOS opens the set and uses its page's menu, since an iOS row has no menu button. `flow onboard` on Android waits up to 5 seconds for the notification request instead of failing when it comes late. `flow schedule` reads the device's clock and sets a 12-hour picker through its AM and PM wheel.
- `flow schedule --start-in M --length M --await-start` starts a scheduled pause during a guide's setup. `flow folder link --clear` removes a linked workspace and empties the folder's `Posato` folder first, so each folder guide starts from a new workspace; on the iPhone it handles only the driver host's folder. On the iPhone, `link` chooses the folder in the Files picker, and `remove` confirms in the alert that hides the row.
- `build -t desktop --update-feed` builds a package with a test feed, so the Mac's Updates section shows and `update/mac` is captured.
- Windows: every `launch` sets the OneDrive policies `KFMBlockOptIn` and `DisableFileSyncNGSC` in the clone, removes OneDrive's login entry, and stops its processes. The golden image stays as it is. `scrollTo` now centers the element, since a marker below the 720-pixel image counted as in view.
- Gaps that stay: `website-still-opens/mac` needs a failed apply, which only the host's `vm network --state off` causes, while a guide's setup runs in the guest. `remove/mac` and `mac-no-password/mac` need This Mac options below the window edge: in the guest, `scrollTo`'s wheel events leave the Session page where it is (runs `q030-mac-remove`, `q030-mac-scroll-1`, ELEMENT_NOT_FOUND), while the host's `vm scroll` moves it (run `q030-mac-vmscroll3`). Making the guest wheel move that page is follow-up work for the driver.
- Decisions (`agent-delegated`): no new tap markers, since they would need new step text in every language; the iPhone links through the driver host's On My iPhone folder rather than iCloud; `--clear` is a driver option rather than a cleanup step outside the driver.

## Completed-change review

- **Verdict:** one independent review, no Critical findings and two Required, both fixed. `flow folder link --clear` removed a linked workspace before it refused an unsupported folder; it now checks the target and the path first and needs an absolute path. It also pressed **Remove workspace** on an iCloud workspace, past the fixture guard of `flow icloud remove`; it now refuses with `REFUSED_WITHOUT_CONFIRMATION` when the row reads iCloud.
- Accepted Recommended fixes: a KDoc moved back to the constant it describes, and `flow schedule` reports `awaitedStart`, since it echoes the option rather than a checked start.
- Declined: reading the section by id instead of English labels, since every flow and guide setup runs Posato in English; the Optional checks of option combinations in `flow schedule` and `--update-feed` off the desktop.

## Verification

Each capture ran `guide capture --language en,pl` with the guide's setup, after `launch --fresh` and `flow onboard`, and each image was checked by eye.

| Check | Result | Evidence |
| --- | --- | --- |
| `flow onboard` on the `posato-android` emulator after `launch --fresh`, driver from `main` | failed: ELEMENT_NOT_FOUND `onboarding_permission_android_action` with the notification request showing | run `q030-onboard-baseline-2` |
| The same after the fix, five times | passed | runs `q030-onboard-fixed-4` to `-8` |
| `flow set --make-default` on the test iPhone, before and after | failed: no "More actions for Work" button; then passed | runs `q030-iphone-make-default-baseline`, `-fixed` |
| `flow schedule` on the test iPhone with a 12-hour clock, before and after | failed: "Requested adjust to value '18' which is not one of the possible values 1..12"; then passed. The 24-hour clock passed before the fix | runs `q030-iphone-schedule-baseline-en`, `-fixed-en3`, `-baseline` |
| `SystemTimeWheelsTest`, written before the fix | failed, then passed | local |
| Emulator captures: export-import, pause-sets, first-pause, folder-sync, pairing-code, remove-workspace, pause-not-reached, take-a-break | all passed | runs `q030-android-export-import`, `-pause-sets`, `q030-android2-first-pause`, `q030-android3-*` |
| iPhone captures: sync-iphone-and-mac, folder-sync, pause-notices, export-import, first-pause, schedule-a-pause, schedule-history, take-a-break, pairing-code, remove-workspace, pause-not-reached | all passed | runs `q030-iphone3-*`, `q030-iphone4-remove-workspace`, `-pause-not-reached` |
| iPhone `flow folder link` and `remove` before their fixes | timed out; no `sync_remove_workspace`; then both passed | runs `q030-iphone-folder-link`, `q030-iphone-folder-remove`, `-remove-fixed`, `-link-fixed2` |
| Linux clone captures: export-import, pause-sets, folder-sync, remove-workspace, pause-not-reached, take-a-break, pairing-code | all passed | runs `q030-linux-*`, `q030-linux2-*`, `q030-linux3-*` |
| Windows clone captures: export-import, pause-sets, folder-sync, pairing-code, remove-workspace, pause-not-reached, take-a-break | all passed, no OneDrive reminder in any image | runs `q030-win-*`, `q030-win2-*`, `q030-win3-*` |
| Windows folder-sync before the `scrollTo` change | marker below the image | run `q030-win-folder-sync` |
| OneDrive state in the Windows clone after `launch` | both policies set, no OneDrive process, no login entry | run `q030-win-onedrive-state` |
| Mac clone captures: update, sync-iphone-and-mac, pause-notices, export-import, pause-sets, take-a-break, folder-sync, pairing-code, remove-workspace, pause-not-reached | all passed | runs `q030-mac-*` |
| Mac website-still-opens, remove, mac-no-password with their gaps | passed, one gap each | runs `q030-mac-website-still-opens`, `q030-mac3-remove`, `q030-mac3-mac-no-password` |
| `flow export` on the emulator (AC-04) | passed, file written | run `q030-android-flow-export` |
| `flow icloud remove` on the Mac clone after the captures (AC-04) | opened the row by `session_sync_row` and pressed **Remove workspace** once, and `vm destroy` then found no linked workspace; but the wait timed out (WAIT_TIMEOUT) with the row read as `unknown`, cause `open`, since the clone was destroyed | runs `q030-mac-icloud-remove`, `q030-mac-destroy2` |
| `flow folder link --clear` after the review fixes, on the emulator | a relative `--path` refused with USAGE before any change; then `/sdcard/PosatoSync` linked (`linked`) | runs `q030-android-clear-relative`, `q030-android-clear-final` |
| `./gradlew :posato-control:check`, `./gradlew quality` | passed after the review fixes; one `:posato-control:check` run before it failed in `SystemLogReaderLifetimeTest`, which this change does not touch, and passed on rerun | local |

The PR review found that a folder workspace and an iCloud one share **Sync now** and **Remove workspace**, so the
new row id let `flow icloud` take a folder workspace for a linked iCloud one, and let `--clear` remove a workspace
whose mode it had not read. The driver now reads the mode from the sync row's title (`SyncRow`) and refuses before
any press: `flow icloud link` and `remove` need "iCloud", `flow folder remove` and `--clear` need "Folder sync", and a
row it cannot read, as behind the iPhone's removal alert, refuses too. On Android `--clear` checks `--path` with the
picker's own rule before anything changes, and on Windows a workspace folder that cannot be deleted fails the command.
The mode is read right before the first press, so a **Remove workspace** that appears late is checked too, `--clear`
empties the folder only once the section reads as unlinked, and the picker's rule refuses `.` and `..` components.
`SyncRowTest`, `FolderRemovalGuardTest`, and `FolderClearingTest` failed before these fixes and pass after them; the
device runs on the corrected head are cited in the pull request.

## Blockers and accepted risks

- The OneDrive reminder did not appear in a 12-minute watch of the clone before the fix (runs `q030-win-watch-1` to `-12`), so AC-03 rests on the reminder being prevented, not on one seen and closed. `QUALITY-029` saw it stay after OneDrive's processes stopped; the policies keep OneDrive from starting at all.
- In the Mac `folder-sync` images, the scheduled pause from `take-a-break` still runs. A recapture for publication should capture `take-a-break` last.
- `flow icloud remove` on the Mac timed out after its press although the removal went through. Before this change the run would have found the row by its English label "iCloud,"; whether the row then read "Folder sync" or showed no outcome at all is `open`, and the next Mac run of `flow icloud` should look at the row it leaves.
- The Linux and Windows `flow folder link --clear` and the iPhone link were verified only through the guides' setups.

## Final

- **Status:** `done`
- **Outcome:** 61 of 64 gap screens are captured in English and Polish on their platforms; the three that stay are on the Mac, and each guide names its cause. The three driver faults failed before their fixes and pass after them.
