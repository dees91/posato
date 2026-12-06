# Action Feedback Audit

## Scope and provenance

- **Date:** 2026-12-06, at `main` commit `a6a8690a` (Posato 1.7.0).
- **Question** (`user-confirmed`): does every user action in the
  application show that it is running, block a second press while it runs,
  and show a failure with a next step? The maintainer reported presses that
  give no sign that anything happens, naming **Remove workspace**, **Remove
  from this Mac**, and synchronization.
- **Method:** read-only code tracing from each UI trigger through its state
  holder to the slow work, across `shared/` (all features and the design
  system), `desktopApp/`, `androidApp/`, `iosApp/`, and `macosHelper/`.
  98 actions were traced. Findings are `observed` in source unless
  marked `inferred`; no application was run, so on-screen durations are
  `inferred`. A follow-up fix row must confirm each behavior with
  `posato-control` before and after changing it.
- **Not a decision.** Recommended fixes below are proposals; the accepted
  rule, if any, belongs in `DESIGN.md`.

Each action is judged on three properties:

| Property | Meaning |
| --- | --- |
| Progress | A visible in-progress state (spinner, "…ing" label) while slow work runs. |
| Single press | A repeat press during the work is blocked or provably harmless. |
| Failure | A failure is shown in text with a next action, not swallowed or reported as a cancel. |

## Summary

| Area | Actions | OK | Partial | Missing |
| --- | --- | --- | --- | --- |
| Session and scheduled pauses | 14 | 8 | 3 | 3 |
| Schedules | 12 | 5 | 6 | 1 |
| Targets, pause sets, transfer, About | 37 | 12 | 22 | 3 |
| Sync and This Mac helper, onboarding | 19 | 11 | 7 | 1 |
| Platform shells (menus, pickers, Android bridges) | 16 | 7 | 8 | 1 |

The application is mostly safe against double presses: almost every
state holder guards its work by hand (`if (isSaving) return`, `inFlight`,
`busy`). The gap is visibility. State holders already know what is running
(`TargetsSubmissionState.Saving`, `ApplicationMappingMutation`,
`PauseSetsUiState.isSaving`, `EnforcementViewState.busy`), but the UI uses
those flags only to grey out controls. Several flows also discard the result
of the work, so a failure looks the same as success or as nothing.

## Cross-cutting causes

1. **No busy state in the design system.** `PosatoButton`
   (`core/designsystem/PosatoButton.kt:37`) has only `enabled`;
   `PosatoAlertAction` has no `enabled`; `PosatoSwipeAction` cannot be
   disabled at all. `PosatoActivityIndicator` has 12 call sites, all in
   targets loading, transfer dialogs, sync, and session start; pause sets,
   schedules, website editing, onboarding, and About never show one.
2. **No shared action state.** Busy flags have five names (`isSaving`,
   `isLoading`, `busy`, `inFlight`, `Saving`), double-press guards are
   hand-written, there is no debounce, and data-layer `Mutex`es queue a
   repeat instead of rejecting it.
3. **Fire-and-forget results.** `scope.launch { … }` discards `Boolean` or
   result values in scheduled-pause, break, history, and import flows, and
   `rememberCoroutineScope` launches in transfer and About have no error
   handling (an unexpected exception is uncaught, `inferred` crash).
4. **Failure reported as cancel.** iOS file picker, import and share sheet
   (`FilesFolderPicker.swift`), desktop export
   (`DesktopPauseSetFiles.kt:29`), the Android app chooser
   (`LauncherCatalog.kt`), and the macOS login-item switch return the same
   value for failure and cancel, so the shared layer cannot show an error.
5. **`DESIGN.md` has no general rule.** Progress, single-press, and failure
   rules exist for the helper (790-795, 1334-1375), sync (1289-1292,
   1435-1436), updater (427-429), workspace removal (146-155), and back
   navigation (503), but not for pause sets, schedules, website editing, or
   import and export.

## Gaps ranked by user impact

| # | Action | Problem | Evidence |
| --- | --- | --- | --- |
| 1 | **Sync now** (linked workspace) | `syncNow()` only signals the worker and returns, so `running` lasts one frame; a fast exchange goes Completed, Syncing, Completed unseen. No confirmation of the result; failures say only "Sync didn't finish" without a cause. | `AppleSync.kt:239-242`, `SyncBootstrapUiState.kt:61-75`, `AppleSync.kt:352-362` |
| 2 | **End early** (scheduled pause) | No progress, no guard on `action_end_early`, and the `Boolean` from `endScheduled()` is discarded; the pause card stays until the next evaluation. | `SessionScreen.kt:219-227`, `ScheduledPauseView.kt:174` |
| 3 | **Take a break / End break** | `BreakStart` and `end()` results discarded; FAILED and UNAVAILABLE say nothing; End break has no guard; with a manual session running, Take a break silently does nothing. | `ScheduledBreakState.kt:29-36` |
| 4 | **Remove workspace** (iOS, Android) | No spinner (`workspaceRemovalResumes=false`); the screen says "Sync with iCloud is running"; a failure tells the user to choose **Sync now**; success has no confirmation. The Mac path matches `DESIGN.md`. | `WorkspaceRemovalProgress.ios.kt:3`, `AppleSync.kt:251,258`, `AppleWorkspaceRemoval.kt:50,79` |
| 5 | **Remove from this Mac** | The confirmation closes at once; the only sign is the row caption "Removing the background helper…" with no spinner, and the setup screen's section starts collapsed so the caption can be hidden. Results and errors are good. | `MacSetupSection.kt:104,147,271`, `SessionMacSetup.kt:92` |
| 6 | **Sync with iCloud** (first link) | Status stays LOCAL_ONLY until CloudKit bootstrap returns: the open section and onboarding show no progress, only greyed buttons. | `AppleSync.kt:166-170`, `OnboardingSteps.kt:170` |
| 7 | **Rename, Make default, Duplicate** from a set's screen | `PauseSetScreen` never reads `PauseSetsUiState.failure`; a failure is invisible there, Duplicate success is invisible, and a press during a save is dropped silently. | `PauseSetsDestination.kt:98-119`, `PauseSetsViewModel.kt:114,171` |
| 8 | **Import…** | Nothing shows between the picker and the review dialog; an unreadable file returns `null` and the flow ends silently; no repeat guard. | `PauseSetTransferUiState.kt:91-99`, `DesktopPauseSetFiles.kt:59` |
| 9 | **Export file** | A failed save is indistinguishable from a cancel; export without a code closes the dialog with no confirmation. | `PauseSetTransferUiState.kt:82,86` |
| 10 | **Schedule on/off switch** | The switch moves only after the write and re-read; a repeat tap repeats the write; failure is a generic notice with no retry. Skip next and Delete share this pattern. | `ScheduleRow.kt:193-207`, `SchedulesHolder.kt:88-117` |
| 11 | **Save schedule, then Cancel** | Cancel stays enabled while saving; a later failure lands on a closed editor and is never shown. Save has no spinner. | `ScheduleEditor.kt:124-128`, `SchedulesHolder.kt:74-80` |
| 12 | **Clear history** | `store.clear()` result ignored; on failure the old days reappear silently. | `ScheduleHistoryHolder.kt:48-54` |
| 13 | **End session early, then restriction removal** | The dialog closes; the button keeps its label; while restrictions are cleared `busy` is set but never drawn, so "Ended early" can sit over "Restrictions active". **Retry / Resume restrictions** has no spinner, and a repeated failure looks like no reaction. | `SessionTransitionOwner.kt:250-280,472-498`, `SessionOverviewContent.kt:264` |
| 14 | **Delete pause set** | Multi-step write (schedules, set, surviving choices) with no progress; the row stays until the end. | `PauseSetsViewModel.kt:114` and following |
| 15 | **Open briefly: Save / Clear** | The dialog closes before the save; when a save is already running or not allowed, the request is dropped silently. | `WebsiteBrowser.kt:278-285`, `TargetsWindowRules.kt:34` |
| 16 | **Website and app Remove, Clear apps, Enable apps, Choose apps** (desktop scan) | Controls only grey out; no row progress; the app failure notice has no Retry. The Linux and Windows scan (Start Menu depth 6) has no progress, and an empty result shows an empty list. | `WebsiteBrowser.kt:238-255`, `ApplicationBrowser.kt:69-195`, `StartMenuCatalog.kt:40` |
| 17 | **Android picker and prompt bridges** | One stored `CompletableDeferred` per kind: a second request overwrites the first (open-document and grant share one), and after activity recreation the answer is dropped, so the caller can wait forever with its busy flag on (`inferred`). | `MainActivity.kt:28-140` |
| 18 | **Create workspace / Add a device** | Row caption says "Syncing" for code creation; no progress next to the button. | `SyncFolderOptions.kt:107-110,130` |
| 19 | **Linux Allow access** | No "Installing…" text during the password prompt and service install; every install failure reads as "denied". | `LinuxApplicationAccess.kt:13-17` |
| 20 | Smaller silent paths | Allow Screen Time ignores a refusal; Allow schedules (Mac) is ignored while setup is busy; Open System Settings, Share link, and open-at-login failures are swallowed; notifications denied has no Open Settings action; Schedules first-load failure shows a blank screen; menu-bar Resume restrictions only opens the window. | `SchedulesDestination.kt:72-77`, `MacHelperSetupUiState.kt:469-474`, `DesktopMacHelperState.kt:95-99`, `SchedulesHolder.kt:126` |

## Flows that already meet the bar

Use these as reference patterns: **Start this pause** ("Starting…",
single-flight `SessionCommand`, START_FAILED with Retry, back disabled);
**Set up Posato** on the Mac (per-step status and Try again); the transfer
dialogs (`TransferDialog.busy` with `PosatoActivityIndicator` and
`enabled = !busy`); **Check again** for a waiting join; folder **Join**;
**Licenses** (Opening…, Try again); the iOS Screen Time picker
(generation-guarded, every failure reported); Sparkle updates.

## Resolution

`observed` (2026-12-06): the
[action feedback task](../../tasks/executions/action-feedback.md) fixed every
PARTIAL and MISSING finding and verified the result on macOS, Linux, Windows,
Android, and the iOS Simulator. Its verification added these conclusions:

- Compose Desktop on macOS still performs an accessibility press on a
  disabled `clickable`; `PosatoButton` and swipe actions now check
  `enabled` in the press itself.
- A retry that clears restrictions before applying them leaves the
  needs-attention state while it runs; the notice is held on screen so a
  repeated failure stays visible.
- Fast local writes usually finish before `posato-control` can snapshot
  their progress; only slow paths (helper, sync, prompts, pickers) show it
  reliably.
- `open`: on Windows, and likely Linux, a failed Retry in an active session
  reports a failed clear instead of a failed apply; this predates the task.

## Proposed fix direction (superseded by the resolution)

1. Add `busy` to `PosatoButton` (spinner in place of the label at the same
   width, disabled, announced as busy), and `enabled`/`busy` to
   `PosatoAlertAction` and `PosatoSwipeAction`.
2. Add one shared action state (idle, running, failed with a failure enum)
   and a launch-once helper for state holders, replacing the hand-written
   guards; a failed action offers **Try again** that reruns it.
3. Make **Sync now** suspend until the exchange finishes and confirm the
   result; publish a connecting state before the first link; give workspace
   removal its own progress, failure text, and success notice on every
   platform.
4. Stop discarding results in scheduled-pause, break, history, import, and
   export flows, and separate failure from cancel in the platform pickers.
5. Fix the Android result bridges: one pending request per kind, completed
   on activity destruction or moved to an application-scoped holder.
6. Draw the existing busy flags: schedule switches and rows, pause-set rows,
   website and app rows, enforcement clearing and retry.
7. Add a general rule to `DESIGN.md` (Rows, menus, and notices) for
   progress, single press, and failure, once the maintainer accepts it.
8. Extend `posato-control` and the verify-posato feature map so each fixed
   action can assert its in-progress and failure states.
