# Sessions

Session provides a bounded timer from five minutes to 24 hours, backed by
persisted session state. Linked devices exchange session starts and early
ends through iCloud ([sync flow](sync.md)) or a folder workspace between the
Mac, Linux, Windows, and Android ([Folder sync](folder-sync.md)); each
applies its own authorized local selections.
The frozen summary describes the start; reapplication uses the current local
policy. A received timer alone is not enforcement proof: without the
standing grant and automatic starts, Mac adoption requires Resume
restrictions and an administrator confirmation (`MACOS-029`).

## Sub-features

- `session-inactive` shows NO SESSION ACTIVE, Start a session, and compact
  selected-item counts. With no effective items, Choose paused items is primary.
- `session-setup` offers the quick lengths 25 minutes, 45 minutes, 1, 2, 4, and
  8 hours and **Until end of day** (query `textContains: "Until end of day"`;
  its label adds `, ends 00:00` or `, ends 12:00 AM`), Hours and Minutes wheels,
  and a real Ends at preview. Query a length by the label each host exposes:
  the visible `25 min` … `8 h` on the Mac, where **Until end of day** ends the
  same choice group, and the spoken `25 minutes` … `8 hours` on iOS, where the
  segments show `25m` … `8h` and **Until end of day** is its own row. The iOS
  setup no longer fits a phone screen, so reveal Review with `scrollTo` before
  choosing a length: the iOS driver starts its screen swipes outside the
  countdown wheel, but a later scroll would still move the page under a chosen
  value.
- `session-review` shows the real end time, selection summary, current warnings,
  Start this pause, and on the Mac Change duration (iOS goes back with the
  bar instead).
- `session-details` opens read-only website/app lists in an iOS sheet or Mac
  dialog, with category tabs, a website filter, an editing route, and Close list.
- `session-edit-route` opens the corresponding Pause sets category from
  the Session summary or selected-items list.
- `session-active` shows SESSION ACTIVE, remaining time, and End session early.
- `session-early-end` asks Ready to return? with End session and Keep this pause.
- `session-expiry` persists natural expiry and does not revive after restart.
- `session-persist` preserves the active session and its end time across relaunch.
- `session-blocking` pauses a website and an application during a session, as a
  person meets them, and releases both after it ends.
- `session-received` (`SESSION-012`): a pause received from another device
  is enforced without a lasting **Retry** notice, even when a desktop
  database write was refused at first (it is retried after 500 ms).
- `session-helper-expiry` (Linux, Windows, `SESSION-011`): a pause that ended
  while Posato was closed is acknowledged at the next launch; recipes in
  [Linux and Android](./linux-and-android.md) and [Windows](./windows.md).
- `session-mac-setup` (Mac only): Session reads the helper state quietly when it
  appears. A ready Mac shows Start a session. A state other than ready shows a
  persistent setup notice and Finish setup in place of Start; Finish setup opens
  the unified setup preview with the existing This Mac controls expanded (Enable
  on this Mac, Open System Settings, Check again).

## How to get to it (user POV)

- Session is the launch destination and remains reachable through bottom
  navigation on iOS or the Mac sidebar.
- Choose Start a session, adjust duration, Review session, then Start this pause.
- Open a summary disclosure to inspect a long list without editing it.
- Use Add or edit websites or Manage apps in the summary to reach the matching
  Pause sets category in one action. The selected-items list offers the same
  route. Filter list reveals the website-only filter when needed.
- End session early opens its own confirmation surface. Pause sets remains
  editable during an active session.
- Expand iCloud (or **Folder sync** on a folder workspace) to reach sync and
  workspace-removal controls. Expanding the row never starts an exchange.
- On the Mac, expand This Mac below iCloud. Check Mac setup reports the
  helper state; Enable on this Mac registers it; Open System Settings and Check
  again cover background approval. Nothing runs until a button is pressed. Once
  a read has returned a state other than ready, Session names it above the
  session action until the row is expanded.

## Driving it with posato-control

Preconditions:

- Launch through the CLI, require doctor to pass, and begin without an active
  session. Preserve existing data and reserve example.com for the fixture.
- The expiry fixtures require example.com to be present and remove it afterwards.

- **Start:** on iOS `$PC run -t <sim|device> --scenario tools/posato-control/fixtures/scenarios/session-start.json`
  (it queries "No session active" and the spoken "25 minutes"); on the Mac
  `session-start-desktop.json` (see the enforcement bullet). Each adds
  example.com, selects 25 minutes, reviews, and starts. Expect End session early
  and an active screenshot/snapshot. On `sim` enforcement reports unavailable truthfully:
  the session is active and the attention notice is visible. On every target,
  `$PC flow session -t <target> [--set S] [--minutes M | --until-end-of-day]
  [--end-early-after S]` starts a pause with what the set already holds, and
  optionally ends it early after S seconds. `--minutes` takes 5 to 59 or a
  quick length of 60, 120, 240, or 480.
- **Start without confirmation (desktop, unattended):**
  `$PC run -t desktop --scenario tools/posato-control/fixtures/scenarios/session-start-action-required-desktop.json`.
  Requires a Mac with the helper enabled (otherwise Session shows Finish setup in place
  of Start). Use it when nobody confirms the administrator
  prompt: Start leaves the session active with the Retry notice, the run asserts it, ends
  early through the nothing-restricted confirmation, asserts Retry is gone after the clean
  end, and removes example.com. The Retry wait allows up to 240 seconds for the helper
  deadline path. The nothing-restricted step matches by `textContains` because the
  accepted copy continues with a second sentence. A confirmed prompt instead lands in
  the enforcement path below (active claim, no Retry): `QUALITY-005` proved both on
  2026-09-08 — confirmed runs show `authd` authentication seconds after the prompt,
  while the unconfirmed run reaches Retry with no authentication at all.
- **Start with enforcement (desktop in a Tart VM, unattended):** run session-start-desktop.json
  with `--vm primary` in the background and `$PC vm prompt admin --line primary` beside it;
  the prompt appears about ten seconds after Start. The same pairing runs
  session-expiry-desktop.json.
- **Relaunch during a session (iPhone):** with `example.com` and Calculator
  saved and Screen Time allowed, run `session-relaunch-ios.json` on the test
  iPhone in every task that touches iOS sessions or enforcement. It starts a
  25-minute session, relaunches three times (at once, after 5 s, and with a
  2-minute window for Device Activity callbacks), observes both restrictions
  again, and ends early. One relaunch is not enough: the defect it guards
  against (`IOS-006`) ended the session on some relaunches only. It must
  pass. Safari can occasionally hang on a black page while loading
  `example.com`; confirm with `observe-blocking-ios.json` in the same session
  before treating a `site-blocked-after` timeout as a regression. The
  device-only XCTest
  `SuspendedExpiryDeviceTests/testRelaunchSequenceInsideARunningWindowKeepsRestrictionsUntilTheRealEnd`
  (about 6 minutes, no session active) proves the extension guard directly.
- **Observe blocking (both targets):** with `example.com` and one application paused, on the
  desktop run `$PC observe -t desktop --vm primary --website http://example.com/ --application
  Safari --expect blocked` during the session and `--expect allowed` after it: the request
  through the system proxy returns the pause page (`outcome: paused`) and Safari is ended at
  launch, then the real page loads and Safari keeps running. On the test iPhone run
  `observe-blocking-ios.json` during the session and `observe-unblocked-ios.json` after it:
  SpringBoard shows "You cannot use Calculator because it is restricted." and Safari shows
  "Website Not Allowed", then Calculator's keypad and the example.com page (its heading "Example Domain", which stayed when its body text changed) appear. Each
  fixture fails in the opposite state, so a pass is not a timing accident.
  `observe-unblocked-ios.json` ends Safari first (`terminateApp`): after a
  website pause ends, the first page an already running Safari opens hangs on
  a black page (`IOS-007`, an accepted iOS limit), so never drop that step.
- **Pause page in a browser (Mac):** `observe` proves the proxy outcome, not
  what a person sees. During a session with `example.com` paused, open it in
  each browser with `$PC vm exec --line primary --script "open -a Safari https://example.com/"`
  (then `open -a 'Google Chrome' …`; Chrome is in the primary golden VM),
  answer the first Automation consent with `$PC vm prompt automation-allow --line primary`,
  and wait for `$PC vm wait-text --line primary --text "This site is"` (the
  page reads "This site is paused until HH:MM" over two lines).
  Capture `vm screenshot` as evidence. Denying consent keeps blocking without
  the page and without a second request.
- **Duration:** In setup use `$PC tap -t <target> --text "Increase Hours" --role button`
  and the corresponding Decrease Hours / Increase Minutes / Decrease Minutes
  buttons. Read the changed values and Ends at preview. At 24 hours minutes are
  zero; at zero hours minutes cannot drop below five.
- **Details:** Tap the website or application count, inspect Selected items,
  switch category using `--text-contains Websites` or Apps with role button,
  then `$PC tap -t <target> --text "Close list" --role button`.
  List rows have no inline edit or remove action.
- **Edit route:** From Session, `$PC tap -t <target> --text "Add or edit websites" --role button`.
  A snapshot shows the Pause sets heading and Add websites field. Return to
  Session, then `$PC tap -t <target> --text "Manage apps" --role button`;
  the Pause sets Apps tab and its Choose apps action are visible. Repeat each
  route from the matching category inside Selected items.
- **Filter:** Open the website count, tap Filter list, then `$PC type -t <target> --role textField --input absent.example --clear`.
  A snapshot shows Filters this list only, the filtered count, and No websites
  match this filter. Clear the field and confirm the original list returns.
- **Unfinished edit:** Start editing a saved website without submitting, return
  to Session, then use Add or edit websites. Pause sets shows Add websites and
  Resume website edit. Add a different website, resume, and verify the original
  unsaved Website domain text remains. Other website row actions stay disabled
  until the edit is resumed and finished or canceled.
- **Persist and end early:** `$PC run -t <target> --scenario tools/posato-control/fixtures/scenarios/session-early-end.json`.
  It really relaunches first, verifies the active state, and confirms End session.
  On Mac/Simulator, `db query --sql "select ended_early from local_session"`
  changes from 0 to 1; local_session_expiry remains empty.
- **Expire:** Run session-expiry.json (or session-expiry-desktop.json) with
  `$PC run -t <target> --scenario <path>`. It sets five minutes (on the Mac
  25 min and twenty Decrease Minutes presses, on iOS `adjustWheels` with
  `["0","5"]`), starts, and waits up to 400 seconds for NO SESSION ACTIVE.
  Read `db query --sql "select count(*) from local_session_expiry"`; expect 1.
  Relaunch and confirm the expired state remains.
- **Empty selection:** Without effective items, Choose paused items routes to
  the editor. If items disappear while reviewing, **Add websites or apps**
  takes the place of Start this pause, with the real action-required notice.
- **Mac setup (desktop, the deferred-onboarding route):** back up and
  `reset -t desktop`, launch, and drive the first-install flow to the permission
  step with the `first-install-skip.json` steps (Not now on the permission
  step), then finish to Session. `pgrep -f PosatoMacOSHelper` is empty; switch
  to Pause sets and back to Session and it stays empty. `$PC snapshot -t
  desktop --format text` shows the This Mac row. Expand it with `$PC tap -t desktop --text-contains
  "This Mac," --role button`; `pgrep` stays empty and Check Mac setup is now
  visible. `$PC tap -t desktop --text
  "Check Mac setup" --role button`; `$PC wait -t desktop --for exists --text
  "This Mac, Background helper enabled" --role button --timeout-seconds 130`; screenshot and snapshot.
  `pgrep` is now non-empty, which is the on-demand evidence. No readiness notice
  appears above the session action while the helper is ready, and the row starts
  collapsed after every relaunch. Press the quiet
  `Check again` once and expect the same state. Capture the secondary setup
  action and scroll to include Check again in the result screenshot. With
  VoiceOver enabled, check that progress and the returned result are announced
  on both presses, including the unchanged enabled result. An accessibility
  snapshot alone does not prove spoken delivery. Restore the database afterwards.
- **Restore:** End any session this run started and remove example.com if the
  expiry fixture did not already remove it. Preserve the user's other rows.

## Helper operation bound (desktop, `MACOS-030`)

A pause polls the helper every 15 seconds and the helper process lives as
long as Posato, so the 256 operations ADR 0004 allows one connection are
used up after about an hour of a pause, or a few days of schedules. Waiting
for that takes too long; `MacOsHelperOperationBoundHarnessTest` sends the
same operations in seconds. It runs in the guest against a helper whose
Posato is onboarded with the standing grant on, while Posato itself is not
running there:

```shell
./gradlew :desktopApp:helperHarnessJar
cc -Wall -Werror -o build/verification/helper-harness/helper-parent desktopApp/src/test/c/helper-parent.c
codesign --force --sign "<development identity>" --identifier app.posato.macos build/verification/helper-harness/helper-parent
$PC vm push --line primary --from desktopApp/build/helper-harness/posato-helper-harness.jar --to helper-harness/posato-helper-harness.jar
$PC vm push --line primary --from build/verification/helper-harness/helper-parent --to helper-harness/helper-parent --executable
$PC vm exec --line primary --script 'osascript -e "quit app \"Posato\""; cd ~/helper-harness && mkdir -p evidence && \
  POSATO_HELPER_BOUND_VM=1 POSATO_HELPER_PATH="<Posato.app>/Contents/Helpers/PosatoMacOSHelper.app/Contents/MacOS/PosatoMacOSHelper" \
  POSATO_HELPER_PARENT=$HOME/helper-harness/helper-parent POSATO_HELPER_EVIDENCE=$HOME/helper-harness/evidence \
  "/Volumes/My Shared Files/jdk/Contents/Home/bin/java" -cp posato-helper-harness.jar \
  org.junit.runner.JUnitCore app.posato.desktop.macos.MacOsHelperOperationBoundHarnessTest; cat evidence/run.md'
```

The development identity is `posato.macos.signingIdentity` in
`local.properties`; the helper accepts a parent of the same team, so this
also drives a notarized release in `/Applications`. Copy `evidence/run.md`
into the host run directory. On 1.5.0 it fails at the 253rd Status (the
257th operation); a passing run ends with `passed` and the proxy cleared.

## Applying again by itself (desktop, `MACOS-029`)

With **Start sessions without the password** on and automatic starts agreed
(a fresh `vm onboard` does both), a running pause whose restrictions are lost
applies again by itself under the scheduled-start gate:

- `vm kill --process helper` during a pause: within about one poll (15 s) a
  new helper applies, Session keeps or returns to **Restrictions active**,
  and `observe --expect blocked` passes; "Applying restrictions again…" may
  show for a second or two.
- Ending Posato (`vm exec --script 'pkill -x Posato'`) and `launch` again:
  the pause found at launch applies by itself.
- `vm network --state off` during a pause makes every attempt fail: the
  caption shows for about 45 s, then "Restrictions need attention" with
  **Retry**. Turn the network on afterwards.
- With the switch off, the notice appears at once and **Retry** asks for the
  administrator; turning the switch off also withdraws the automatic-start
  consent, so a later run needs a fresh clone.
- One pause gets at most three recoveries in ten minutes in one app run; a
  fourth loss shows the notice at once. Start a new pause between checks.
- A Tart guest cannot sleep (`pmset sleepnow` returns `0xe00002e2`); a wake
  reaches the same recovery through the poll.

## Daemon stall (desktop, `MACOS-031`)

On a busy Mac the proxy daemon can answer seconds late. The helper must keep
a pause's restrictions through that, and the daemon must not exit while a new
helper connects. `MacOsHelperDaemonStallHarnessTest` proves the first in
about 50 s against the real helper. Prepare the guest as for the operation
bound above (onboarded, standing grant on, Posato quit, jar and signed
parent pushed), then start the harness in the background and stall the
daemon twice from the host; one 8 s stall misses a 5 s renewal period when it
starts late in it, and two 4.5 s apart cover every phase:

```shell
$PC vm exec --line primary --script 'cd ~/helper-harness && rm -rf evidence && mkdir -p evidence && \
  POSATO_HELPER_STALL_VM=1 POSATO_HELPER_PATH="<Posato.app>/Contents/Helpers/PosatoMacOSHelper.app/Contents/MacOS/PosatoMacOSHelper" \
  POSATO_HELPER_PARENT=$HOME/helper-harness/helper-parent POSATO_HELPER_EVIDENCE=$HOME/helper-harness/evidence \
  nohup "/Volumes/My Shared Files/jdk/Contents/Home/bin/java" -cp posato-helper-harness.jar \
  org.junit.runner.JUnitCore app.posato.desktop.macos.MacOsHelperDaemonStallHarnessTest > evidence/junit.txt 2>&1 &'
# wait until evidence/run.md says "applied"
$PC vm stall --line primary --process daemon --seconds 8; sleep 4.5
$PC vm stall --line primary --process daemon --seconds 8
$PC vm exec --line primary --script 'touch ~/helper-harness/evidence/stall-done'
# about 30 s later: cat evidence/run.md evidence/junit.txt
```

Before the fix the first stall ends the helper, the daemon restores the
proxy and exits, so the second `vm stall` finds no daemon and the harness
reads `phase=Idle`; a passing run ends with `passed`. In the application, a
pause stalled the same way keeps **Restrictions active** and `observe
--expect blocked`; a stall longer than the 15 s lease (`--seconds 25`) shows
"Restrictions need attention" with the proxy off.

## Menu bar presence (desktop, `MACOS-013`)

Posato for Mac stays resident after its window closes (ADR 0009). With the
window closed, `launch` and `launch --adopt` still track the process; they
wait up to 30 seconds for a window and continue without one.

- **Read and drive the menu:** `$PC menu -t desktop --vm primary` lists the
  state line and actions; `--choose "Start a session…"`, `"End session
  early…"`, `"Resume restrictions…"`, `"Open Posato"`, and `"Quit Posato"`
  press them. `--open` proves the accessibility press opens the menu; read it
  with `vm text` and close it with `vm press escape`. **Resume
  restrictions…** only opens Session, since the menu never raises an
  administrator prompt; press the notice's **Resume restrictions** there.
  **Start a session…** while a session already runs
  shows "A session is already running, so a new one can’t start now."
- **Progress and repeated failure:** while End early clears restrictions the
  status line reads "Removing restrictions…" instead of "Restrictions
  active."; the overview button reads "Ending…". A Retry or Resume that
  fails again adds "Tried again. It still didn’t work." (then "Tried again
  *n* times") under the notice.
- **Hide the window:** `$PC close-window -t desktop --vm primary`, then
  `lsappinfo info -only ApplicationType -app app.posato.macos` in the guest
  reads `UIElement`. `observe --expect blocked` keeps passing during an
  enforced session.
- **Alerts:** the first-close notice and the Quit confirmation are native
  alerts. Read them with `vm text`; `vm press return` chooses the default
  button (OK, Keep Posato open). OCR does not read white text on the blue
  default button. The first-close marker is
  `~/Library/Application Support/Posato/presence-first-close`; delete it in
  the guest to see the notice again.
- **Restart and login launch:** in the guest,
  `osascript -e 'tell application "loginwindow" to «event aevtrrst»'` restarts
  through loginwindow about a minute later, and the guest logs in again on its
  own. `defaults write com.apple.loginwindow TALLogoutSavesState -bool false`
  first keeps macOS from reopening windows. `vm shutdown` bypasses loginwindow
  and proves nothing about logout. A Tart guest cannot sleep: `pmset
  sleepnow` fails with `0xe00002e2`.
- **Login items:** open
  `x-apple.systempreferences:com.apple.LoginItems-Settings.extension` in the
  guest and read the Open at Login and App Background Activity lists with `vm
  text`.

## Gotchas

- Give `observe --website` an `http://` URL: an `https://` request answers
  `unreachable` through the proxy, whatever the session state.
- Starting on the Mac raises the administrator prompt for the helper Apply; `vm prompt
  admin` confirms it, otherwise expect the action-required state with Retry. With
  **Start sessions without the password** on in This Mac (`MACOS-014`), start and
  Resume apply with no prompt; turning the switch on raises one prompt with Posato's
  own sentence, which `vm prompt admin` answers. A launch with a Java option variable
  (`launch --env JAVA_TOOL_OPTIONS=...`) falls back to the prompt.
- This Mac options sit below the window edge: `vm scroll --text "Selected items"`
  moves the Compose view where `scrollTo` cannot.
- Pause notifications (`NOTIFY-001`): the first local start asks for notification
  permission. On a Mac guest, answer the banner with `$PC vm allow-notifications`; on the
  Simulator, tap Allow with a `springboard` scope. **Pause over** arrives at the planned end.
  Build dev-signed: a worktree without `local.properties` builds ad hoc, and This Mac then
  reads unavailable.
- Removing the network service that holds the proxy settings during a session leaves a
  false "Restrictions active" and a stale record (`MACOS-020`); do not use that path as a
  cleanup step.
- The active summary shows the frozen start set; reapplication uses the current
  local policy. Relaunching the Mac app during a session applies it again by itself when
  the switch is on and automatic starts are agreed; otherwise it needs Resume restrictions.
- There is no minutes text field. Read the displayed duration and review deadline
  before starting; repeated driver decrease taps are not proof of the final value.
  The attended SYNC-012 run requested twenty decreases after 25 min but persisted
  ten minutes. Use the observed deadline for expiry checks, without changing time
  or database state.
- Set scenario `launch.terminateExisting` explicitly to `false` when continuing a
  session on the same host instance; omitting it selects the restart default.
  After setup or confirmation recreates Session, expand iCloud before its actions.
- The active/review summary stays compact with hundreds of rows. Open Selected
  items to inspect a particular domain; it is not inline on the main screen.
- Actual load/authorization failures remain visible. A saved native selection
  without group metadata is not an effective application target.
- Expiry needs a real five-minute wait; do not alter the database. A check
  that needs longer moves the clock instead (the skill's "Waits and time").
- End early on a scheduled pause with a manual pause beside it ends both,
  manual first; see [Schedules](./schedules.md), "Automatic starts on a
  Mac", step 4.
- The Mac proxy relays at most 512 connections at once and answers a further
  allowed request with an empty 503 (`MACOS-032`); `observe` and
  `window-probe` read that as `unreachable`. To check the limit, start a
  pause and run `$PC proxy-capacity -t desktop --vm primary [--tunnels N]`:
  it holds N `CONNECT` tunnels (default 600) to an allowed host and reports
  `established`, `unavailable` (503), `statusWhileFull`, and
  `statusAfterRelease` (`observed` 2026-12-05 in two runs with the pause on
  `example.com`: 509 and 511 established, the rest of the 600 answered 503,
  503 while full, 200 after half closed, and `example.com` still paused;
  other guest applications held the remaining relays, `inferred`).
- A change during a running Mac pause must not turn the system proxy off
  (`MACOS-025`). Start a pause, run `$PC proxy-gap -t desktop --vm primary
  --website http://example.com/ --seconds 100 --expect no-gap` in the
  background, change the pause's set with `flow set` after about 15 s, and
  then `observe` the added website `--expect blocked`. `--expect gap` on a
  build before 1.9 shows the old clear and apply (`observed` 2026-12-10:
  two readings off and one load before, none after).
- Restart returns to Session, so re-enter Pause sets before website cleanup.
  A fresh database shows the first-install flow instead; run
  `first-install-skip.json` first (see [First install](./onboarding.md)).
- iCloud and This Mac start collapsed whenever Session is recreated. Expand
  the relevant row after returning from Pause sets or relaunching. If an
  expanded action is offscreen, use scenario `scrollTo` before tapping it;
  `find` and `wait` do not scroll.
- An ad-hoc package (`$PC build -t desktop --signing-identity -`) cannot
  reach the signed daemon, so Check reports the unavailable state on it. That is
  the one non-ready branch reproducible without touching system registration,
  and it also shows the repeated-result sentence and the collapsed-row notice.
  Rebuild with `$PC build -t desktop` before claiming anything about the ready
  path.
- Only the enabled branch of This Mac is reachable on a Mac whose helper is
  already approved; not enabled, approval required, unavailable, uncertain,
  recovery required, and the lost-connection retry stay unit-only unless they
  occur naturally. Each helper request has a 120-second deadline; the caption
  reads Checking Mac setup… meanwhile. After a lost helper reply, Check again
  reconciles that original request instead of issuing Status. Registered but
  unlaunchable is recovery required, not Ready. In-app Check again does not
  unregister it. After a Background Items database reset, Check reports not
  enabled and offers Enable on this Mac alone; it is not the unavailable
  Check-again-only path. An Enable whose registration attempt fails and leaves
  the service unregistered reports that setup could not be completed, not not
  enabled. The second time the same result comes back in a state whose action
  cannot change it — could not be checked or enabled, or registered but cannot
  start — the options add one sentence offering a restart of the Mac; an
  unfinished request does not get that sentence, and restarting Posato is still
  not the recovery path. The notice above the session action appears only after a
  real read, and disappears while the row is expanded, a call is running, or a
  session is actively enforcing.
  Login Items or leftover-bundle removal needs maintainer approval before any
  out-of-band change.
