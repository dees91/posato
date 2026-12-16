# Pause sets

Pause sets replaces Paused items. Its root is a list of every set on this
device; a set's row opens that set's Websites and Apps. The first set shows as
"My set" until renamed. Behavior: `DESIGN.md` "Release 1.3 pause sets" and
`docs/product/pause-sets-decisions.md`.

## Recipes

- `pause-sets-desktop.json` (Mac, after onboarding with the helper and Set
  up this Mac; iCloud is not needed): New set with a website, Make default,
  Rename, a schedule saved off with the default set preselected, the set
  choice in Session setup and `Set: <name>` in Review, Delete with **Move to
  My set and delete**, the limit of ten with **New set** disabled, and the
  list after a relaunch. A schedule saved on can start while the run
  continues; the recipe saves it off for that reason.
- `pause-sets-notice-desktop.json` (Mac, right after `flow icloud link`,
  before any scenario or `flow set` opens Pause sets): the one-time "Update
  Posato on your other devices" notice on the first visit and no notice after
  a relaunch. The first linked visit uses up the notice whatever opened the
  screen. Pause sets decides once per app run, when it first opens, so a
  visit before the link in the same run leaves the notice out: `launch`
  again before the scenario (`observed` 2026-12-08). Run it only when
  iCloud is in scope (`SKILL.md`, "When to link iCloud").
- `pause-sets-device.json` (test iPhone): "Apps on this iPhone" wording, a new
  set with a website, its choice in Session setup and Review, and its deletion.

- `flow set --name <new> --rename-from <old>` renames a set, and
  `--make-default` makes the set named `--name` the default, both through
  the set's menu, `pause_set_menu`. On iOS a row has only the swipe, so
  `--make-default` opens the set and uses its page's menu.
- The menu beside **New set** is `action_more_pause_sets`, with
  `action_export_pause_sets` and `action_import_ellipsis`.
- Duplicate (`TARGETS-012`): a set's menu (on iOS its swipe) offers
  **Duplicate**, which adds "<name> (copy)" with the same websites, window
  rules, and this device's apps; it is disabled at the limit of ten. No flow
  or scenario drives it yet: open `More actions for <name>`, press
  `Duplicate`, and wait for the copy's row. From the set screen's menu the
  copy opens once it is saved.
- Saving and failures: while a set change saves, the list and the set screen
  show "Saving…", the set menus' items are disabled, and a row being deleted
  reads "Deleting…" and takes no taps. A failed change shows its message with
  **Try again** (`pause_sets_try_again`), which repeats the same change; a
  failed load shows **Reload** instead.
- Over the limit: a set beyond ten that arrived by sync or import is listed
  with "This set is over the limit of 10. Delete a set to use it." and
  offers neither Duplicate nor Make default.

- Export and import (`TARGETS-007`, the Mac in a VM, iPhone, Linux, and
  Android; the Simulator and Windows refuse, since the driver does not reach
  the Windows file dialog yet): `flow
  export --code [--out F]` returns the code and keeps the file in the run's
  evidence; `flow import --file F --code C --mode combine|separate|replace
  [--turn-on]` returns the review's line and the result, or `refused` with
  its reason. On a Mac push the file first (`vm push --to name.posato`) and
  pass `/Users/posato/name.posato`; a panel left open by a failed run stays
  open (presses bypass its modality), so close it with `CancelButton` before
  the next run. Proof for a coded file: it opens with the code outside
  Posato too (PBKDF2, HKDF, AES-GCM as in the record). For the refusal,
  start a pause on a set the file lacks with `flow session`, then replace.
  A file sealed with another round count does not open by design.
  Every saved export ends with an **Exported** message (with the code for a
  coded file) closed by OK (`presence_first_close_ok`); a cancelled save
  leaves the export dialog open and a failed one says "The file could not
  be saved. Try again.". After a file is chosen for import, "Opening the
  file…" shows until the review or the code prompt appears; a file that
  cannot be read says "This file could not be read. Choose it again.".

- Website windows (`TARGETS-013`, every target; the session recipe below is
  for the desktop): `flow set --name Work --website window.example --website
  blocked.example --window window.example=30/5` creates the set and sets the rule through the row's
  **Open briefly…** dialog, waiting for the row caption "Opens every 30 min
  for 5 min"; `--window window.example=off` presses **Don't open**. Then
  `flow session --set Work` and `run --scenario
  tools/posato-control/fixtures/scenarios/website-window-session-desktop.json`: Session lists
  `window.example` with "Opens at HH:MM" or "Open until HH:MM" (the row's
  accessible label is "window.example, opens at 10:30") and no row for the
  unruled `blocked.example`. Clearing the rule during the session removes the
  row within a second. The times follow the guest's clock (`vm exec date`).
- The rule sheet on iOS (`DESIGN-008`): on the iPhone **Open briefly…**
  and **Daily limit…** open the system sheet, with the grabber (a button
  labelled "Sheet Grabber") and the same element ids as the dialog on the
  other targets, so `flow set --window` and `--budget` drive it unchanged.
  After `flow set --name Sheet --website budget.example --website
  window.example --window budget.example=60/10 --budget window.example=45`,
  `run --scenario
  tools/posato-control/fixtures/scenarios/website-rule-sheet-ios.json`
  picks another choice in each sheet, pulls the limit sheet down by its
  title with `swipeDown`, cancels the other, and checks that both saved rules
  stayed.
- Daily limits (`TARGETS-015`, every target; the session scenarios are for
  the desktop): `flow set --name Work --website budget.example --website
  blocked.example --budget budget.example=30` sets the limit through the
  row's **Daily limit…** dialog, waiting for the row caption "Up to 30 min a
  day" ("Up to 1 h a day" for 60); `--budget budget.example=off` presses
  **No limit**. A limit replaces an Open briefly rule and the reverse. Then
  `flow session --set Work` and `run --scenario
  tools/posato-control/fixtures/scenarios/daily-limit-session-desktop.json`:
  Session's **Daily limit** section reads "budget.example, 30 minutes left
  today", presses `session_budget_open_5`, and reads "budget.example, open
  until HH:MM, 25 minutes left today". On the Mac,
  `daily-limit-close-desktop.json` then presses **Close now**
  (`session_budget_close`, Mac only) and reads "budget.example, 25 minutes
  left today": a closed window still counts. Other lengths are
  `session_budget_open_10|15`, disabled when longer than what is left; below
  5 minutes the only choice is `session_budget_open_rest` ("Open for the rest
  (3 min)"). Used up reads "budget.example, limit for today used up, renews
  at midnight"; a website another running part keeps blocked reads "...,
  opens only when every running pause allows it" with no choices. A refused
  request shows the Caution notice "Could not open budget.example now. Try
  again in a minute." and spends nothing. Read the minutes with `db query
  --sql "select canonical_domain, local_date, length_minutes, closed from
  local_budget_window"`. Midnight renewal: move the guest clock in a
  workspace of its own, never by waiting.
- Daily limits on the iPhone (`TARGETS-015`): with Screen Time allowed
  (after `launch --fresh` Session offers no Allow button; run
  `choose-app-ios.json`, whose **Choose apps** raises the consent), `flow
  set -t device --name Work --website example.com --website example.org
  --budget example.com=15`, `flow session -t device --set Work --minutes 60`,
  then `run --scenario
  tools/posato-control/fixtures/scenarios/daily-limit-session-ios.json`:
  Session reads "example.com, 15 minutes left today", `session_budget_open_5`
  opens it ("open until HH:MM", "10 minutes left today"). The close is
  registered as a window activity before the window is stored; without Screen
  Time, or with no room under the 20-activity limit, Session shows "Could not
  open example.com now. Try again in a minute." and the minutes stay. Prove
  the close with Posato terminated the way window rules are proved below: a
  scenario with `launch.skip` that starts with `terminate`, then `probeURL`
  steps after `sleepUntil` instants around the close (the press plus the
  length; read the press from the tap step's `startedAtEpochMs`), the
  control on its own instants. A page kept in use, reloaded by `openURL`
  into the same Safari every 10 s, showed the restricted page from the first
  reload at the close on (`observed` 2026-12-12, test iPhone); a reload
  shows "Website Not Allowed" within 4 s.
- Daily limits on Android (`TARGETS-015`): `flow set -t android --name Work
  --website example.com --website example.org --budget example.com=15`,
  `flow session -t android --set Work --minutes 60`, `tap --id
  session_budget_open_5`, then `press --key back` at the top of Session,
  which finishes the activity, so only the guard and VPN services run. The
  saved pause (`run-as app.posato.android cat
  shared_prefs/pause-state.xml`) carries the window as `<close>:1:1`, and
  `dumpsys alarm` lists Posato's `RTC_WAKEUP` at the close. Probe with
  Chrome's DevTools socket as for windows below, but Chrome 149 refuses
  `Target.createBrowserContext` on Android: make each fresh load a new tab
  after pressing **Clear host cache** and **Flush socket pools** in a
  `chrome://net-internals/#dns` tab (`dns-view-clear-cache`,
  `sockets-view-flush-button`) and turning the HTTP cache off. The flush also
  drops a kept page's sockets, so measure a kept page in its own window.
- Daily-limit close notice (Mac and iPhone only; Android, Linux, and Windows
  have no local notices yet): the device that opened the window schedules
  "A website is paused again. N min left today." (Mac; "The limit for today
  is used up." at 0) or "A website is paused again." (iPhone, which cannot
  keep the amount current while suspended) at the window's end, under the
  identifier `app.posato.budget.close.<window id>`. Close now, a window that
  admission ignores, and turning **Pause notifications** off withdraw it.
- Window enforcement on the Mac (hidden window, because quitting Posato ends
  all Mac blocking): start the session, `close-window`, then before the
  boundary run `$PC window-probe -t desktop --vm primary --website
  http://window.example/ --website http://blocked.example/ --boundary 10:30
  --boundary 10:35`. It loads each URL through the guest's system proxy with
  a cache-busting `probe` query at b-90, -60, -45, -30, -15 and -3 s and every
  15 s to b+120 s, on the guest's clock, and reports each probe
  (`paused`/`loaded`, `opensAtPage` for "This site opens at") and each URL's
  bounded transition interval. An `unreachable` probe (no 2xx and no pause
  page, such as the proxy's empty 503 when all its relays are busy) is a
  missing observation, neither a pass nor a fail. A row passes when every probe before the
  opening is `paused`, one is `loaded` by b+60 s, the close is `paused` by
  end+60 s, and the unruled control stays `paused`. Start it a minute before
  b-90 s; it runs about 3.5 minutes per boundary. The page itself: `vm exec
  --script "open -a Safari https://window.example/"`, `vm prompt
  automation-allow` once, then `vm wait-text --text "This site opens at"`.
- Window enforcement on the iPhone: Safari probes are `probeURL` steps
  (`url`, `text`) after `sleepUntil` steps (`atEpochMs` on the device clock)
  in one scenario with `launch.skip` and `continueOnFailure`, so one driver
  launch covers the series; each step reports `observed` (`blocked`, `open`,
  `none`) and `observedAtEpochMs`. Each boundary is its own Device Activity
  named `app.posato.window.<epoch second>`; `monitor -t device` lists them
  after the app's last evaluation. A boundary less than 10 s after that
  evaluation is registered at its fallback, boundary + 20 s, and listed under
  that second. A Safari load that starts within a second
  of a shield change can hang and report `none`, which is a missing
  observation, not a pass: give each `probeURL` a short `timeoutSeconds`
  (8) and `retries: 1`, keep every sample on its own `sleepUntil` instant,
  and probe the unruled control on its own instants away from the boundary
  and the b+20 s fallback (for example b-75, -52, -22, +10, +37, +67,
  +97 s), never right after a window probe at b-3 s. A probe still `none`
  after its retry makes the run insufficient; rerun it. Set the rule with
  `flow set -t device --name Work --window window.example=30/5`, which
  opens the website row's menu and presses **Open briefly…** (verified on
  the test iPhone).
- Window enforcement on Linux, Windows, and Android (`TARGETS-013` phase 4):
  each enforcer follows the plans of the last apply on its own clock, so
  terminate Posato (`terminate -t linux|windows`) after the pause starts and
  the window still opens and closes. The proof is a fresh browser load on
  the target's own clock, started before the boundary: every probe opens a
  new browser context (its own HTTP cache, socket pool, and host cache) and
  loads `http://<site>/?probe=<instant>`; a page titled "Example Domain" is
  open, a failed navigation (`net::ERR_*`) is blocked. On Linux install
  Playwright's Chromium in the clone (`python3 -m venv`, `pip install
  playwright`, `playwright install-deps chromium` with `sudo -n`,
  `playwright install chromium`) and start the script with `setsid nohup`
  from `linux exec`; blocked reads `ERR_CONNECTION_REFUSED`. On Android
  forward Chrome's DevTools socket (`adb forward tcp:9333
  localabstract:chrome_devtools_remote`) and drive it from the host: per
  probe `Target.createBrowserContext`, an `about:blank` target, and
  `Page.navigate`, whose `errorText` names a failed load (blocked reads
  `ERR_BLOCKED_BY_CLIENT`); read the phone's clock with `Runtime.evaluate
  Date.now()`. Pass every boundary instant to the script, the opening and
  the close. Inside `linux exec`, `pkill -f <script>` also matches the shell
  that runs it. On Windows `pip install playwright` in the clone and drive
  the installed Edge (Playwright's `msedge` channel), started with
  `Start-Process python ... -WindowStyle Hidden` from `windows exec` and no
  output redirection, which would hold the exec open; blocked reads
  `ERR_QUIC_PROTOCOL_ERROR` or `ERR_NETWORK_ACCESS_DENIED`. Make each
  probe's context and blank page a few seconds before its instant: a new
  Edge context in the clone can take seconds, which made probes late.
  Command-line probes
  (`getent ahosts` and `curl` on Linux, `curl.exe` on Windows, `ping -c 1
  -W 2` on Android) only support a browser row: they skip the browser's own
  resolver and connection reuse. Linux and Windows evaluate on a
  one-second tick, so a probe right at b can still read the old state.
  Android caches DNS answers by TTL: a blocked answer lives 30 s and an open
  one at most the window's rest (at least 30 s). On Windows choose a ruled
  website and a control that share no address, or the ruled one stays
  blocked by design. On Linux `sudo cat /var/lib/posato/state` shows the
  apply line with its plans field.
- To overlap a scheduled pause with a manual session on one device, start
  the manual session first and add a schedule that starts during it;
  Session offers no new session while a scheduled pause runs.
- On the Galaxy XCover7 the new-set dialog's **Save** and a website row's
  popup menu carry no resource id in the UIAutomator tree, so `flow set`
  stops there; press them by their read bounds with `adb shell input tap`
  and read the row caption back.
- On a Mac clone whose iCloud row is offered, `flow folder link` cannot
  reveal the folder field: type the path into the field under "Or sync
  through a folder instead of iCloud." and press **Use this folder**, then
  `flow folder join` works (see [Folder sync](./folder-sync.md)). A rule added or removed on one Mac reaches a
  running pause on the other through the relay in under a minute.

## Driving notes

- List rows are buttons labelled with their whole text; query them with
  `textContains` and role `button` (`"Work"`, `"My set"`). The sidebar button
  `Pause sets` also contains "Pause set", so query the setup row as
  `textContains "Pause set,"`.
- On the Mac each row and the set screen have `More actions for <name>` with
  Rename, Duplicate (disabled at ten sets, absent on a set over the limit),
  Make default (not on the default or a set over the limit), and Delete,
  which on the default set is disabled with "Make another set the default to
  delete this one.".
  A website row's menu button, on every platform iOS included, is
  `targets_website_menu`, labelled `More actions for <website>`, with Edit
  (`action_edit`), Open briefly… (`targets_open_briefly`, a stopwatch),
  Daily limit… (`targets_daily_limit`), and after a gap Remove
  (`action_remove`), each with a leading icon (`DESIGN-007`); on iOS the
  row's left swipe still shows Remove, Open briefly…, and Daily limit…, and
  opening a menu closes it. `website-row-menu-ios.json` and
  `website-row-menu-desktop.json` (also with `-t android`, `-t linux`, and
  `-t windows`) open each item through the button on a set named `Menu`
  holding `example.com` and `news.example`
  (`flow set --name Menu --website example.com --website news.example`),
  and remove `news.example`. The Open briefly dialog's choices are
  `targets_window_period_30|60|120` and `targets_window_length_5|10|15`, then
  `action_save_short` or `targets_window_clear`; the Daily limit dialog's are
  `targets_budget_15|30|45|60|120`, then `action_save_short` or
  `targets_budget_clear` (**No limit**). The dialog stays open, its
  button busy, until the rule is saved, and shows a failure inside it; a
  row being removed reads "Removing…".
  On iOS a row (`pause_set_row`) slides out Rename, Duplicate (while a new set
  is allowed), and Delete (not on the default) under `swipeLeft`, and the set
  screen's bar keeps `More actions for <name>` with the same items as the
  Mac.
- The set choice is a `Pause set, <current>` button (on iOS a system pop-up
  labelled `Pause set` with the set as its value) whose menu rows read
  `<name>, <n> websites`, the default as `<name>, Default · <n> websites`.
- Delete is refused while a running session or schedule uses the set: the
  Delete dialog says "You can delete this set after the pause ends." with a
  single OK. Separately, while a running pause uses a set, its screen says
  removed items stay paused until that pause ends.
- A run that links iCloud ends with Remove workspace before `vm destroy`.
