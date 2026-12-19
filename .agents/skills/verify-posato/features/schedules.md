# Schedules

A person adds, edits, turns off, skips the next occurrence of, and deletes
named weekday and time schedules on every target (Mac, iPhone, iPad, Linux,
Windows, Android), with each platform's own wording for the device
("computer" on Linux and Windows, "phone" on Android). Plans are stored on the
device and reach the other devices of a linked iCloud workspace. A Mac that
is ready for schedules starts and ends them on its own, with the window
closed, through the standing grant and never with a password dialog.

## Sub-features

- `schedules-manage` adds a schedule, shows its next run, skips the next
  occurrence, edits it, turns it off, and deletes it after a confirmation.
- `schedules-validation` refuses an empty name, no day, equal times, a
  schedule under 15 minutes and an eleventh schedule, with one caption each.
- `schedules-persistence` keeps plans across a relaunch.
- `schedules-readiness` shows Set up this Mac before a Mac's setup is
  verified (no Add schedule there), "Schedules can't start on this Mac yet."
  with **Allow schedules to start on this Mac** on a set-up Mac without that
  consent (no Add schedule there either; Session offers the same action
  beside "Setup required on this Mac"), and a Screen Time card with **Continue**
  (`schedules_screen_time_continue`) on an iPhone that has not allowed it (Add schedule stays available).
- `schedules-sync` shows a plan saved on one linked device on the other
  after an exchange; a plan beyond the shared cap of 10 says it could not
  sync.
- `schedules-break` (`SCHEDULE-007`): a running scheduled pause offers
  **Take a break** beside **End early**; a 5, 10, or 15 minute break
  releases websites and chosen apps and they return at its end with no
  input, or at once on **End break**; one break per occurrence, and none
  while a manual session is active, each with its reason. Both buttons and
  End early show a spinner and ignore presses until the card changes; a
  refused write names itself with **Retry** (`action_retry_break`).
- `schedules-end-early` (`SESSION-012`): End early on a scheduled pause with
  a manual pause running beside it ends the manual pause first, then the
  scheduled one; a refused end keeps "This session could not be ended" while
  that session runs. End early reads "Ending…" with a spinner until the card
  goes; a refused scheduled end says "The scheduled pause could not be
  ended. It keeps running." with **Retry** (`action_retry_end_early`).
- List changes (`action-feedback`): the row switch moves at the press and
  ignores taps until the write returns; Skip next and Delete show
  "Skipping the next pause…" / "Deleting…" on the row with its menu and
  swipe actions disabled. A refused change names the action and schedule
  ("Couldn’t turn off Focus. Try again.") with **Retry**
  (`action_retry_schedule_change`); the switch returns to its stored value.
  Save shows "Saving…" with Cancel and back disabled. A first read that
  fails shows "Schedules could not be loaded." with **Retry**; a refused
  **Clear history** says "Couldn’t clear history. Try again." with **Retry**
  (`action_retry_clear_history`). The Screen Time card's Continue spins while the system
  prompt is open and names a refusal under the card.
- `schedules-history` (`HISTORY-002`): below the list, while at least one
  schedule or one recorded day exists, a **History**
  disclosure (open by default, the collapse remembered) shows a grid of
  weeks: a filled square for a day whose scheduled pauses ran as planned, a
  ring for one ended early, a dot otherwise. **Clear history** asks first.
  The record is local to the device and never syncs.

## How to get to it (user POV)

After onboarding, choose Schedules in the primary navigation. On a Mac
that is not set up, Set up this Mac opens the shared setup with the working
Set up Posato action; Back to schedules then offers Add schedule. On
iPhone, Add schedule is always offered.

## Driving it with posato-control

Tracked recipes, all starting on the Session screen after onboarding:

- `schedules-mac-needs-setup-desktop.json`: a Mac whose setup was deferred
  shows the setup card and no Add schedule.
- `schedules-consent-card-desktop.json`: a set-up Mac without the consent to
  start schedules shows the consent card and no Add schedule; it presses
  **Allow schedules to start on this Mac** and waits for Add schedule.
  `schedules-consent-grant-toggle-desktop.json` turns the grant off and on in
  Session's This Mac row; run it first to reach the card on a clone that
  `vm onboard` left with the consent. Turning the grant back on asks for the
  administrator password: answer it with `$PC vm prompt admin --line
  primary` before the card scenario, or the Mac falls back to **Set up this
  Mac** and the card step times out (`observed` 2026-12-05).
- `schedules-desktop.json` (Mac, after setup) and `schedules-device.json`
  (iPhone or Simulator): add with an empty-name refusal, change the start
  to 10:00, save, skip next, rename and turn off, relaunch, then delete
  with Keep and Delete.

Use `-t desktop --vm primary` on Mac and `-t device` on the test iPhone. To
set up a Mac from Schedules, tap Set up this Mac, then Set up Posato, and
answer the system dialogs as they appear: `vm prompt background` once Login
Items & Extensions shows the helper, `vm prompt admin` for each password
dialog, and `vm prompt picker-bypass` if it asks. Poll `vm text` every few
seconds rather than waiting; This Mac is ready. can take five minutes.

- On the Mac, Linux, Windows, and Android a row is its `<name> schedule`
  switch and an `Actions for <name>` menu with Edit, Skip next (while the
  schedule is on and can skip), and Delete; Delete asks inline "Delete
  <name>? It is deleted on your other devices too." with Delete and Keep.
  On iOS a tap edits and `swipeLeft` reveals Skip next and Delete. The row
  text names the next run, such as "Next: Tue, 11:00 PM" for one later
  today (`observed` 2026-12-08), and a skip adds "Skipped: <day>, <date>".
- The editor's Schedule on row toggles the enabled switch.
- For sync, link a Mac clone and the test iPhone (see [sync](./sync.md)),
  save on one, and wait for the row on the other after its next exchange
  (`flow schedule` on the Mac reached the iPhone's list within seconds,
  `observed` 2026-12-08).

## Automatic starts on a Mac

Start from a set-up Mac (the unified setup records the consent) with
`example.com` in Pause sets.

1. Read the guest clock with `$PC vm exec --line primary --script "date +'%s %z'"`
   and add a schedule that starts two to three minutes later: today's weekday
   selected, the start and end set with the Increase/Decrease wheel buttons,
   at least 15 minutes long. Generate that scenario from the clock instead of
   tracking one; it changes every run.
2. `$PC close-window -t desktop --vm primary`, wait until 20 s after the
   start, then `$PC observe -t desktop --vm primary --website http://example.com/ --expect blocked`
   (outcome `paused`; `https://` answers `unreachable` through the proxy).
   `$PC vm text --line primary --contains assword` must show no dialog
   (Posato's own caption also contains the word).
3. Relaunch catch-up: `terminate`, `observe --expect allowed` after the
   helper lease (about 25 s), `launch`, `observe --expect blocked`.
4. End early from Session asks first and then allows at once. With a
   manual session running beside the scheduled pause (start it first, let
   the schedule begin inside it), End early ends both: `observe --expect
   allowed` and Session offers a new session. If Session leaves the screen
   during that end, the scheduled end is cancelled (a known `SESSION-012`
   limit), so stay on Session.
5. Setup required: turn the grant off in This Mac after saving a schedule;
   when it comes due there is no dialog, `observe --expect allowed`, and
   Session says "Setup required on this Mac".
6. A login launch is a `vm shutdown` and `vm boot`; Posato opens without a
   window, so `launch --adopt` and open the window from the menu
   (`menu --choose "Open Posato"`) before scenario steps.

## Breaks in a running scheduled pause

Start from a set-up device with a default set that holds `example.com` and
one chosen application (Safari on a Mac, Calculator on Linux and Windows).

1. Add a schedule with that set that starts two to three minutes later and
   lasts at least 20 minutes (`flow schedule --name Morning --start HH:MM
   --end HH:MM --set Focus`, times from the guest clock).
2. After the start, `observe --website http://example.com/ --application
   <app> --expect blocked`.
3. `flow break start --minutes 5` (or `run --scenario
   schedule-break-desktop.json`, which also checks **Cancel**); Session reads
   "On a break until HH:MM" and offers **End break**. `observe --expect
   allowed` within a minute.
4. Touch nothing until the break end, then `observe --expect blocked`;
   Session reads "A break was already taken in this scheduled pause." with
   **Take a break** disabled (`schedule-break-end-desktop.json` checks the
   same after **End break**).
5. End break: in a second occurrence, `flow break start`, wait a minute,
   `observe --expect allowed`, `flow break end`, `observe --expect blocked`
   at once.
6. Manual session: start one with `flow session`, let a schedule start
   inside it, then `run --scenario schedule-break-manual-session-desktop.json`
   (reason "Breaks are only for scheduled pauses. End early ends this
   session." and a disabled **Take a break**).

Per target (`observed` 2026-10-31, `SCHEDULE-007`): on a Mac the proof is
`observe --application Safari`; Linux uses `--application
/usr/bin/gnome-calculator`; Windows has no `observe`, so use `windows check
connect --host example.com --expect blocked|allowed` and start Microsoft
Edge (the only program **Choose apps** lists in the golden) with `windows
exec`, then `windows check process --name msedge --expect absent|running`.
Leave the app running across the break end to prove it is ended with no
input. On Windows `flow schedule` takes about four minutes, so start the
schedule six minutes out. On a Mac whose helper runs, the picker's helper
is a second `PosatoMacOSHelper` process; pass its process id to `--process`.

On the test iPhone (`-t device`, `observed` 2026-10-31) the return is the
Device Activity monitor's, so prove it with Posato closed: after `flow break
start`, `run --scenario schedule-break-closed-allowed-ios.json` (it closes
Posato first), `monitor -t device` (the `breakDeadline` and an activity count
of at most 14: ten schedules, the cap, the manual expiry, and the break,
whose deadline alternates between `app.posato.schedule.break` and
`app.posato.schedule.break.alternate`, so both can be listed for a moment), then
from the deadline run `schedule-break-closed-blocked-ios.json` every ten
seconds until it passes and record the delay. An occurrence that starts
during the break: give it a set with only Calculator and the breaking one a
set with only `example.com`, then `schedule-break-started-during-ios.json`.
On Android (the XCover7, `--udid <serial>`) use `observe -t android
--website http://example.org/ --application com.sec.android.app.clockpackage`
with Posato in the background (`press --key home`); an exact alarm wakes it
at the break's end. Safari's first load after a change sometimes shows no
"Website Not Allowed"; the closed scenarios terminate Safari first.

Breaks use real time; there is no shortened clock. A break is one per
occurrence, so each End break or limit check needs a fresh occurrence: a
new schedule, or End early and a schedule that starts later.

## History of scheduled pauses

`flow history` (every target; it reads the English labels) opens Schedules,
opens History if it is collapsed, and reads
each week column's label ("Week of December 1, 2026: ran as planned
Monday; ended early Wednesday"). It returns the recorded days by date.
`--date YYYY-MM-DD --expect kept|ended|none` fails unless that day reads
so. `--clear` presses **Clear history** and **Clear**, then waits for "Days
show here after your scheduled pauses end." The scenario
`history-clear-cancel-desktop.json` checks that **Cancel** keeps the days.

A day takes its shape only once it is over and its scheduled pauses have
ended. The history starts at the device's first check after install or
update, so a day before it stays a dot. A schedule counts only from its
last change of days, times, or on-off on this device. Prove a day in real
time:

1. Add a 15-minute schedule that starts two to three minutes later, with
   times from the guest clock (`flow schedule --name Morning --start HH:MM
   --end HH:MM`).
2. Let it end naturally. Then move the guest clock past midnight: on a
   Mac, `vm clock --line <line> --set YYYY-MM-DDT00:01` (network time off),
   and `vm clock --line <line> --network` when done. On Linux, `linux exec
   --script "sudo -n timedatectl set-ntp false; sudo -n date -s 'YYYY-MM-DD
   00:01'"`. On Windows, `windows exec --script "Stop-Service w32time;
   Set-Service w32time -StartupType Disabled; Set-Date -Date 'YYYY-MM-DD
   00:01'"`. On the test iPhone, `clock -t device --set YYYY-MM-DDT00:01`
   and `clock -t device --network` when done; the schedule need not have
   run in real time, only start after its last change. On Android, use a
   schedule from 23:50 to 00:05 and read after 00:05.
3. Relaunch Posato with the clock still moved and wait a minute, then
   `flow history --date <that day> --expect kept`. Reading 20 seconds after
   the move without a relaunch read the day as `none` on a Mac (`observed`
   2026-12-05); after `launch` and a minute it read `kept`. Read before
   `vm clock --network`.
4. On the Mac or the iPhone, `flow history --clear`, then relaunch and
   read again: no day is recorded and the cleared days are not caught up.
   On the iPhone (`observed` 2026-12-06), a Focus schedule saved at 21:16
   for 21:40 to 21:55, the clock set to 00:01 the next day, and a relaunch
   read the day as `kept` within a minute; `--clear` emptied it and a
   relaunch kept it empty.

History is drawn only while a schedule or a recorded day exists, so after
`schedules-desktop.json` deleted its schedule on a clone with no recorded
day, `flow history` fails with `ELEMENT_NOT_FOUND`, and `--clear` with no
schedule left hides the section before its wait for the empty caption.
Keep a schedule saved while you read or clear History.

The last final date only moves forward, so after the clock goes back to
network time, that clone records no day until real time passes the moved
date. Destroy the clone instead of reusing it. On the iPhone, uninstall Posato (`reset -t device
--yes`) after `clock --network` for the same reason.

## Gotchas

- Scroll to controls before tapping them, especially with the iPhone keyboard
  visible. The name field's Return action clears focus.
- The first saved schedule asks for notification permission once; answer
  it with `vm allow-notifications` on Mac or `optional` springboard taps on
  iPhone so it does not cover later steps.
- On a Mac that is not ready for schedules, Add schedule is hidden; save the
  plans before turning the grant off.
- The iPhone monitor extension needs the test iPhone; the Simulator cannot
  enforce Screen Time.
- To prove what the monitor extension does while Posato stays closed, such
  as a start right after an update installed without opening the app, run
  the Calculator and Safari checks in a scenario with `launch.skip: true`;
  any other scenario starts Posato first. A scenario `terminate` step closes
  a Posato this tool launched.
- `flow schedule` saves every day unless `--days` says otherwise; a
  hand-written scenario must press the run's weekday, because the editor
  proposes weekdays only and a weekend run would never start.
- Add schedules with `flow schedule`; the time wheels drop a tap now and
  then, and the command reads the label and corrects in rounds. A hand-written
  scenario must assert the `Starts HH:MM` label before saving. The editor
  refuses plans shorter than 15 minutes and says so below the fields, often
  below the fold, so a refused plan looks unsaved; `flow schedule` reports
  that reason. The wheels' minutes stop at 00 and 59 instead of wrapping.
- A manual session cannot start while a scheduled pause runs; for an
  overlap, start the session first and let a schedule begin inside it. A
  session shorter than 15 minutes ends only when Posato is open at its end.
