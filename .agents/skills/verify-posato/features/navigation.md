# Back navigation

Every destination keeps its own stack: Session (overview, length setup,
review, This Mac setup, and the early-end questions, which iOS shows as
alerts; on iOS also the selected items), Pause sets (list, a set, its
editors), Schedules (list, editor, setup), and About with its licenses. Back
leaves the top screen the way its explicit Back action does, so an editor
discards its draft and an early-end question is cancelled without asking.
Back on a stack's first screen changes nothing, except on Android (see
[Linux and Android](./linux-and-android.md), Gotchas).

## Sub-features

- `back-explicit` presses a screen's own Back action, such as **Back to pause
  sets**.
- `back-mac-keys` goes back with Command-[ and with Escape on the Mac;
  Command-[ and the swipe are Mac only. Escape also goes back on Linux and
  Windows (`observed` 2026-12-05 on Windows in six of six runs, also with
  another window in front, which `press` brings Posato before; an earlier
  pass the same day saw an open set stay open and could not be reproduced).
- `back-mac-swipe` goes back with the trackpad's two-finger swipe between
  pages, and stays put when the swipe is released early.
- `back-ios-swipe` goes back with the edge swipe on iPhone and iPad.
- `back-blocked` ignores back while a start, end, save, or system approval or
  password prompt is in progress, Session's start and end included.

## How to get to it (user POV)

- Mac: Command-[, Escape, or a two-finger swipe right over the main window.
  Escape in a text or search field first leaves the field; the next Escape
  goes back. Linux and Windows: Escape, the same way (see the recipe).
- Android: the system Back key or gesture.
- iPhone and iPad: a drag from the leading screen edge most of the way across.
- Both: the Back action at the top of every nested screen.

## Driving it with posato-control

Preconditions:

- Open a nested screen first (a set, the schedule editor, or a license) and
  assert it with `wait` before each back action, so the run proves a change.

- **Mac keys:** `$PC press -t desktop --vm <line> --key escape`, then
  `wait` for the screen below; `press` brings Posato's window forward first.
  The element command `press --key` has no `[` key, so send the chord with
  `$PC vm press cmd-[ --line <line>`, which goes to whatever window is in
  front: run it after a `press` or `type` has brought Posato forward, never
  right after taps alone (`observed` 2026-12-05: after a scenario and taps,
  Command-[, Escape, and the swipe all left the set open; after a `press`
  they went back).
- **Linux and Windows Escape:** `$PC press -t linux|windows --key escape`,
  then `wait` for the screen below (`observed` 2026-12-05 on both: an open
  set went back to the list). With the website field focused, the first
  Escape only leaves the field (its `focused` reads false) and a second one
  goes back, as on the Mac (`observed` on Windows).
- **Android:** `$PC press -t android --key back`; see the Android back gotcha
  in [Linux and Android](./linux-and-android.md).
- **Mac swipe:** `$PC swipe-back -t desktop --vm <line>` completes the swipe;
  `--cancel` releases it below the threshold and the screen stays.
- **iOS swipe:** a scenario step `{"name":"back","action":"swipeBack"}`
  followed by a `waitFor` on the screen below; run it on the Simulator and on
  the test iPhone (`-t device`).
- **Blocked back:** start a save or a session and send back while its
  progress shows; the screen must not change.

## Gotchas

- Quit System Settings before `vm press`; left in front after a prompt, it
  takes Command-[ for itself. Do not script System Events with `osascript`
  through `vm exec` to check what is in front: the guest asks whether
  tart-guest-agent may control it, a dialog `vm prompt` does not know
  (`vm click --text "Don't Allow" --exact` closes it).
- The Mac swipe works only in the main window without a sheet or modal.
- Synthetic swipes report the whole movement at their start, so they prove
  completion and cancellation, not the gesture's progress animation.
