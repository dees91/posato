---
name: verify-posato
description: "Drive the real Posato macOS desktop app, iOS app (Simulator or connected iPhone), Linux app (Tart Ubuntu clone), Windows app (Tart Windows clone), and Android app (phone or own emulator) through the posato-control CLI to prove a change works: launch, doctor, batch-add, edit, and remove websites, choose device-local applications, start, end early, and expire a manual session, capture screenshots, accessibility snapshots, and database evidence, then clean up. Use after changing shared/, desktopApp/, iosApp/, androidApp/, linuxHelper/, macosHelper/, windowsHelper/, or tools/posato-control/, or whenever asked to verify Posato behavior on a real target."
---

# Verify Posato

Posato is a Kotlin Multiplatform app with three destinations on five hosts:
Compose Desktop apps for macOS, Linux, and Windows, a Compose iOS app, and an Android
app. The destinations are `Session` (the screen shown
after every launch), `Pause sets` (a list of sets, each with its own websites
and this device's apps), and `Schedules`.
iPhone and iPad portrait use bottom navigation; macOS and iPad landscape use a
sidebar, with the buttons `Session`, `Pause sets` and `Schedules`; the choice is not
remembered across a relaunch.
The nested `Websites` / `Apps` tabs include counts in their accessibility labels.
The native prototype is a frozen reference, not the application under test. There is no web UI, no HTTP API, and no debug menu. The only
scripted way to drive either app is
the repository's own CLI, `posato-control` (`tools/posato-control/README.md`),
which builds, launches, inspects, drives, and resets six targets:
`desktop` (the Mac, in a Tart VM), `simulator` (alias `sim`), `device` (a
connected iPhone), `android`, `linux`, and `windows`.
Every command prints one JSON envelope: `ok`, `result`, `artifacts`, `error`
(`code`, `message`, `hint`), with exit codes 0 ok, 1 command or driver
failed, 2 usage, 3 precondition or refused, 4 element or expectation, 5 build
or install, 6 unsupported.

Read [`features/README.md`](features/README.md) before driving; it is the
maintained map of user-facing features and the recipes that prove them.

## Unattended by default

Verification is unattended and it is not optional (`AGENTS.md`, Application
verification): never ask the maintainer to click, type, or approve anything.
**The desktop application never runs on the host Mac**: no launch, install,
reset, uninstall, or replacement of the maintainer's own Posato. Build on the
host, run in a Tart VM; the driver refuses every desktop command without
`--vm` except `build`, `doctor`, and `artifacts`, and in every recipe below
`-t desktop` means `-t desktop --vm primary` (or `peer`). An attended iOS step
needs an extraordinary reason named in the execution record or pull request
first, such as an iOS version the test iPhone does not run. When the
environment below is missing a piece, report the failing command as a
blocker; when a dialog or flow cannot be driven yet, extend `posato-control`.
Device registrations for new Macs, iPhones, and golden VMs, certificates, and
development profiles come from `tools/posato-provisioning`
([`docs/development/apple-provisioning.md`](../../../docs/development/apple-provisioning.md)),
never from the Apple Developer portal. With the one-time setup in
[`docs/development/unattended-verification.md`](../../../docs/development/unattended-verification.md):

- **macOS in Tart VMs.** `$PC build -t desktop`, then
  `$PC vm create --line primary` (and `--line peer` only for a check between
  two Macs that is not iCloud, such as folder sync; or
  `--line legacy` for the previous macOS major version when a brief asks for
  it and its golden VM exists, or `--line ventura`
  for the x86-64 build under Rosetta on macOS 13, which has no Apple Account).
  Every desktop command takes `--vm primary|peer|legacy|ventura` and runs inside the guest;
  evidence lands in `<run>/guest/` of the host run directory. System dialogs
  are answered with `$PC vm prompt <kind> --line <line>`:
  `admin` (SecurityAgent at session start and Resume restrictions),
  `background` (helper approval in Login Items), `toggle --row <text>` (privacy
  panes; both leave a switch that is already on alone), `picker-bypass`
  (macOS 26 after screen captures), `gatekeeper`, `icloud-later`,
  `account-password`, `mac-password`, and `device-passcode` (iCloud recovery). `$PC vm dialogs --line <line>` names each open system dialog
  by its owning process; check it before answering `admin`, because a
  Background Items notice also says "allow this". Read an unexpected dialog's
  text with `$PC vm text --line <line>` and
  wait for one with `vm wait-text --text <text>`; take a `vm screenshot` only
  as evidence or when the layout matters. Run the prompt right after the step
  that raises it; a scenario
  that waits on the confirmed state can run in the background while the
  prompt command answers. Finish with `$PC vm destroy --line <line>`; a
  broken guest is deleted, never repaired. A run that linked iCloud presses
  **Remove workspace** first. `vm destroy` refuses a running guest whose
  database shows a linked workspace (`WORKSPACE_LINKED`, exit 3); it cannot
  check a stopped guest or an unreadable database, so the rule is yours to
  keep. `--keep-workspace` is only for a guest whose app cannot run or whose
  workspace is a protected fixture: `flow icloud remove` refuses an Apple
  Account listed in the machine-wide protected fixtures file unless
  `--destroy-fixture` is passed, so never pass it unless the task owns the
  fixture (driver README, "Protected fixtures").
- **Notarized candidates.** Update and release checks install a Developer ID
  DMG in a fresh clone with `$PC vm install --line <line> --dmg <file>`
  instead of using the development package; it installs by Finder drag and
  drop, answers Gatekeeper, and leaves only the candidate registered. After an
  update relaunches the app, `$PC launch -t desktop --vm <line> --adopt`
  tracks it. A release build asks "Check for updates automatically?" in a
  modal alert after setup and on the first open of a replaced install; answer
  it with `$PC update-consent -t desktop --vm <line> --answer allow|deny`
  before any other tap. `vm create` resumes a paused iCloud Keychain in its
  own clone, but a later clone can pause it again: run `vm icloud --resume`
  on every clone once all have booted. The in-app update recipe is
  `features/updates.md`; see also the driver README, "Notarized candidates".
- **Linux in a Tart Ubuntu clone.** `$PC linux create`, then the shared
  commands and flows with `-t linux` (`build`, `install`, `launch`, `flow
  onboard`, `snapshot`, `tap`, `run`, `observe`); the tree is Posato's own
  accessibility tree on AT-SPI. The guest's polkit rule approves the service
  installation. Never run it together with a macOS clone. Finish with `$PC
  linux destroy`. Recipes: [Linux and Android](./features/linux-and-android.md).
- **Windows in a Tart Windows clone.** `$PC windows create` (the Tart fork
  in `posato.vm.windowsTart`), then the shared commands and flows with `-t
  windows` (`build`, `install [--package <file>.msi]`, `launch`, `flow
  onboard`, `flow session`, `snapshot`, `tap`, `type`, `run`,
  `screenshot`); the tree is Posato's Compose tree on the Java Access
  Bridge. Guest facts come from `$PC windows check
  connect|process|service|filters|run-value|pipe`, and `--as-other-user`
  plays a second, standard local user. Finish with `$PC windows destroy`.
  Recipes: [Windows](./features/windows.md).
- **Android on a phone or Posato's own emulator.** `-t android` with
  `--udid <adb serial>` or `posato.android.serial`; another person's emulator
  is never used. `install -t android` gives every grant, so no step is
  attended; `--grants settings` with `flow onboard -t android` meets the VPN
  and notification requests as a person does. A phone's screen lock
  after a reboot is the one step that needs a person.
- **Folder sync between any of them.** Each device keeps its own folder and
  `$PC relay` copies between them; see
  [Folder sync](./features/folder-sync.md).
- **The test iPhone.** `-t device --udid <test iPhone>` on every device
  command, `doctor` included: the maintainer's own iPhone can be connected
  too and is never a target, and without `--udid` the driver takes the first
  connected phone. Screen Time consent is
  `fixtures/scenarios/screen-time-consent.json` in one run; the application
  picker is in the app's own accessibility tree.

## When to link iCloud

A routine verification leaves iCloud alone (`user-confirmed` 2026-10-08).
Linking a clone and removing its workspace before `vm destroy` take minutes
([unattended verification](../../../docs/wiki/topics/unattended-verification.md)),
and only synchronization and the one-time Pause sets update notice need them.
Run `flow icloud link` only when the change
touches synchronization, iCloud consent or keys, workspace removal, or a
screen that differs in a linked workspace, such as the Pause sets update
notice (`pause-sets-notice-desktop.json`), and once on the development build
of each release commit
([releasing](../../../docs/development/releasing.md), step 4). Every other
recipe runs on an unlinked clone.

## Phone and VM in parallel

A verification that covers both the iPhone and the desktop runs them as two
tracks at the same time, and the clone boots while the host builds
(`observed` 2026-10-08: the routine workload took a median of 268 s, against
288 s with the clone created after the builds and 438 s with everything in
turn, over five runs each, every run passing). Build the driver
(`installDist`) first, then start `$PC vm create --line primary` in the
background. Meanwhile run `./gradlew quality` and `$PC build -t desktop`, one
after the other in either order: `quality` stages its ad-hoc package apart
from the driver's `verification-package`, so it never replaces what a clone
copies. `vm create` may still copy the previous build's package, so once both
the builds and `vm create` are done, `$PC vm sync --line primary` gives the
clone the new one (a few seconds). If `vm create` fails while copying
because `build -t desktop` restaged the package meanwhile, the clone still
runs: `vm sync` repairs it, and a run that
links iCloud also runs `vm icloud --resume --line primary`, because the
failed create skipped that check. Then run the two tracks, each in its own
shell or background job:

- phone (`-t device` on each command): `build -t device --driver`,
  `install`, `launch`, the iPhone recipes, `terminate`, and `cleanup`;
- VM (`--line primary`): `vm onboard`, the desktop recipes, and
  `vm destroy`.

`build -t device` also runs Gradle, which is safe in the phone track because
the VM track runs none. The tracks share no host state that a run depends
on: a `--vm` command keeps its state in the guest, and only the phone writes
`build/verification/state.json`. `build/verification/latest` points at
whichever track finished last, so cite each track's run directory from its
envelope's `runId`. Keep the Simulator out of a running phone track, because
both write `state.json`, and run no `build -t desktop` or driver
`installDist` between `vm sync` and `vm destroy`: the clone then fails with
`PACKAGE_OUTDATED` or `TOOL_OUTDATED` until the next `vm sync`. A
`./gradlew quality` meanwhile leaves the clone's package alone but slows
both tracks. A clone onboarded by a driver from before
`verification-package` is destroyed and created again, not synced: its
helper was approved for the old package path. A step that
needs both, such as a change synced from one device to the other, waits for
the other track to reach its side first.

## Waits and time

A background wait ends on the end state you need, never on an exact file
name or a notification, and carries a deadline after which it prints what it
saw and exits. While it runs, check the state yourself: the newest run
directory, `tart list`, the app. Ten minutes with no new run, commit, or
change in the target is a stall: find out why instead of waiting longer.
Wait for a test iPhone that another session holds with `machine-ledger wait
<device>`, and for a process, build, or file with Monitor and an `until` loop;
the harness refuses a bare `sleep N`.

A check that needs time to pass, such as a schedule's end, a day becoming
final, or an expiry, moves the target's clock instead of waiting for it.
On a Mac clone run `$PC vm clock --line <line> --set YYYY-MM-DDTHH:MM`,
which turns network time off and reports `guestTime`, and `vm clock --line
<line> --network` when done. Elsewhere turn network time off first, or the
guest puts the clock back: on Linux `timedatectl set-ntp false`, on Windows
stop and disable the `w32time` service; then set the clock (`date` as root,
`Set-Date`) and read it back to confirm it moved. Where a feature recipe
names a clock command, such as the schedules recipe, use it. On Posato's own Android
emulator run `adb -s <serial> shell settings put global auto_time 0`, then
`cmd alarm set-time <epoch ms>` from `adb root`. A clone whose clock moved
forward is destroyed, never reused: Posato records some state by date and
only moves it forward, so a later run on that clone sees no new day until
real time catches up. On the emulator, put automatic time back and uninstall
Posato before another run. On the test iPhone run `$PC clock -t device
--set YYYY-MM-DDTHH:MM`, which turns Set Automatically off in Settings >
General > Date & Time and picks the day and time, and `$PC clock -t device
--network` when done; it needs no Posato install. Set Automatically stays
enabled with Screen Time on and Posato authorized (`observed` 2026-12-06,
iOS 26.5), and three minutes on a moved clock raised no iCloud or Screen
Time alert. The timeouts of 2026-12-05 came from scenario steps: Date &
Time sits below General's first screen, and `scrollTo` pans only Posato's
own window (`inferred` from the same steps failing with "not on screen" on
2026-12-06). XCTest's log times jump with the clock, so wait on the uptime,
not the wall clock, in driver code around a clock change. Always end with
`--network` and confirm `skewSeconds` is within a few seconds. A wait of a few real
minutes is fine; a plan built around a clock time hours away is not.

## Launch

Run everything from the root of your task's worktree: in the primary checkout
beside linked worktrees every command that drives a guest or a device refuses
with `MAIN_CHECKOUT_REFUSED` (only `doctor` without `--vm`, `build`,
`artifacts`, `pr-evidence`, `cleanup`, `devices list`, and `vm leases` run
there). Provision and build the CLI once per checkout; `local.properties` is ignored, so a new worktree starts without it
and every device command fails until the whole file is copied from the main
checkout:

```shell
cp ../posato/local.properties .   # whole file, in a fresh worktree
./gradlew :posato-control:installDist
PC=tools/posato-control/build/install/posato-control/bin/posato-control
```

Simulator (the default proof target; no permissions or signing needed):

```shell
$PC devices boot --device-type "iPhone 17"
$PC build -t sim --driver          # app + XCUITest driver, DerivedData under build/verification/
$PC install -t sim
$PC launch -t sim --fresh          # --fresh deletes the app's data on that simulator first
$PC wait -t sim --for exists --text "Pause sets" --role button --timeout-seconds 30
```

Desktop, always in a Tart VM (the golden VM's `tart-guest-agent` holds
Accessibility and Screen Recording):

```shell
$PC build -t desktop               # on the host: staged Posato.app, signed with posato.macos.signingIdentity
$PC vm create --line primary       # disposable clone with the package; `vm sync` after a later build
$PC launch -t desktop --vm primary --capture-logs
$PC wait -t desktop --vm primary --for exists --text "Pause sets" --role button --timeout-seconds 30
```

Shortcuts replace the hand-driven setup; reach for them first (rows in the
driver README):

- `vm onboard --line <line>` finishes first-run onboarding in a fresh clone,
  helper and prompts included, in about 1.5 minutes. When its result has
  `goldenAccountNeedsAttention: true`, the run goes on, but tell the
  maintainer that the golden VM's test account needs renewing
  ([unattended verification](../../../docs/development/unattended-verification.md));
  that clone's iCloud commands refuse. Its `scheduleConsent` says whether the
  clone may start schedules on its own. Setup records that consent from 1.2
  on, but one 1.3.0 test clone still read it as off (`RELEASE-006`, cause
  `open`), so check `scheduleConsent` and pass `--allow-schedules` when it is
  false before any recipe whose schedule must start by itself; `flow
  schedule` warns when it is missing. Release 1.2 and earlier
  need the manual route in [First install](./features/onboarding.md).
- `flow set`, `flow session`, `flow schedule`, and `flow icloud link|remove`
  each create a pause set, start a session, add a schedule, or link or remove
  iCloud in one command; `flow icloud` also runs on the test iPhone.
- `store capture -t sim --locale <dir> --out <dir> [--prepare]` captures a
  store locale's App Store screenshots on a Simulator by control ids, in any
  language; on a small Simulator it is also the narrow pass for truncated
  translations.
- `guide capture --guide <dir> [--language <codes>] [--out <dir>]` captures
  a help guide's screens with numbered tap markers on any target in every
  shipped language ([help guide screenshots](./features/help-guides.md)).
- After every host `build -t desktop` or `installDist` of the driver, run
  `vm sync --line <line>` before the next `--vm` command; a clone keeps the
  package (`PACKAGE_OUTDATED`) and the driver (`TOOL_OUTDATED`) it was given.
  Scenarios travel over standard input, so a fixture edit needs no sync.
- `./gradlew qualityLint` between commits; `./gradlew quality` before ready.

Clone names are machine-wide: every worktree and session shares
`posato-run-<line>`, and Virtualization runs at most two guests. `vm leases`
lists each line's clone, the worktree that holds it, and whether it is free,
held, or stale (stopped, its worktree gone). Parallel sessions create clones
with `vm create --line <line> --wait-minutes 60`: creation holds a machine-wide
lock, and the wait lasts only while the blocking guest runs or its creator
lives; a stale clone is refused at once, naming it. Destroy your clone as soon
as its check is done. Destroy only a clone you created, or, as the
coordinating session, a stale one whose creating process has exited and whose
worktree is gone.

Guest commands (`--vm`, `vm exec`, `vm sync`, `vm install`, `vm push`, `vm onboard`, `vm boot`, `vm sync-fixture`) refuse with `DISK_SPACE_LOW` while the
host has less than 20 GB free (5 GB in a clone created with
`--allow-low-disk`; `flow icloud remove` always runs): a clone's disk grows with what the guest writes, and one load test
once filled the host until every session stopped. Keep a deliberate disk load
inside a guest to 2 GB in total and delete it right after.

Connected iPhone (needs `posato.apple.developmentTeam` in the ignored
`local.properties`; keep the phone unlocked):

```shell
$PC build -t device --driver
$PC install -t device
$PC launch -t device
$PC wait -t device --for exists --text "Pause sets" --role button --timeout-seconds 30
```

Ready means the `wait` above returns `ok: true`; the `Pause sets` button is
present in every session state without the software keyboard. It is hidden
while the keyboard is open; `Done` clears focus and restores navigation. Before any Websites or Applications recipe, switch destination:

```shell
$PC tap  -t <target> --text "Pause sets" --role button
$PC tap  -t <target> --text-contains "My set" --role button
$PC wait -t <target> --for exists --text "Search" --timeout-seconds 30
```

`Pause sets` opens the list; the set's row opens its Websites and Apps, and
the destination keeps that set open until `Back to pause sets` (on iOS the
bar's `Back to Pause sets`; see [iOS and the Mac drive differently](./features/README.md#ios-and-the-mac-drive-differently)). Every
`launch` and scenario `relaunch` returns to `Session` with the list closed, so
repeat both taps after each one. A fresh database shows the first-install flow instead:
run `first-install-skip.json` after every `--fresh` launch or `reset` before
any older recipe (see [First install](./features/onboarding.md)), then wait
for `Pause sets`. Teardown is `$PC terminate -t <target>` followed by
`$PC cleanup -t <target>`.

Isolation: one instance per target. The tool tracks what it launched in
`build/verification/state.json` and refuses to stop anything else, so never
drive a Posato instance that was started outside this run. The desktop app
runs only in a clone, so `--fresh` and `reset --yes` with `--vm` delete the
guest's databases, never the developer's; a fresh clone from `vm create` is
the usual empty state.

## Doctor

Before driving, and whenever something looks off. Run `doctor -t device
--udid <test iPhone>` at the start of a session that needs the iPhone: its `device.automation` check
starts the driver once (about 10 s; about 65 s when the phone waits for its
XCTest passcode, which then reports `DEVICE_AUTOMATION_LOCKED`), so a locked
phone or one waiting for its XCTest passcode shows now instead of at the first
tap; ask the maintainer to
unlock it then. The probe briefly brings the XCTest runner to the front, so
run it only while no other session drives the phone, and only with an
explicit `-t device`; `--skip-automation-probe` leaves it out.
`device.systemLog` says whether the system-log reader (pymobiledevice3) is
installed. With `--vm` the guest has no `local.properties`, so
`config.posato.apple.developmentTeam` warns there; the host's `doctor`
judges signing.

```shell
$PC doctor -t <target> | jq '{ok: .result.ok, failing: [.result.checks[] | select(.ok | not) | {id, severity, detail, hint}]}'
```

Require `ok: true` with no `error`-severity check. Blocking checks:
`desktop.accessibility` and `desktop.screenRecording` (desktop driving is
impossible without them), `device.team` and `device.connected` (device),
`simulator.booted` and `simulator.installed` (simulator). `status -t <target>`
confirms the tracked process is the one you launched. Judge the iPhone by
`device.connected` alone: `devicectl` also lists a wired phone whose tunnel
went idle as "available (paired)", and the driver wakes it.

`doctor` is also the one-time provisioning gate. Every check carries a `state`
and one remedy:

- `ok` — satisfied.
- `missing` — not satisfied; fix it with the check's `hint` before driving.
- `unknown` — not observable from the host, always `warn`, never blocking. The
  hint names the one command that reveals it. `desktop.helperBackground` and
  `device.screenTime` are always `unknown`, because only the application can
  read the helper's background approval and Screen Time authorization.

`desktop.helperBundle`, `desktop.proxyDaemon`, and `desktop.syncCompanion`
report the three nested components the staged package must carry: the macOS
helper executable, the proxy-settings daemon with its launchd property list,
and the synchronization companion. A `warn` on any of them means the package
is incomplete rather than unsigned; rerun `$PC build -t desktop --verify` and
read the packaging verification failure.

A `warn` on `desktop.staged` means the package is ad-hoc signed: everything
except the macOS application picker still works. Two provisioning conditions
gate that picker, `desktop.signingIdentity` and `desktop.syncProfile`; both are
`info` while the checkout is ad-hoc, so an ad-hoc checkout is still `ok: true`.
`./gradlew quality` stages its ad-hoc package in its own directory, so it
leaves the driver's package alone.

## Drive

Address elements by what a user sees. Query options (shared by `find`,
`tap`, `type`, `wait`, and scenario `query` objects): `--text` exact label,
value, or placeholder; `--text-contains`; `--role` `button|textField|text|group|window|progress|other`;
`--index`; `--near-text` (the match closest to that text; the only reliable
way to pick a row's button or the domain field); `--within-text` with
`--within-role` (desktop rows only); `--id` (iOS accessibility identifier;
none exist yet); `--path` (desktop accessibility path from a snapshot).

```shell
$PC snapshot -t sim --format text --human       # learn the current labels first
$PC type -t sim --role textField --input example.com --clear --submit
$PC tap -t sim --text Done --role button
$PC wait -t sim --for exists --text example.com --role text
$PC run  -t sim --scenario tools/posato-control/fixtures/scenarios/remove-website.json
$PC run  -t sim --scenario tools/posato-control/fixtures/scenarios/add-website.json
```

On the desktop, `snapshot`, `find`, `tap`, `type`, `press`, `wait`, and
`screenshot` also take `--process <name|pid>`, which addresses another process
inside the staged `Posato.app` — in practice `PosatoMacOSHelper`, which owns
the application picker and, since `MACOS-004`, also the loopback proxy and the
browser-domain session. Only a process inside the staged bundle is addressable
and the tracked application must be running; anything else exits 3. A name
that two processes inside the bundle share, such as the session helper and the
picker, means the one that owns a visible window; when none or both do, a
command exits 3 and names both pids, while a queryless `wait` treats it as no
window yet (`exists` keeps polling, `absent` holds). The helper
never runs an `NSApplication` event loop, in either role, so it has no
accessibility tree at any time: `snapshot` and `find` on it report
`PROCESS_NOT_INSPECTABLE`, while `press`, a queryless `type`, a queryless
`wait --for exists` or `--for absent`, and `screenshot` do reach it. See
[macOS application mappings](./features/macos-application-mappings.md) for the
worked recipe. `run --scenario` has no selector; scenarios stay on the tracked
application.

Prefer `run --scenario` on iOS: every single command costs an XCUITest
launch (about 5 s on the Simulator, 6-12 s on the iPhone), while a scenario
pays it once. Scenario steps: `waitFor`, `tap`, `type`, `press`, `assert`,
`screenshot`, `snapshot`, `sleep`, `scrollTo`, `orient`, `terminate`,
`relaunch`; a failed step records `failure-<index>-screenshot.png` and
`failure-<index>-snapshot.json` automatically.

Rotate an iOS target with `orient --to portrait|portraitUpsideDown|landscapeLeft|landscapeRight`
or the scenario step `{"action":"orient","orientation":"landscapeLeft"}`. It
rotates through XCUITest, passing through the other aspect when the target
shares the current one, and waits until the window has the new aspect, so it
never needs the Simulator window in front. An unsupported orientation, such as
upside down on the iPhone, fails. The orientation outlives the run: finish
rotation work, including after a failed run, with `orient --to portrait`. Do not rotate with synthesized
keystrokes or clicks: the Simulator window may sit under the maintainer's
windows, and the events land there instead. Simulator screenshots of a
landscape device stay in the portrait pixel orientation; rotate them only for
viewing.

Switch the iPhone, the Simulator, or an Android phone to Light or Dark Mode
with `appearance -t device dark` (or `light`; no mode only reads it), or the
iOS scenario step `{"action":"appearance","appearance":"dark"}`. It reports
`before`, `mode`, and `changed` and leaves a phone already in that mode alone.
Never ask the maintainer to switch the appearance by hand. The mode outlives
the run, so put the phone back in the mode it had when you finish;
`doctor -t device` (with its automation probe) and `doctor -t android` report
it as `device.appearance` and `android.appearance`. Capture scripts set the
appearance explicitly instead of trusting the current mode. On iOS 26.5 the
Screen Time passcode keypad is unreadable to XCUITest in Light appearance,
so `pressKeys` falls back to coordinate taps there (since PR #190).

Platform traps that invalidate a run:

- Batch entry keeps focus after Add or Return so another domain can be entered.
  Tap `Done` to hide the keyboard before using bottom navigation or scrolling
  the list. Search / Back to adding and category changes also clear focus;
  rejected input no longer requires a relaunch.
- Websites exposes one text field: the add draft, search, or active editor.
  Use `--role textField` after confirming the relevant surface. Labels with
  counts use `--text-contains Websites` or `--text-contains Apps` plus
  `--role button`; do not hardcode a count.
- A website row's menu button is `--id targets_website_menu` on every
  target, iOS included. Add `--text "More actions for <domain>"` to pick
  that row's button; the set's own header button reads
  `More actions for <set>`, so do not pick a row by nearness to that
  label. Its items are `action_edit`, `targets_open_briefly`,
  `targets_daily_limit`, and `action_remove`. Other row menus on the Mac open
  through `Actions for <app or schedule name>`. On iOS other rows edit on a
  tap and reveal their actions with a scenario `swipeLeft`; single commands
  cannot swipe, so use a scenario.
- Desktop taps use accessibility actions without explicitly activating the
  application. Typing, key presses, and `scrollTo` activate the tracked window
  and refuse if it cannot become frontmost: per-process key delivery alone
  did not populate the background Compose field in native verification.
  The helper's non-inspectable picker also requires foreground delivery.
  Keep the Mac unlocked and avoid competing foreground automation during input.
  Read-only inspection does not activate the window.
- Lazy lists expose only composed rows. Use a scenario `scrollTo` step before
  an offscreen-row action; `find` and `wait` do not scroll. Desktop scrolling
  sends real pointer/wheel events inside the largest visible scroll area,
  at its centre, or at a point of a grid across it that no other window
  covers, since a system dialog over the centre takes the wheel. The
  pointer arrives from a few points away and rests briefly before the
  wheel turns, because a page ignored a wheel at a pointer that had not
  moved, and it turns the wheel again, up to five times, until the
  page's rows move, because a page just launched ignored the first wheel
  (`QUALITY-031`). It fails with PRECONDITION_NOT_MET when other
  windows cover the whole area. It reverses at the end and stops at its
  timeout or attempt bound. Use
  `query.within: {"text":"Saved websites","role":"group"}` for website rows;
  Compose's outer iOS scroll wrapper can span the whole screen, so the named
  list provides the actual gesture viewport. Compact Session (iPhone 13 mini)
  has no named list: after expanding iCloud, unscoped `scrollTo` for the
  action; the iOS driver swipes the screen when that wrapper fills the window
  and reports reached only when the element's centre is on screen.
  Android swipes the screen; Linux and Windows turn the mouse wheel over the
  scope's named scroll pane (else the window's center) and count the element
  reached once it is in the tree, which can be at the page's lower edge.
  Static row text need not be tappable to be visibly reached. No fixed
  coordinates, Tab-count workaround, or product test hook is needed.
- Time setup has quick lengths labelled `25 min` … `8 h` on the Mac and
  `25 minutes` … `8 hours` on iOS, an **Until end of day** choice, and a length
  picker.
  On the Mac it is two drawn wheels with the buttons `Increase Hours`,
  `Decrease Hours`, `Increase Minutes`, and `Decrease Minutes`; on iOS it is the
  system countdown wheel, set with the scenario action `adjustWheels`. There is
  no minutes text field.
- Desktop, Linux, Windows, and Android taps look an element up once and do
  not wait for it (`observed` 2026-12-05 on the Mac): the Pause sets list
  draws its rows a moment after it opens, so `waitFor` the row before
  tapping it. Query a set row as `textContains "My set,"`: without the comma
  it also matches the set screen's `More actions for My set`. The Pause sets
  button keeps an open set open, so a scenario that needs the list first
  taps `action_back_to_pause_sets` as an optional step.
  On Android a website row is one button labelled `<domain>, Also pauses
  www.<domain>`, not a text element, so query rows by `textContains`
  without a role.
- Choosing apps no longer requires manually creating a group. A successful
  nonempty native selection creates `Applications` only if the group is absent;
  existing names survive. Partial metadata-save failure retains the selection
  and offers `Enable selected apps`. Do not inject a group or native tokens
  to stand in for this user path.

## Evidence

Every command that produces artifacts writes them under `<runs>/<run-id>/`
(`screenshots/`, `snapshots/`,
`driver/<target>-<n>/` for iOS results, the app log, and `backup/` for
reset) and lists them in the envelope's `artifacts`; every command, host
`vm` commands and refusals included, also keeps its envelope there as
`envelope.json`; this checkout's `build/verification/latest`
points at its newest run and `$PC artifacts` prints the layout. `<runs>` is
one directory outside every checkout, shared by all worktrees and clones so a
cited run survives the removal of the worktree that made it:
`$POSATO_RUNS_DIR` when set, otherwise
`${XDG_STATE_HOME:-~/.local/state}/posato/verification/runs`. Run ids carry
a timestamp and a random suffix, so worktrees do not collide in it. Never
copy screenshots, logs, or device identifiers into tracked files or task
records (they are categorical only). Old runs can be pruned by hand, for
example
`find "${XDG_STATE_HOME:-$HOME/.local/state}/posato/verification/runs" -mindepth 1 -maxdepth 1 -mtime +180 -exec rm -rf {} +`,
but never one that an open pull request or a record still cites.

Proof standard for a feature:

1. Exercise the real user path (type, tap, submit), never the database or a
   test hook.
2. Capture the action and the resulting state: a `snapshot` or `wait` that
   names the new element, plus a `screenshot` whose content shows `Paused
   items` and the changed row.
3. Verify the side effect: `$PC db query -t <desktop|sim|android|linux|windows> --sql "select canonical_domain from local_pause_set_domain"`
   (websites) or `"select canonical_name from application_policy"` (group).
   The device database is not readable; use `find -t device --text <value>`
   after a relaunch instead.
4. Restore the state you changed (remove the row you added) and confirm the
   restoration the same way.
5. Verify a committed head with a clean tree, then post one line in the pull
   request: `Verified <sha> on <target>: <scenario or command> -> <result>, run <run-id>`.
   Take the run id and its directory from the envelope's `runId` and
   `artifacts`, never from `build/verification/runs/`: the directory usually
   lies in the shared `~/.local/state/posato/verification/runs/`.
   Verify and post again after any later application change; reviewers block
   a merge on evidence that does not name the head.
6. Before `gh pr ready` and before `babysit-pr adopt`, run
   `$PC pr-evidence --pr <number>` from any checkout (runs live in the
   shared run directory); do
   not hand the pull request over until it passes. It reads lines that start
   with `Verified` in comments by the author or the repository owner, and
   fails when the last one's product tree differs from the head's (every path
   except `docs/`, `.md` files, `.agents/`, and `.claude/`; a rebase onto a
   newer main does not count) or a cited `run <id>` has no directory in the shared run directory. Pass the run id
   as one `--run-id <id>`; a second one is refused.

CloudKit's errors on the iPhone are in its system log, not in the app's
console: launch with `launch -t device --system-log` before an iCloud step and
read `logs -t device --system`, which holds only the `Posato` and `cloudd`
lines. `cloudd` also names other apps' containers, so quote only Posato's
lines outside the run directory. A later `launch` on the same phone without
`--system-log` keeps the reader, so relaunch between steps that way;
`terminate`, `reset`, or a launch with `--system-log` or `--fresh` ends it.
The reader ends itself after two hours, so launch again with `--system-log`
for a longer capture. `launch`, `terminate`, `status`, `doctor`,
`reset`, and `cleanup` on the device stop a reader that no worktree's state
names, so never start pymobiledevice3 by hand with the driver's arguments.

Report an unreachable path with the exact command and the failing check
(`TCC_ACCESSIBILITY_DENIED`, `NO_CONNECTED_DEVICE`, `DEVELOPMENT_TEAM_MISSING`).
Do not report a path as verified through a different target.

## Out of scope

The driver proves user paths. Native work with no user action yet is not
driven and must not be faked through the UI: provisioning and signing, and the
internals behind the synchronization adapters. Since `SYNC-009` the iOS
synchronizable-Keychain adapter (`SYNC-005`), the macOS sync companion with its
pipe protocol and entitlements (`SYNC-006`), and the CloudKit adapters
(`SYNC-008`) are reachable only through the one consent action in
[Sync with iCloud](./features/sync.md); never drive them another way. Session start now applies enforcement (`SESSION-002`): the macOS
browser-domain denial (`MACOS-004`), the macOS application restriction
(`MACOS-005`), and the Posato-owned iOS restrictions (`IOS-001` plus the
`IOS-002` suspended-expiry schedule) are drivable through the session recipes
in `features/sessions.md`, with the Swift and Kotlin test suites,
`./gradlew quality`, the packaging verifier, and, for device-only behavior, an
XCTest run on the iPhone as the remaining proof:

```shell
xcodebuild build-for-testing -project iosApp/iosApp.xcodeproj -scheme iosApp -destination "platform=iOS,name=<device name>" 2>&1 | grep --line-buffered -E "error:|warning:|BUILD"
xcodebuild test-without-building -project iosApp/iosApp.xcodeproj -scheme iosApp -destination "platform=iOS,name=<device name>" 2>&1 | grep --line-buffered -E "Test Case|error:|TEST"
```

Split the build from the run and keep the output line-buffered, otherwise a
hung device run looks identical to a slow one. After a native packaging
change the only driver check is the launch smoke above (`Pause sets`
readiness on the desktop). The `Sync with iCloud` action has its own
feature file, and it drives a real iCloud account, so read
[Sync with iCloud](./features/sync.md) before pressing it.

The macOS browser matrix has its own proof: the environment-gated JVM harness
`MacOsBrowserDomainPhysicalHarnessTest` in `desktopApp`, which enables the
helper, applies a synthetic exact domain, holds enforcement active while the
maintainer performs the browser rows, and clears afterwards. Its gate is not a
Gradle input, so the task needs `--rerun`:

```shell
POSATO_MACOS_004_PHYSICAL=1 \
  ./gradlew :desktopApp:test --tests '*MacOsBrowserDomainPhysicalHarnessTest*' --rerun
```

`POSATO_MACOS_004_HELPER` overrides the installed helper path and
`POSATO_MACOS_SIGNING_IDENTITY` the identity that signs the harness parent
process; both fall back to the harness default and `local.properties`. The run
is steered by marker files under `build/verification/macos-004/`
(`ENABLE_APPROVED`, `APPLY_GO`, `ROWS_DONE`, `ABORT`), so it needs the
maintainer at the Mac and is not an unattended check; like every desktop run it
never runs on the host Mac.

A harness run leaves state that `reset -t desktop` cannot clear, because that
command only deletes the local databases: the root-owned ownership record at
`/Library/Application Support/Posato/ProxySettings/ownership-v1.plist` and,
after companion work, the workspace key in the synchronizable Keychain, which
is an iCloud item rather than a local one. `doctor` does
not report either. Treat a desktop run that follows a harness or companion run
as carrying that state; do not delete the root-owned path from a recipe.

## Cleanup

```shell
$PC terminate -t <target>           # stops only the instance this run launched
$PC cleanup -t <target>             # stops log tailers and console attachments; never deletes runs
$PC cleanup -t <target> --dry-run  # lists what it would stop, stray system-log readers included
$PC cleanup -t <target> --purge-derived-data   # only when a clean rebuild is wanted
```

Cleanup never removes evidence: `<runs>/<run-id>/` survives
and is the location to cite. A desktop run ends with `vm destroy`, after
**Remove workspace** when it linked iCloud. Leave the test iPhone as you
found it: remove what you added, and `reset -t device --udid <test iPhone>
--yes` when Posato was not installed before the run.

## Helpers

- `tools/posato-control/build/install/posato-control/bin/posato-control` is the
  only helper; `--help` on any command lists its options and
  `tools/posato-control/README.md` documents the JSON contracts.
- `tools/posato-control/fixtures/scenarios/add-website.json` adds
  `example.com` through the real UI (relaunches the app, switches to `Paused
  items`, submits with Return, asserts the row, captures a screenshot and a
  snapshot).
- `tools/posato-control/fixtures/scenarios/remove-website.json` switches to
  `Pause sets` in the running app, removes that row, and waits for it to
  disappear.
- `add-website-desktop.json` and `remove-website-desktop.json` use the same
  user controls on Mac, with real `scrollTo` before row interaction.
- `website-edit.json` checks the software-keyboard editor, draft retention,
  Cancel, saved edits after restart, and removal after restart. Reserve its
  two synthetic domains and use a short list; see the Websites recipe.
- `website-batch-list.json` adds 50 synthetic domains, a duplicate, and an
  invalid entry; proves scrolling in both directions, filtering, and draft
  retention across destination changes. Start with no `design-proof-*.example`
  rows. Run `website-batch-list-cleanup.json` afterwards and check the database.
  A failed run may need cleanup limited to the rows that actually saved.
- `session-start.json` and `session-start-desktop.json` add `example.com`
  and start 25 minutes through setup/review. `session-early-end.json` relaunches
  before ending early. The expiry fixtures select 25 minutes, decrease minutes
  twenty times, wait for a real five-minute expiry, and remove `example.com`.
  Desktop session runs split: `session-start-action-required-desktop.json` proves the
  action-required path when the administrator prompt goes unconfirmed. The full desktop
  start and expiry with enforcement run unattended in a Tart VM, where
  `vm prompt admin` confirms the SecurityAgent dialog. See `features/sessions.md`.
- `onboarding-sync-desktop.json` and `onboarding-helper-finish-desktop.json` take a fresh
  desktop install through iCloud consent and helper approval; run `vm prompt background`
  between them in a VM.
- `screen-time-consent.json` grants Screen Time access on the test iPhone through the
  system sheets and the passcode keypad, reading the passcode from the Keychain item in
  `local.properties`. It starts on the iPhone onboarding Screen Time step, whose only action,
  **Continue** (`onboarding_permission_ios_action`), opens the request; after onboarding the request comes from **Choose apps**, and
  `choose-app-ios.json` answers it in the same run. The passcode step is optional, because Face ID
  can approve without the keypad; when the keypad appears and cannot be typed, the step
  fails. In Light appearance the keypad's keys are not accessible on iOS 26.5, and the
  driver taps positions it measures in a screenshot (driver README, `pressKeys`).
- `onboarding-sync-consent-ios.json` takes a fresh iPhone install through iCloud consent,
  Screen Time consent (the same steps in one run), and the remaining onboarding;
  `choose-app-ios.json` answers the Screen Time consent when it is still undetermined
  and picks Calculator in the picker; `observe-blocking-ios.json` and
  `observe-unblocked-ios.json` open Calculator and `http://example.com` and assert the
  Screen Time shield and Safari's "Website Not Allowed" page, or their absence; on the
  desktop `observe` does the same in a VM (`features/sessions.md`, Observe blocking).
- `session-start-saved-items.json` and `session-start-saved-items-desktop.json` start a
  25-minute session with whatever is already saved, without adding a website first; use them
  when the run set up its websites and applications itself (on the desktop, answer
  `vm prompt admin` while the scenario waits).
- `session-relaunch-ios.json` relaunches the iPhone app three times during a session and
  checks that the session and both restrictions survive (`features/sessions.md`, Relaunch
  during a session); it must pass.
