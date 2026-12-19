# posato-control

`posato-control` is the agent-facing driver for the Posato applications. It
builds, launches, drives, inspects, screenshots, and resets the macOS desktop
application and the iOS application on the Simulator and on a connected
iPhone. Every command prints one JSON envelope on standard output, so a coding
agent can verify its own change without a person in the loop.

It provides platform builds, inspection, and scenario-driven E2E verification.
The [testing policy](../../AGENTS.md#testing-policy) prefers these real user
flows for complex features and requires repeatable evidence from each run.
Scenarios run separately from `./gradlew quality` and CI; the aggregate gate
runs this module's ktlint, Detekt, unit tests, and Swift format check.

## Setup

```shell
./gradlew :posato-control:installDist
alias posato-control="$PWD/tools/posato-control/build/install/posato-control/bin/posato-control"
posato-control doctor
```

Run the tool from anywhere inside the repository checkout (it walks up to the
root `settings.gradle.kts`) or export `POSATO_REPO_ROOT`. The launcher needs a
Java 17 or newer runtime on `PATH`; Gradle itself still needs Temurin 21.

Run it from your task's worktree, not from the primary checkout. Every
command that creates or drives a guest or a device keeps its state,
transcript, shares, and sync folder under the checkout's `build/verification`,
so in the primary checkout of a repository that also has linked worktrees
(`git rev-parse --git-dir` equals `--git-common-dir` and `git worktree list`
names more than one) it refuses with `MAIN_CHECKOUT_REFUSED`, also through
`--vm`. Only `doctor` (without `--vm`), `build`, `artifacts`, `pr-evidence`,
`cleanup`, `devices list`, `vm leases`, and `--help` run there. A clone without linked worktrees, such as CI or the clean clone a
release builds the MSI from, and a copy that is no Git repository, such as a
guest's, are not affected. `POSATO_ALLOW_MAIN_CHECKOUT=1` lets a deliberate
run through.

Prerequisites that `doctor` reports:

- Xcode with the iOS Simulator runtime, `xcrun simctl`, and `xcrun devicectl`.
- **macOS Accessibility** and **Screen Recording** access for the terminal or
  IDE process that runs the tool (System Settings > Privacy & Security). The
  desktop backend cannot read the Compose accessibility tree or capture the
  window without them; `doctor --request-permissions` triggers the prompts.
- An Apple development team for the physical iPhone, stored only in the
  ignored `local.properties` file.
- For the iPhone's system log (`launch -t device --system-log`),
  pymobiledevice3, installed once with `uv tool install pymobiledevice3`
  (`device.systemLog`, a warning). The driver finds it through
  `POSATO_PYMOBILEDEVICE3`, `~/.local/bin`, or `PATH`.
- At least 20 GB free on the volumes holding the checkout and Tart's VMs
  (`host.diskSpace`, a warning). A run's clones, desktop build, and
  `./gradlew quality` spend it, so `vm create` refuses below it with
  `DISK_SPACE_LOW`, and so does every command that works inside a running
  guest (`--vm`, `vm exec`, `vm sync`, `vm install`, `vm push`, `vm onboard`, `vm boot`, `vm sync-fixture`), because a clone's disk grows with what the guest
  writes; `vm destroy`, `vm shutdown`, `vm leases`, `doctor`, and
  `flow icloud remove` (which makes a linked clone destroyable) still run.
  The hint names what regenerates and may be deleted.
  `POSATO_CONTROL_MIN_FREE_DISK_GB` may only raise the 20 GB, to verify these
  guards; a lower value is ignored with a warning.
  The figure leaves out purgeable space, such as Time Machine local snapshots
  (`tmutil listlocalsnapshots /`) and caches; `vm create --allow-low-disk`
  creates the clone anyway, reports `diskSpaceWarning`, and marks the clone so
  that its guest commands keep running down to a hard floor of 5 GB.

### Local configuration

Values live in the ignored `local.properties` file (or an environment
variable, which wins). `doctor` reports presence and source, never values.

| Key | Environment variable | Purpose |
| --- | --- | --- |
| `posato.apple.developmentTeam` | `POSATO_APPLE_DEVELOPMENT_TEAM` | Automatic signing for the device build and the device driver. |
| `posato.macos.signingIdentity` | `POSATO_MACOS_SIGNING_IDENTITY` | Development signing for the staged desktop package (needed by the macOS application picker). |
| `posato.macos.syncProvisioningProfile` | `POSATO_MACOS_SYNC_PROVISIONING_PROFILE` | Absolute path to the untracked `app.posato.macos.sync` development profile that development signing requires. |
| `posato.control.simulator` | `POSATO_CONTROL_SIMULATOR` | Simulator name or UDID to use instead of the booted one. |
| `posato.control.device` | `POSATO_CONTROL_DEVICE` | Device name or UDID to use instead of the first connected iPhone. |
| `posato.control.devicePasscodeKeychainService` / `...Account` | `POSATO_CONTROL_DEVICE_PASSCODE_KEYCHAIN_SERVICE` / `..._ACCOUNT` | Login Keychain item holding the test iPhone passcode that `pressKeys` types. |
| `posato.vm.primaryGolden` / `posato.vm.peerGolden` / `posato.vm.legacyGolden` / `posato.vm.venturaGolden` | `POSATO_VM_PRIMARY_GOLDEN` / `POSATO_VM_PEER_GOLDEN` / `POSATO_VM_LEGACY_GOLDEN` / `POSATO_VM_VENTURA_GOLDEN` | Tart golden VMs of the primary, peer, legacy (previous macOS version), and ventura (macOS 13 with Rosetta, for the x86-64 build) lines. |
| `posato.vm.linuxGolden` | `POSATO_VM_LINUX_GOLDEN` | Tart golden VM of the Ubuntu guest that `linux create` clones. |
| `posato.vm.linuxGnomeGolden` | `POSATO_VM_LINUX_GNOME_GOLDEN` | Tart golden VM of the GNOME Ubuntu guest that `linux create --golden gnome` clones (default `posato-golden-linux-gnome`). |
| `posato.vm.windowsTart` | `POSATO_TART_WINDOWS` | The Tart fork with Windows guests that every `windows` command and `-t windows` run (no default; see the unattended verification guide). |
| `posato.vm.windowsTartHome` | `POSATO_TART_WINDOWS_HOME` | The fork's `TART_HOME` (default `~/.tart-windows`), which keeps its VMs apart from the others. |
| `posato.vm.windowsGolden` | `POSATO_VM_WINDOWS_GOLDEN` | Windows golden VM that `windows create` clones (default `posato-golden-windows`). |
| `posato.android.serial` | `POSATO_ANDROID_SERIAL` | adb serial of the Posato emulator that `android` commands drive; use an emulator of your own, never one someone else works on. |
| `posato.vm.adminKeychainService` / `...Account` | `POSATO_VM_ADMIN_KEYCHAIN_SERVICE` / `..._ACCOUNT` | Login Keychain item holding the guest administrator password. |
| `posato.vm.accountKeychainService` / `...Account` | `POSATO_VM_ACCOUNT_KEYCHAIN_SERVICE` / `..._ACCOUNT` | Login Keychain item holding the test Apple Account password. |
| `posato.vm.accountPhoneKeychainService` | `POSATO_VM_ACCOUNT_PHONE_KEYCHAIN_SERVICE` | Login Keychain item (same account as above) holding the test account's trusted phone number, for iCloud re-verification. |
| — | `POSATO_CONTROL_TARGET` | Default for `--target`. |

When `posato.macos.signingIdentity` is an Apple Development identity, Gradle
packaging also needs the untracked development profile for App ID
`app.posato.macos.sync` (iCloud/CloudKit). Set
`posato.macos.syncProvisioningProfile` and `build -t desktop` passes it as
`-PposatoMacOsSyncProvisioningProfile`; `doctor` reports whether the profile's
App ID, expiry, and team match, without printing any of them or its path. The profile is never tracked.
`keychain-access-groups` comes from that team profile; it is not a separate App
ID capability. Without the profile the development package fails closed. Do not
ad-hoc-sign only the companion to bypass it; mixed signing is rejected.

`./gradlew quality` runs the packaging tasks without those properties and
stages its ad-hoc package in `development-package`, apart from the driver's
`verification-package`, so it leaves the driver's signed package alone.
`doctor` reports an ad-hoc driver package on `desktop.staged`.

### Protected fixtures

Some iCloud workspaces are test fixtures that a later task needs as they
are, such as a zone with a long history. An Apple Account holds one Posato
workspace, its CloudKit zone, so the account identifies the zone. The list
lives outside Git, machine-wide beside the driver's VM state, because every
worktree on the Mac shares the test Apple Account:
`~/.tart/posato-control/protected-fixtures.json` (under `$TART_HOME` when it
is set). It is a JSON array:

```json
[{"account": "<AccountID>", "fixture": "long-history", "reason": "SYNC-022 reproduces on it"}]
```

`account` is the `AccountID` that `defaults read MobileMeAccounts Accounts`
reports in the guest; for the test Apple Account it is the value of
`posato.vm.accountKeychainAccount`. With `--vm`, `flow icloud remove` reads
the guest's accounts first and refuses with `REFUSED_WITHOUT_CONFIRMATION`
when one is listed, when they cannot be read while the list has entries, or
when the file cannot be parsed. Pass `--destroy-fixture` only when the
fixture may go, and then delete its entry. A clone that holds a protected
workspace is destroyed with `vm destroy --keep-workspace` instead.
The person who builds a fixture adds its entry, and the task that consumes it
removes the entry. The guard covers `flow icloud remove` through `--vm` and on the test iPhone
(`-t device`), whose account the host cannot read: there it takes the phone
to be signed in to `posato.vm.accountKeychainAccount` and refuses while that
account is listed, or while the key is unset and the list has entries. A
scenario, `tap`, or `vm exec` that presses **Remove workspace** is not
checked.

## Targets and the JSON envelope

Every command takes `--target/-t desktop|simulator|device|android|linux|windows`
(`sim` is an alias; see [Linux and Android](#linux-and-android) and
[Windows](#windows)) plus the
common options `--udid` (on the iPhone its CoreDevice identifier, hardware
UDID, or name; on Android, the adb serial), `--run-id`, `--artifacts`,
`--timeout`, `--human`, and `--verbose`. Options go after the command name:
`posato-control launch -t desktop --vm primary`. `--human` prints plain text
instead of the envelope and ends with the outcome, `ok (<ms> ms)` or
`error <CODE>: <message>`, so `| tail -1` shows it.

The desktop target never drives the application on the host Mac, whose
installed Posato is the maintainer's real copy: outside a virtual machine
(`kern.hv_vmm_present` is 0) every desktop command except `build`, `doctor`,
and `artifacts` fails with `DESKTOP_HOST_REFUSED`. Add `--vm primary|peer|legacy|ventura`
([Tart VMs](#tart-vms)).

```json
{
  "ok": true,
  "command": "launch",
  "target": "desktop",
  "runId": "20260902-213901-2d4c",
  "durationMs": 1830,
  "result": { "pid": 86623, "logPath": "/Users/you/.local/state/posato/verification/runs/20260902-213901-2d4c/desktop-app.log", "windowId": 67889 },
  "artifacts": ["/Users/you/.local/state/posato/verification/runs/20260902-213901-2d4c/desktop-app.log"],
  "error": null
}
```

On failure `ok` is `false` and `error` carries `code`, `message`, and a
`hint` that names the next action. Exit codes:

| Exit | Meaning | Codes |
| --- | --- | --- |
| 0 | success | |
| 1 | the command failed | `COMMAND_FAILED`, `DRIVER_FAILED` |
| 2 | usage | `USAGE` (also argument parsing errors and a command group such as `vm` without its subcommand: the envelope carries clikt's message and the usage text goes to standard error) |
| 3 | precondition, permission, or refusal | `TCC_ACCESSIBILITY_DENIED`, `TCC_SCREEN_RECORDING_DENIED`, `NO_BOOTED_SIMULATOR`, `NO_CONNECTED_DEVICE`, `DEVICE_AUTOMATION_LOCKED`, `VM_UNAVAILABLE`, `DISK_SPACE_LOW`, `HOST_MEMORY_COMMITTED`, `DESKTOP_HOST_REFUSED`, `MAIN_CHECKOUT_REFUSED`, `DEVELOPMENT_TEAM_MISSING`, `APP_NOT_STAGED`, `PACKAGE_OUTDATED`, `TOOL_OUTDATED`, `PRECONDITION_NOT_MET`, `APP_NOT_INSTALLED`, `APP_NOT_RUNNING`, `PROCESS_NOT_ALLOWED`, `PROCESS_NOT_INSPECTABLE`, `ALREADY_RUNNING`, `ALREADY_EXISTS`, `REFUSED_WITHOUT_CONFIRMATION` |
| 4 | element or expectation | `ELEMENT_NOT_FOUND`, `ELEMENT_AMBIGUOUS`, `WAIT_TIMEOUT`, `ASSERTION_FAILED`, `SCENARIO_INVALID` |
| 5 | build or install | `BUILD_FAILED`, `INSTALL_FAILED` |
| 6 | unsupported on this target | `UNSUPPORTED_ON_TARGET` |

## The provisioning gate

`doctor` reports every one-time condition a machine must satisfy before a run,
as a named check with a state and one remedy sentence:

| `state` | `ok` | `severity` | Meaning |
| --- | --- | --- | --- |
| `ok` | `true` | `info` | Observed and satisfied. |
| `missing` | `false` | `error`, `warn`, or `info` | Observed and not satisfied. |
| `unknown` | `false` | always `warn` | Not observable from the host. The remedy names the one command that reveals it. |

`result.ok` stays "no check is `missing` at `error` severity", so an `unknown`
condition is visible without blocking a run, and a condition is never guessed.
`error` is reserved for a configuration that packaging genuinely rejects: an
Apple Development identity that is not in the keychain, one that signs under a
different team than `posato.apple.developmentTeam`, or one configured without a
usable `app.posato.macos.sync` profile. An untouched ad-hoc checkout still
reports `ok: true`.

`desktop.signingIdentity` reads the team from the certificate subject's
organizational unit, not from the identifier inside its common name: in
`Apple Development: <name> (<id>)` that identifier belongs to the certificate,
not to the team, so the two are unrelated values. A team that cannot be read is
`unknown` rather than a guessed mismatch.

`desktop.helperBundle`, `desktop.proxyDaemon`, and `desktop.syncCompanion`
observe the three nested components of the staged package separately, so an
incomplete stage names the component that is missing instead of failing later
inside a recipe. `doctor` only reports presence; the content is verified at
build time, the helper and the daemon by `:desktopApp:verifyMacOsHelperStructure`
and the companion by `:desktopApp:verifyMacOsDevelopmentPackaging`, both of
which `build -t desktop --verify` runs.

`desktop.helperBackground` and `device.screenTime` are always `unknown`: the
macOS helper's background approval and Screen Time authorization are readable
only by the application itself. The tool reports what is missing; it never
grants a permission.

## Commands

| Command | Targets | What it does |
| --- | --- | --- |
| `doctor [--deep] [--request-permissions] [--skip-automation-probe]` | all (or every target when `-t` is omitted) | Toolchain, configuration presence, TCC permissions, staged/installed/running state, driver state. On the host it also checks `host.rosetta` (`arch -x86_64 /usr/bin/true`), which the Intel build needs. With an explicit `-t device`, outside a VM, it also runs the driver once without touching Posato (`device.automation`, about 10 s, at most 120 s): `DEVICE_AUTOMATION_LOCKED` there means the phone is locked or waits for its XCTest passcode, which XCTest reports 60 s after its runner starts (about 65 s in all), so the limit outlasts it. A probe that still times out keeps the partial xcodebuild log in the run's `driver/` folder; when that log shows the runner started but no test began, the hint says the phone may wait for its XCTest passcode instead of claiming it. The probe also reads the system appearance as `appearance` does (`device.appearance`, `light` or `dark`); `-t android` reports it from `cmd uimode night` (`android.appearance`), because a mode left behind by an earlier run changes every capture, and in Light the iOS 26.5 Screen Time passcode keypad is unreadable to XCUITest. The probe brings the XCTest runner to the front briefly, so run it only while no other session drives the phone; `--skip-automation-probe` leaves it out. `doctor -t device --udid <id>` checks the phone that `--udid` names, not the first connected one, and `device.connected` names an identifier that matches no paired phone. `device.systemLog` reports whether pymobiledevice3 is installed. With `--vm` the guest reports runtime checks only; build prerequisites (Xcode, Gradle wrapper) are checked by `doctor` on the host. |
| `devices list` / `devices boot [--device-type "iPhone 17"]` / `devices shutdown` | — | Simulator and paired-iPhone inventory; boot or shut down simulators. |
| `build [--signing-identity X] [--verify] [--driver] [--verification-seams] [--update-feed]` | all | Desktop: `:desktopApp:stageMacOsDevelopmentPackage` into the driver's own `verification-package`, which `./gradlew quality` does not touch. iOS: a Debug `xcodebuild` with persistent DerivedData under `build/verification/derived-data/`. `--driver` also builds the XCUITest driver, which is otherwise rebuilt on demand whenever its sources are newer than the last build. `--verification-seams` adds `-PposatoMacOsVerificationSeams=true` for iCloud fixture runs only (`vm sync-fixture`): the companion gains the verification-only zone operations and the package an `Info.plist` key that release packaging refuses (ADR 0007 amendment of 2026-10-09). `--update-feed` (`QUALITY-030`) embeds a loopback feed that serves nothing and a key no release is signed with, so About shows its Updates section and **Check for Updates…** in a development package, for the update guide's screen; the package then asks "Check for updates automatically?" after setup, which `update-consent --answer deny` answers. |
| `install [--grants all\|settings\|none] [--package FILE]` | simulator, device, android, linux | `simctl install` or `devicectl device install app`; Android installs the debug APK with the chosen grants, Linux packages the inputs in the clone and installs the `.deb`. `--package` installs a built APK or `.deb` instead, such as a release candidate; an APK signed with another key replaces the installed build only after removing it, which deletes its data. A release APK is not debuggable, so database evidence is unavailable for it. |
| `launch [--fresh] [--capture-logs] [--build] [--arg A] [--env K=V] [--adopt] [--system-log [--system-log-process P,Q]] [--language L]` | all | Starts the app and tracks it in `build/verification/state.json`. Desktop launches the staged `Posato.app` binary, or the installed candidate after `vm install`, and records its window id. On the simulator it first installs the build when the simulator has no Posato or one whose executable or Debug code library (`Posato.debug.dylib`) differs from the build, so a stale install from another checkout is never tested. Desktop first ends the instance it tracks, so Posato and the helper it started begin again (`observed` 2026-10-24). `--adopt` (desktop only, alone) tracks the one running instance instead, such as the build an update relaunched; it has no captured log. `--system-log` (device only) also starts a pymobiledevice3 reader of the iPhone's system log before the app, over the cable and without root, and keeps only the lines of the named processes (default `Posato,cloudd`, where CloudKit reports its errors) in `device-system.log` of the launch's run, reported as `systemLogPath`; lines of other apps never reach the file. The reader runs until `terminate`, `reset`, `cleanup`, or the next launch with `--system-log` or `--fresh`, so it covers every flow and scenario in between, and `logs --system` still reads its file after `terminate`. A launch on the same phone without either keeps it and reports its file as `systemLogPath`, so relaunching the application between the steps of an iCloud check keeps one capture; a launch on another phone ends it. It never runs longer than two hours: it ends itself then, so launch again with `--system-log` for a longer capture, which starts a new file. A launch that fails with an error stops the reader it started. `launch`, `terminate`, `status`, `doctor`, `reset --yes`, and `cleanup` on the device also stop every reader on the Mac that no worktree of the repository names in its `state.json` and that started more than a minute ago, such as one left by a removed worktree or a killed launch; a reader another worktree's session names is never touched, but a reader started from a separate clone of the repository on the same Mac is not a worktree and counts as stray, so run concurrent device sessions from worktrees of one repository. `cleanup --dry-run` only lists them, and the run's transcript names each pid stopped. A process name may hold letters, digits, `_`, `-`, and dots. `cloudd` serves every app, so its lines also name other apps' containers: the file stays in the run directory, and a pull request quotes only Posato's own lines. `--language pl` starts Posato in a shipped language while the system stays English: the Mac through its per-app language (`defaults write app.posato.macos AppleLanguages`), iOS through `-AppleLanguages` and `-AppleLocale` arguments, Android through its per-app locale, and Linux and Windows through the JVM locale (`-Duser.language`, `-Duser.country`). The Mac and Android keep the choice until `--language en` returns them to the system language. |
| `terminate` | all | Stops only the instance this tool started or adopted, on the simulator or device it was launched on, and on the device its console and system log readers; it does nothing when nothing is tracked. |
| `status` | all | Installed, running, pid, app path, container path, signing mode. |
| `screenshot [--name n] [--out file]` | all | Desktop window capture, `simctl io screenshot`, or a driver screenshot on the device. |
| `snapshot [--format json\|text] [--labels] [--max-depth n] [query]` | all | Unified accessibility tree. `--format text` prints an outline with roles, labels, and desktop paths; `--labels` lists only the elements with an id, a label, or a placeholder, one line each, without paths or layout, the cheapest way to see what is on screen. |
| `find <query>` | all | Matching elements; never changes application state (on iOS it starts the app when it is not running). |
| `tap <query>` | all | Presses a button or taps an element. On iOS a tap ignores XCTest's report that it failed to get matching snapshots because the application's accessibility server did not answer (`kAXErrorServerNotFound`), as long as the application stays in the foreground: the report can come while the tap's dialog and keyboard appear although the tap landed. The tap itself then no longer tells, so assert its effect in a following step (`waitFor`, `assert`); the driver log notes each such tap. |
| `type <query> --input TEXT [--clear] [--submit]` | all | Types into a text field. |
| `press --key <key> [--modifiers cmd,shift]` | all | Keyboard input. Desktop: `return`, `escape`, `tab`, `delete`, `space`, arrows, digits, letters, with `--modifiers`. iOS: `return`, `delete`, `space`, `home`, `volumeUp`, `volumeDown` (device only), and `escape`/`tab` where the keyboard offers them. |
| `orient --to portrait\|portraitUpsideDown\|landscapeLeft\|landscapeRight` | simulator, device | Rotates the device through XCUITest and waits until the application window has the matching aspect and has settled. A target that shares the current aspect first goes through the other aspect, so every rotation is observable and an orientation the application does not support fails. The orientation outlives the run. The desktop refuses the command. |
| `appearance [light\|dark]` | simulator, device, android | Switches the phone's system appearance, as Settings > Display & Brightness or Android's dark theme would, and reports `before`, `mode` (the mode afterwards), and `changed`; without a mode it only reads it. A phone already in the requested mode is left alone. iOS sets `XCUIDevice.appearance` from the driver without starting Posato (one driver run, about 4 s on the iPhone) and keeps the report as `evidence`; Android runs `cmd uimode night yes\|no`, where a mode set to `auto` or `custom` reads as that word. The mode outlives the run. Desktop and Linux refuse with `UNSUPPORTED_ON_TARGET`. |
| `clock --set YYYY-MM-DDTHH:MM \| --network` | device | Move the test iPhone's clock through Settings > General > Date & Time, as a person would, for a check that needs time to pass, such as a History day becoming final: `--set` turns Set Automatically off, picks the day in the calendar and the hour and minute on the wheels, and fails unless the device clock then reads that minute; `--network` turns Set Automatically back on and fails unless the device clock is within 90 s of the host's. Both report `automatic`, the picker's text, `deviceTime` with its offset, `timeZone`, `skewSeconds` against the host, and the Settings screenshot as `evidence` (one driver run of about 15 s for `--network` and 35 s for `--set`; Posato need not be installed). It moves less than 7 days from the host's date, because a date outside the development profile's validity stops the driver, and `--network` with it; a failed `--set` tries to turn Set Automatically back on and says so in its hint. The step reads English labels and expects the 24-Hour Time setting, as on the test iPhone. Run `--network` before you hand the phone on. The Simulator follows the host's clock and refuses with `UNSUPPORTED_ON_TARGET`. |
| `wait --for exists\|absent\|enabled\|disabled\|settled [query] [--timeout-seconds 10]` | all | Polls until the condition holds. |
| `run --scenario file.json` (or `-`) `[--summary]` | all | Runs a batched scenario and reports every step with its evidence. The primary path on iOS. `--summary` reports the step count and duration and writes the steps to `run-result.json`, as a failure always does. |
| `logs [--tail n] [--stream-seconds s] [--system]` | all | Captured application log; the simulator can also stream the unified log for a few seconds. `--system` (device) returns the tail of the system log that `launch --system-log` keeps. |
| `db path` / `db query --sql "…" [--database name]` | desktop, simulator, android, linux, windows | Read-only SQLite access to the local databases; Android, Linux, and Windows copy them off the phone or out of the clone first. The iPhone's database is not readable. The statement runs inside a temporary view, so a BLOB, such as the columns of `sync_replica_checkpoint`, comes back as its SQL literal (`X'0A1B'`), where the macOS guest's `sqlite3` would print its raw bytes, and a repeated column name comes back as `name:1`. A statement that no view can hold, such as a `PRAGMA`, runs as it is, and bytes there that are not UTF-8 read as U+FFFD with `replacedBytes: true`. |
| `reset [--dry-run] [--yes] [--keep-install]` | all | Deletes local state (desktop, simulator) or uninstalls (device). Refuses without `--yes`; deleted files are backed up into the run directory. |
| `cleanup [--dry-run] [--purge-derived-data]` | all | Stops tracked processes; never deletes run evidence. |
| `artifacts` | — | Prints the run directory layout. |
| `pr-evidence --pr N` | — (host) | Checks a pull request's evidence before `gh pr ready` and before `babysit-pr adopt`, which must not run until it passes. It reads only lines that start with `Verified <sha>` in comments by the pull request's author or the repository owner. The last one must name a commit whose product tree equals the head's: `git diff <sha> <head> -- . ':!docs/' ':!*.md' ':!.agents/' ':!.claude/'` is empty, so only `docs/`, Markdown files anywhere, and the agent instructions and skills may change after the run. After a rebase (the two sides have different merge bases with the base branch) a differing path still passes when the pull request's own change of it, against each side's merge base, has the same patch id, so a newer main does not count. Every such line must cite a run, and every `run <id>` it cites must exist in the shared run directory; a word after "run" counts as an id when it holds a digit or names a run there, so a label without a digit is cited only when its run exists. Fails with `ASSERTION_FAILED`, names the paths that differ and the head to verify, and lists `productChangesSinceVerified`, `missingRuns`, and `linesWithoutRun`. |
| `window-probe --website URL... --boundary HH:MM\|EPOCH...` | desktop in a VM | The TARGETS-013 measurement rule: fresh loads of each URL through the system proxy, with a cache-busting `probe` query, at b-90, -60, -45, -30, -15 and -3 s and every 15 s to b+120 s around each boundary, timed by the guest's clock. Reports every probe (`outcome` as `observe` names it, `opensAtPage` for the English window page) and, per boundary and URL, the bounded interval in which the outcome first changed. It asserts nothing; apply the row's criteria to the result. |
| `observe [--website URL]... [--application NAME] --expect blocked\|allowed [--seconds N]` | desktop in a VM | Meets enforcement as a person would: requests the URL through the system proxy `scutil --proxy` reports, following up to five redirects (`paused` when the helper's pause page answers, `loaded` only for a final 2xx page), and opens the application by its bundle identifier, which counts as blocked when Launch Services lists no process for that bundle after N seconds (default 8). Repeat `--website` to observe several in one call; `websites` lists each and every one must meet `--expect`. Fails with `ASSERTION_FAILED` when the observation contradicts `--expect`. Use `http://` URLs; an `https://` request answers `unreachable` through the proxy. iOS uses `observe-blocking-ios.json` and `observe-unblocked-ios.json`. |
| `proxy-gap --website URL [--seconds 5-900] [--expect gap\|no-gap]` | desktop in a VM, during a pause | The `MACOS-025` probe: for `--seconds` (default 60) reads `scutil --proxy` in the guest about every 50 ms and requests the `http://` URL of a paused website through the proxy that reading names, or directly while none is on, and reports `samples`, `offSamples`, each `gaps` window, every listener port in `portChanges`, request outcomes, and each request that loaded the page in `loads`. Change the pause from another command while it runs. `--expect gap` needs a reading with the proxy off; `--expect no-gap` needs none, no load, and one port; either fails with `ASSERTION_FAILED` and the full result. It refuses without a running pause (`PRECONDITION_NOT_MET`). |
| `proxy-capacity [--tunnels N] [--host H] [--port P]` | desktop in a VM, during a pause | The `MACOS-032` capacity check: opens N `CONNECT` tunnels (default 600, above the helper proxy's relay limit of 512) to H:P (default `example.net:443`, which the pause must allow) through the system proxy `scutil --proxy` reports, 32 at a time, and holds the established ones. Reports how many were `established`, answered `503 Service Unavailable` (`unavailable`), answered another status (`otherStatuses`), or closed without an answer at the client limit (`closedWithoutAnswer`), then `statusWhileFull` for one more request while they are held and `statusAfterRelease` for one after half of them closed (retried for up to 15 s until 2xx). `overflowAnswered503` is true when tunnels and the request while full got 503. Other guest applications can hold relays, so `established` may read a little fewer than 512. It asserts nothing; it fails with `PRECONDITION_NOT_MET` when no pause has set the proxy. |
| `menu [--open] [--choose TITLE]` | desktop in a VM | Reads the resident application's status-bar menu through its accessibility tree (description, item titles, enabled states); `--open` opens it through the status item's accessibility press, as VoiceOver does, and `--choose` presses the item with that exact title. Works with the window closed. |
| `close-window` | desktop in a VM | Presses the close button of the window titled Posato, which hides a resident application instead of quitting it. |
| `resize-window --width W --height H` | desktop in a VM | Sets the size of the window titled Posato through accessibility and reports the size it took. The application keeps its minimum, 614 points wide, so `--width 400` shows it at that minimum, as the long-text check in the [localization guide](../../docs/development/localization.md) needs. |
| `swipe-back [--cancel]` | desktop in a VM | Swipes right with two fingers over the Posato window, as the trackpad's swipe between pages does: phased scroll events that AppKit's swipe tracking follows. A long first movement completes the swipe; `--cancel` releases it below the threshold. Synthetic events report the whole movement at the start, so progress does not grow as a real trackpad's does. |
| `resources [--seconds N]` | desktop in a VM | Samples the application and its helper for N seconds (default 600): physical footprint, CPU seconds used, and idle wakeups per second from `top`. |
| `update-consent --answer allow\|deny [--timeout-seconds N]` | desktop in a VM | Answer a release build's modal "Check for updates automatically?" alert, which appears once setup completes and on the first open of a replaced install and blocks every click behind it. Waits up to N seconds (default 10) and reports `answered: false` when no alert appears. |
| `flow onboard [--website W] [--skip-access]` | android, linux, windows | Walk first-run onboarding (five steps there, no iCloud step) from whichever step shows to Session: Android answers each system request with its allow button ("Access allowed"), Linux installs the pausing service through `pkexec`, and Windows checks the service the MSI installed ("Pausing service installed"); `--website` adds a first website, and `--skip-access` presses **Not now** on the access step instead, the skip prelude for these targets. The Mac uses `vm onboard`, iOS `first-install*.json`. |
| `flow schedule --name N (--start HH:MM --end HH:MM \| --start-in M [--length L] [--await-start]) [--set S] [--days every\|weekdays\|mon,...,sun] [--off]` | desktop in a VM, simulator, device, android, linux, windows | Add a schedule through the editor. Each time is set in rounds that read the editor's `Starts`/`Ends` label and step only the remaining difference, since the wheels drop a tap now and then; it fails with `ASSERTION_FAILED` when a time does not settle. On the Mac an open wheel takes the page's scroll events, so its arrows and **Done** are pressed through accessibility without scrolling; Android still scrolls to them. A plan the editor refuses, such as one under 15 minutes, fails with `ASSERTION_FAILED` and the editor's reason. `--off` saves it turned off, so a due schedule does not start during the run. `--days` defaults to every day, so a run on any day starts; the editor itself proposes weekdays. The saved row must list the chosen days. In a VM it also reports `scheduleConsent` and, when the Mac has not allowed schedules to start on their own, a `warning`: such a plan never starts by itself. `--start-in M` (`QUALITY-030`) reads the device's own clock (Android, Linux, and Windows are asked; a Mac command already runs in the guest, and the test iPhone keeps the host's zone) and starts the plan at the next whole minute M minutes later, for `--length` minutes (60 by default, 15 or more); `--await-start` returns only about 75 seconds after that start, so a guide's next screen finds the scheduled pause running. On iOS the time picker follows the device's 12- or 24-hour clock: with a 12-hour clock the hour wheel reads 1 to 12 and a third wheel AM or PM, and the picker reads back as "6:00 AM". |
| `flow set --name N [--website D]... [--rename-from OLD] [--make-default] [--window D=P/L\|D=off]... [--budget D=M\|D=off]...` | desktop in a VM, simulator, device, android, linux, windows | Create a pause set with websites from Pause sets and return to the list. Posato accepts two sets with one name, so the command never creates a second set of a name the list already shows. For a set that exists, `--website` opens it and adds only the websites its page does not show yet (`QUALITY-029`; a website below the first screen of a long list is typed again), and without `--website` it only edits the set. `--name` alone for a set that exists refuses with `ALREADY_EXISTS`. `--rename-from OLD` renames the set shown as OLD instead, through its menu (the unnamed first set shows as `My set`); `--website` then adds websites to the renamed set (verified on the desktop and Android). `--make-default` then makes the set named N the default through its menu, also for an existing set; the result reports `isDefault`. A rerun of a rename that already went through changes nothing. Both options are verified on the desktop, Android, and Linux. A set's menu button is `pause_set_menu` (`QUALITY-030`), found with its exact label "More actions for N". An iOS row has no menu button, only the swipe, so on iOS `--make-default` opens the set and uses its page's menu; `--rename-from` is not verified on iOS. `--window D=P/L` (TARGETS-013) sets website D's window rule in the set named N, new or existing, through the row's **Open briefly…** dialog: period P of 30, 60, or 120 minutes and length L of 5, 10, or 15; `D=off` presses **Don't open**. It opens the set on its Websites tab, since a set reopens on the tab it last showed, waits for the row's caption ("Opens every hour for 5 min"), and reports `windows`. It runs on the desktop, Android, and iOS, and opens both dialogs through the row's menu button, `targets_website_menu` (DESIGN-007), matched by that id and the exact label "More actions for D" in one query, so a set named like one of its websites does not lead it to another row. `--budget D=M` (TARGETS-015) sets website D's daily limit through the row's **Daily limit…** dialog (control `targets_daily_limit`, choices `targets_budget_15\|30\|45\|60\|120`, then `action_save_short`), M one of 15, 30, 45, 60, or 120 minutes; `D=off` presses **No limit** (`targets_budget_clear`). A limit replaces the website's Open briefly rule and the reverse, so give one or the other per website. It waits for the row's caption ("Up to 30 min a day", "Up to 1 h a day") and reports `budgets`. On iOS it taps Done first, since right after `--website` the keyboard is still open (verified on the test iPhone). |
| `flow session [--set S] [--minutes 5-59\|60\|120\|240\|480] [--until-end-of-day] [--end-early-after S]` | desktop in a VM, simulator, device, android, linux, windows | Start a manual session from Session setup: choose the set, reveal **Review session** first (a later page scroll could turn the length wheel), tap a quick length (25 and 45 minutes, 1, 2, 4, or 8 hours) or **Until end of day**, or step the minutes from 25, check that Review shows that length or **Until end of day**, and wait for **End session early**. `--end-early-after S` then waits S seconds, presses **End session early** and **End session**, and waits for Session to offer a new session. |
| `monitor` | device | Read what Device Activity monitors for Posato on the test iPhone at the app's last evaluation (`SCHEDULE-007`): `count`, every `activities` name (one per enabled schedule, `app.posato.schedule.cap`, `app.posato.schedule.break` or `app.posato.schedule.break.alternate`), and `breakDeadline`, the epoch second the break's return is registered for. The app writes it to its own data container; the command copies it with `devicectl`. |
| `flow break start\|end [--minutes 5\|10\|15]` | desktop in a VM, linux, windows, simulator, device, android | Take or end the break of the running scheduled pause on Session (`SCHEDULE-007`): `start` presses **Take a break**, waits for "Take a break?", presses the length (by its id, or by its English title such as "5 minutes" in the iOS system alert and the Android dialog), and waits for **End break**; `end` presses **End break** and waits for **Take a break** to return. A disabled **Take a break** (a break already taken, or a manual session in the workspace) fails the press, so read the caption under the actions for the reason. |
| `flow history [--date YYYY-MM-DD --expect kept\|ended\|none] [--clear]` | every target | Read History below the Schedules list (`HISTORY-002`): open Schedules, open History when it is collapsed, and read each week column's label in English. The result reports `weeks`, `empty`, and `recorded` (each recorded day with `kept` or `ended`); `--date` with `--expect` fails with `ASSERTION_FAILED` unless that day reads so. `--clear` presses **Clear history** and its confirmation and waits for the empty caption. History shows only while a schedule or a recorded day exists, so on a device with neither the command fails with `ELEMENT_NOT_FOUND`. |
| `flow whats-new [--expect shown\|absent]` | every target | The "What's new" sheet of `HELP-003`. `shown` (the default) waits for it, keeps a screenshot, reports the features it offers by id, and presses **Continue**; `absent` waits for Session and fails if the sheet appears, as after a patch update or for a version without features on this system. Run it first after installing a newer version over a set-up Posato, since the sheet covers the screen every other flow starts from. |
| `flow icloud link\|remove [--timeout-seconds N] [--destroy-fixture]` | desktop in a VM, device | Open Session's iCloud row, which starts collapsed after every launch, then link to the iCloud workspace, pressing **Check again** while the key is awaited, or remove the workspace, pressing the confirmation's own button and again after a removal that did not finish. A link returns only after the first sync after it has settled: **Remove workspace** can be pressed and the row no longer says Syncing or checks the key. Both wait 900 s unless `--timeout-seconds` says otherwise, since a workspace with a long history can keep that sync or a removal running for several minutes; the result and a `WAIT_TIMEOUT` report `presses` and the row's last state as `row` (`syncing`, `checking key`, `sync did not finish`, `sync completed`, `linked`, or `not linked`). Which buttons are offered is read from the row's buttons, not its sentence. On the test iPhone (`-t device`), which lists only what is on screen, the flow scrolls to the row and to its buttons before each read, so it also works on a compact iPhone; launch with `--system-log` first to keep CloudKit's lines, since the flow keeps no system log there. With `--vm`, the host first reads iCloud Keychain for a link as `vm icloud` does and again after every two minutes without an outcome, runs Resume Data Sync when it is paused, and adds `iCloudKeychain` and `iCloudResumed` to the result, whose `presses` counts the presses of every two-minute wait, also those that ran out, and is reported with a timeout or a refusal too; it stops with `ICLOUD_KEYCHAIN_PAUSED` and the next command when the resume fails or the guest is signed out. A removal needs no key and is not refused for the keychain, but it stalls against a paused keychain, so the host first resumes a paused keychain and runs the removal whether or not that succeeds. A removal in a guest signed in to an Apple Account listed as a [protected fixture](#protected-fixtures) is refused with `REFUSED_WITHOUT_CONFIRMATION` unless `--destroy-fixture` is passed. Each flow, also one that times out, keeps two logs in its own run, which a relayed flow brings to the host under `guest/`: `desktop-app.log`, the output of the instance it drove, which is often empty, and `desktop-system.log`, the guest's unified log since the flow started for `Posato`, its companion `PosatoMacOSSync`, and `cloudd`, where CloudKit's errors are. A flow the host runs in two-minute slices appends each slice's window. |
| `flow folder link\|offer\|done\|join\|remove [--path P] [--clear] [--code C] [--timeout-seconds N]` | desktop in a VM, simulator, device, android, linux, windows | Folder workspace ([ADR 0010](../../docs/decisions/0010-linux-android-and-folder-workspace.md)): `link` chooses the folder at `--path` (pressing the folder chip's **Change** first when another folder is chosen), then presses **Create workspace** in an empty folder (`linked`) or stops at the code step in a folder that holds a workspace (`waitingForCode`), or at the explanation for a copy of a workspace this device removed (`removedCopy`); `offer` presses **Add a device** and returns the pairing code it shows; `done` closes the code; `join` enters `--code` and waits while the app keeps checking for its offer (`linked`, or a refusal such as `expired` or `notFound`); `remove` removes the workspace. `link --clear` starts fresh: it removes a linked workspace, deletes the `Posato` folder that a workspace writes in `--path` (creating `--path` when it is missing), and then links, so a guide's setup always creates a new workspace. It checks the folder first, so a refused `--clear` changes nothing: `--path` must be absolute, and a device linked to an iCloud workspace refuses with `REFUSED_WITHOUT_CONFIRMATION`, since that workspace goes through `flow icloud remove` and its fixture guard. iOS accepts no typed path: on the iPhone `link` presses **Choose folder…** (after **Change**), brings the Files picker to `--path` under On My iPhone from wherever it opens, and presses **Open**. The test iPhone links the driver host's own folder, `PosatoDriverHost`, which is also the only folder `--clear` empties there; the Simulator reports `UNSUPPORTED_ON_TARGET` for `--clear`. Android accepts none either: `link -t android` presses **Choose folder…** (after **Change**), or **Choose the folder again** when a linked workspace keeps a folder stored as a path by Posato 1.6.0, and picks `--path` (under `/sdcard`) in the system folder picker from the top of the phone's storage, then its select button and **Allow**. |
| `flow export --over-earlier` | linux | Keep the earlier export in `/tmp/posato-transfer` and type its name without `.posato` into the GTK chooser, which approves it as a new file. Posato must ask again with the full name instead of replacing the earlier file; the command captures `asked-again`, presses Escape twice to cancel whatever asks, and fails with `ASSERTION_FAILED` unless the earlier file's SHA-256 is unchanged. Change the pause sets between the two exports, so a silent replace would change the file. |
| `flow export [--out PATH] [--code]` | android, device, linux, desktop in a VM | Export the pause sets from Pause sets' menu, keep the file in the run's evidence as `transfer/Posato pause sets.posato` (reported as `file`), and copy it to `--out`; `--code` turns on **Protect with a code** and returns the code. Android saves in `Documents` through the document picker, brought there through this phone's storage from wherever it opens, and pulls the file with `adb`. The iPhone saves through the share sheet's **Save to Files** (its own extension, `com.apple.DocumentManagerUICore.SaveToFiles`) into the driver host's folder under **On My iPhone**: the command installs the driver host, whose Info.plist declares file sharing, resets its `Documents` to a single note (Files hides an empty app folder and would ask to replace an older export), and copies the file out with `devicectl`. Linux types the path into the GTK chooser's name field and reads the file with `linux exec`. On a Mac the command runs in the guest, so the file comes back with the run's `guest/` evidence; the save panel runs in a separate service that keys do not reach, so its Where menu moves it to the home folder (no privacy consent needed to read there) and **Save** is pressed through accessibility. A saved file is proven by **Exported** with a code and by the dialog closing without one. The Simulator reports `UNSUPPORTED_ON_TARGET`. |
| `flow import --file PATH [--code C] [--mode combine\|separate\|replace] [--turn-on]` | android, device, linux, desktop in a VM | Place `--file` where the picker reaches it (`Documents` on Android, the driver host's folder on the iPhone, `/tmp/posato-transfer` in the Linux clone, the home folder on a Mac), choose it from **Import…**, enter `--code` for a protected file, choose the mode, and return the review's `preview` and the `result`; `--turn-on` then presses **Turn on imported schedules**. Linux opens the GTK chooser's location field with Ctrl+L and types the path, pressing Return again while a completion list kept the first. On a Mac `--file` is a path in the guest, put there first with `vm push`; the open panel's file row is clicked at its centre, since it takes no accessibility selection. A refused import (over a limit, or a replace during a pause that uses what it removes) returns `refused: true` with the reason and presses **Cancel**. |
| `store capture --locale L --out DIR [--prepare]` | simulator | Capture the four App Store screenshots of the store locale `docs/store/L` (`01-paused-websites`, `02-session-duration`, `03-schedules`, `04-about-posato`) into `DIR` as RGB PNGs without an alpha channel, re-encoded in the tool, so no `ffmpeg` is needed; the `simctl` originals stay in the run's `store-raw/`. `L/capture.json` gives the `-AppleLanguages` and `-AppleLocale` values, the schedule name, and an optional name for the first set. The command sets Dark Mode, launches Posato in that language, overrides the status bar with the current time, battery 100, and three Wi-Fi bars, presses only control ids (`pause_set_row`, `nav_schedules`, `about_title`, and so on), so it works in every language, and clears the override even after a failure. `--prepare` first resets Posato and, in English with a 24-hour clock (`en_GB`), skips onboarding, adds `news.example, social.example, video.example` to the first set, renames it when `setName` is given, and adds the weekday 09:00-12:00 schedule with `flow schedule`'s editor path. Run it on a small Simulator such as iPhone 16e with `--out build/verification/...` for a narrow pass that shows truncated translations. The recipe is in [`docs/store/en-US/listing.md`](../../docs/store/en-US/listing.md#capture-recipe). |
| `guide capture --guide DIR [--language L,...] [--screen ID]... [--out DIR] [--skip-setup]` | desktop in a VM, simulator, device, android, linux, windows | Capture a help guide's screens with numbered tap markers in each shipped language; see [Guide screenshots](#guide-screenshots). |
| `relay [--line L]... [--linux] [--windows] [--android SERIAL]... [--interval-seconds 3] [--duration-seconds 1800]` | host | Stands in for a folder synchronization service: every round copies each device's new, changed, and deleted files under its own `PosatoSync` folder to the host hub `build/verification/sync-folder` and then to every other device. Mac guests are reached through `tart exec`, the Linux and Windows clones through their host-side shared directories, and an emulator through `adb shell`; a device that does not answer joins again in a later round. A second relay refuses with `ALREADY_RUNNING`. Run it detached (in its own session) for a whole scenario. |
| `vm create\|sync\|destroy [--line primary\|peer\|legacy\|ventura] [--allow-low-disk] [--wait-minutes N]` | desktop in a VM | Clone the line's golden Tart VM, boot it headless, and copy the driver and, when one is staged, the development package onto its disk, so a clone for a notarized candidate needs no build; recopy; shut down from inside and delete. `create` refuses below 20 GB free with `DISK_SPACE_LOW` unless `--allow-low-disk`, which reports the shortage as `diskSpaceWarning`; it also reports `iCloudKeychain` and, when the clone's keychain was paused, resumes it and reports `iCloudResumed: true` once it syncs again, or `iCloudResumeError` when the resume failed (a later clone can pause it again, so resume every clone once all have booted); `destroy` refuses a running guest whose database shows a linked iCloud workspace (`WORKSPACE_LINKED`) unless `--keep-workspace`; a stopped guest or an unreadable database is not checked. `create` takes a machine-wide lock from its check of Tart's VMs until the clone runs, so two sessions creating one line at once get one clone and one refusal. `create --wait-minutes N` waits up to N minutes, polling every 30 s, only while what blocks is in use: a running golden VM or guest, or a clone whose creating process lives; a stopped clone left by an exited creator is refused at once, naming it. A refusal reports `waitedMs`. See [Tart VMs](#tart-vms). |
| `vm leases` | host | Lists each line's clone with `state` `free`, `held` (running, or its creating worktree still exists), or `stale` (stopped, with its worktree gone or no recorded owner), the owner's worktree, run, and time, and how many guests run. A stale clone is only reported. Only its creator destroys it, or a coordinating session after `vm leases` and the refusal both show that the creating process has exited and its worktree is gone. |
| `vm icloud [--line] [--resume]` | desktop in a VM | Read iCloud Keychain's state from System Settings (`syncing`, `unknown`; exit 3 `ICLOUD_KEYCHAIN_PAUSED` when paused, signed out, or `needs-attention`: the connect alert shows, or `vm onboard` met it in this clone, so the golden VM's account needs renewing); `--resume` runs Resume Data Sync and answers its dialogs, including a picker-bypass request over the screen and "This Mac can't connect to iCloud" over the password sheet (Later). |
| `vm vnc-hold [--line]` | desktop in a VM | Hold one idle VNC connection to the VM until it stops or its VNC server closes the connection. `vm create` and `vm boot` start it in the background by themselves and report `vncHold: started`, or `skipped` without an installed driver; it logs to `~/.tart/posato-control/<clone>/vnc-hold.log`. Virtualization's VNC server can crash Tart when a client connects after a few minutes without one, and the driver connects afresh for every capture. Run it by hand for a clone booted before this command existed. |
| `vm clock --set YYYY-MM-DDTHH:MM \| --network [--line]` | desktop in a VM | Move the macOS guest's clock for a check that needs time to pass, such as a schedule's end or a History day becoming final: `--set` turns network time off and sets the guest's local time with the guest administrator password, `--network` turns network time back on and syncs at once. Reports `guestTime`. Posato records some state by date and only moves it forward, so run `--network` before the clone is destroyed, and destroy a clone whose clock moved instead of reusing it. |
| `vm dialogs [--line]` | desktop in a VM | List the open system dialogs by the process that owns each window, which recognized text cannot tell apart: `admin` (SecurityAgent), `gatekeeper`, `system-alert`, `accessibility`, and `notification` banners. Check it before answering an administrator prompt; a Background Items notice also says "allow this". |
| `vm onboard [--line] [--timeout-seconds N] [--allow-schedules]` | desktop in a VM (host command) | Launch the package in a fresh clone and finish first-run onboarding with the helper: runs `mac-unified-onboarding-desktop.json` in the guest and answers the Login Items and administrator prompts over VNC, and puts off **This Mac can't connect to iCloud** with Later, reporting it as `goldenAccountNeedsAttention` and marking the clone so that its iCloud commands refuse, until the window reports **This Mac is ready.**, then finishes a background approval the overview still asks for. It reports `scheduleConsent`, read from Posato's user defaults. Setup records the consent to start schedules on their own from 1.2 on, but one 1.3.0 test clone still read it as off (`RELEASE-006`, cause `open`); `--allow-schedules` taps **Allow schedules to start on this Mac** on Schedules when it is false. `vm prompt background` and `toggle` leave a switch whose knob already sits on the right alone, since a click flips it. About 1.5 minutes. |
| `vm prompt <kind> [--line] [--row text]` | desktop in a VM | Answer a system dialog over VNC: `admin`, `background`, `toggle`, `account-password`, `mac-password`, `device-passcode`, `gatekeeper`, `picker-bypass`, `icloud-later`, `automation-allow`, `automation-deny`, `keep-safari`. |
| `vm install --dmg file [--line] [--replace] [--app-label Posato] [--applications-label /Applications]` | desktop in a VM | Install a notarized candidate as a person would and drive it from then on; `--replace` first moves an installed release to the Trash. See [Candidates](#notarized-candidates). |
| `vm click\|press\|screenshot [--line]` | desktop in a VM | Click recognized text, press a key or chord, or capture the whole guest screen. |
| `vm text [--line] [--contains text]` | desktop in a VM | Print the recognized screen text, top to bottom, with positions; read dialogs this way instead of viewing screenshots. |
| `vm wait-text --text text [--line] [--exact] [--absent] [--timeout-seconds]` | desktop in a VM | Wait until recognized text appears or, with `--absent`, disappears. |
| `vm scroll --text text [--clicks N] [--line]` | desktop in a VM | Turn the mouse wheel over recognized text, positive `N` down and negative up, for Compose scroll areas that `scrollTo` cannot move, such as This Mac options below the window edge. |
| `vm allow-notifications [--line] [--timeout-seconds]` | desktop in a VM | Allow the application's notification permission banner: rests the pointer on it so macOS shows Allow, clicks Allow, and waits for the banner to go. |
| `vm network --state off\|on [--line]` | desktop in a VM | Disable or enable every network service in the guest with the guest administrator password, for offline and reconnection runs; `tart exec` keeps working while the guest is offline. It fails unless every service reaches the requested state; `on` enables all services, not only those it disabled, and the address returns a few seconds later. Never touches the host. |
| `vm sync-fixture status\|stats\|delete-zone\|checkpoint [--line]` | desktop in a VM | Run a verification seam of a `--verification-seams` package: quit Posato in the guest, then run it with `--posato-verification`. Every action needs the line's clone running, and every action but `status` needs it signed in to the test Apple Account, which a clone of the golden image is without onboarding; without a running clone it stops with `VM_UNAVAILABLE` and names the missing or stopped clone, so run `delete-zone` before `vm destroy`, or in a new clone. `status` reports whether the Mac is local-only and the zone's anchor as `present`, `absent`, or `zone-absent`. `stats`, read only, reads the zone's changes from no token to the end, 100 a page, as a fresh link or removal does, and reports `changes` (what that read returns), `pages`, `liveRecords` with `liveAnchors`, `liveBundles`, and `liveOthers`, and `deleted`, the deletions CloudKit reports to a fresh token, with `checkedAt`; `zone-absent` when there is no zone. It needs the Mac local-only and the guest signed in to the test account alone, and the companion refuses it outside Development as it refuses deletion. Run it before and after an iCloud verification and cite both counts. `delete-zone` deletes the test Apple Account's Posato zone (`SYNC-021`) and refuses unless every other Tart VM is a stopped golden image (the macOS lines' configured goldens, and the Linux and Windows goldens under their configured or default names), so another clone or any running VM blocks it, the guest is signed in to `posato.vm.accountKeychainAccount` alone, and status reads local-only with no anchor; the companion also refuses outside Development and with a Developer ID signature. It reports `zone-deleted`, or `zone-already-absent` when there was no zone, with `checkedAt` and a conservative `nextLinkNotBefore` 15 minutes later in both cases. `checkpoint` (bounded join, phase 2a) needs the clone linked to the workspace: the companion must first answer that it runs in Development with a Development signature for the signed-in account, then the app, under its synchronization lock, authors one change when this process has not authored, publishes, reads the changes to the end, seals a checkpoint at that revision, and saves its chunks, the head under today's name last. It reports `checkpoint-saved` with `chunks`, `bytes`, `authors`, and `checkedAt`. |
| `vm network --service name --action create\|enable\|disable\|remove [--device en0] [--line]` | desktop in a VM | Create a network service on a hardware port, enable or disable it, or remove it, with the guest administrator password, for primary-service change runs such as a session whose service disappears. It fails unless the listing afterwards shows the requested state. Never touches the host. |
| `vm network --service name --action show-bypass \| --bypass-domains a,b \| --bypass-empty \| --bypass-absent [--line]` | desktop in a VM | Read one service's proxy bypass domains, set them in order, clear them, or remove the `ExceptionsList` key, with the guest administrator password, for proxy-exception runs. It fails unless the list read afterwards is the requested one. `--bypass-empty` stores an empty list; `--bypass-absent` removes the key with `scutil --prefs` and checks that it is gone. Never touches the host. |
| `vm exec --script text [--line]` | desktop in a VM | Run the script text itself (`/bin/sh -c`, such as `--script 'pgrep -l java'`; not a host file path, which exits 127) as the logged-in guest user and return its exit code and output, for checks the application interface cannot show, such as whether a process accepts a Java attach. Copy a file first with `vm push` to run it. |
| `vm push --from file --to path [--executable] [--line]` | desktop in a VM | Copy one host file of at most 64 MiB to a path relative to the guest user's home, such as a verification probe, and fail unless its SHA-256 in the guest matches. |
| `vm kill --process helper\|daemon [--line]` | desktop in a VM | Kill the session helper, or the proxy-settings daemon with the guest administrator password, with SIGKILL, for crash and restore runs; launchd restarts the daemon. It fails when no such process runs. |
| `vm stall --process helper\|daemon --seconds N [--line]` | desktop in a VM | Stop the session helper, or the proxy-settings daemon, with SIGSTOP for 1 to 60 seconds, then resume it with SIGCONT (the daemon with the guest administrator password), for runs where it answers late as on a busy Mac. It returns after the resume and fails when no such process runs. |
| `vm type --text T \| --secret admin\|account\|phone [--strip-prefix P] [--line]` | desktop in a VM | Type text, or a Keychain secret without echoing it, into the focused guest field. |
| `vm boot\|shutdown [--line]` | desktop in a VM | Boot the line's existing VM without cloning (to prepare a golden image under the clone's name), or shut it down from inside and keep it; `forced` reports a fallback to `tart stop`. |
| `vm drag --from label --to label [--from-index n] [--to-index n] [--line]` | desktop in a VM | Drag one recognized label onto another, such as an application onto the Applications link. |

### Element queries

`snapshot`, `find`, `tap`, `type`, and `wait` share these options, and
scenario steps use the same keys in a `query` object:

| Option | Key | Matches |
| --- | --- | --- |
| `--id` | `id` | A Posato control's catalog key, such as `action_new_set`: the accessibility identifier on iOS and the resource id on Android (both a Compose `testTag`; on Android each tagged control turns its tag into the resource id itself, so the buttons of dialogs and menus, which are windows of their own, carry it too), and on the desktop the button's accessibility description, which Posato publishes only where `~/.posato-control-ids` exists. `launch` creates that file in the guest, so a release build never has a screen reader announce the key. Native iOS alerts carry no identifier; flows press their buttons by English title. |
| `--text` | `text` | Exact label, value, or placeholder. |
| `--text-contains` | `textContains` | Substring of the label or value. |
| `--role` | `role` | `button`, `textField`, `text`, `group`, `window`, `progress`, `other`, `any`. |
| `--index` | `index` | The nth match, 0-based. |
| `--path` | `path` | Desktop accessibility path from a previous snapshot, e.g. `0/0/0/0/9/2`. |
| `--within-text` + `--within-role` | `within` | Scope: the nearest ancestor with the given role of the element carrying the text; the query then matches inside that scope. Works where the platform exposes containers (desktop rows). |
| — | `scope` | iOS only: `springboard` addresses system dialogs and sheets (Screen Time consent, the passcode keypad) without activating SpringBoard; a bundle identifier such as `com.apple.mobilesafari` addresses that application's tree, for example a Screen Time shield or a blocked page. |
| `--near-text` + `--near-role` | `near` | Prefer the match closest to the element carrying the text, with vertical distance weighted three times, so a control on the anchor's row wins over the neighbouring row; `index` then picks farther matches. Works on every target, including iOS lists whose rows expose no container. |

Example: open a website's menu with
`--id targets_website_menu --text "More actions for example.com" --role button`,
then choose `--id action_remove --role button`. Website add/search/edit surfaces each expose
one text field, so use `--role textField` after selecting the surface.
Nested Websites / Apps tabs include counts in their labels; select with
`--text-contains Websites --role button`, not a hardcoded count.

Desktop buttons expose labels; fields may expose only their value. On iOS
an identifier stays in the tree while its control is hidden under the bottom
bar, so `scrollTo` (a flow's reveal) scrolls until the element is hittable
and ends above the bar, and after three pans accepts an on-screen element
that never reports itself hittable or still reaches under the bar. On iOS a focused field may append its value to its
label. Avoid selectors tied to the complete dynamic label. Desktop taps use
accessibility actions without explicit activation. Typing, key presses, and
`scrollTo` bring the tracked window forward: native verification found that
per-process key delivery alone did not populate the background Compose field.
The helper's non-inspectable picker also needs foreground delivery. Keep the
Mac unlocked and avoid competing foreground automation during input.

### Process targeting (desktop only)

`snapshot`, `find`, `tap`, `type`, `press`, `wait`, and `screenshot` accept
`--process <name|pid>`, which addresses another process inside the staged
`Posato.app` instead of the tracked application. The name is an executable file
name, for example `PosatoMacOSHelper`. Without the option nothing changes.

Resolution is deliberately narrow. The tracked application must be running,
and only a process whose executable resolves inside the staged bundle — after
symbolic links are followed — can be addressed. A name that matches several
processes resolves to the one of them that owns a visible window, when exactly
one does: a Mac with the helper enabled, a release build always, keeps a
session helper running, and the picker starts a second `PosatoMacOSHelper`
beside it (`QUALITY-019`). A pid outside the bundle, a name that matches
nothing, and a shared name when none of its processes owns a window or more
than one does, are refused with `PROCESS_NOT_ALLOWED` and exit code 3; the
detail names the pids and the hint lists what is addressable. `run
--scenario` has no selector: scenarios stay on the tracked application. On
the Simulator and the device the option is
`UNSUPPORTED_ON_TARGET`, because those targets address the app by bundle
identifier and have no pid path.

The macOS helper is the reason this exists, and it also shows the limit
(`observed`, 2026-09-04). The helper presents its open panel with
`NSOpenPanel.runModal()` and never runs an `NSApplication` event loop, so it
owns a real window while exposing no accessibility server. Consequences:

- `snapshot` and `find` on it fail with `PROCESS_NOT_INSPECTABLE` rather than
  returning an empty tree, so an absent element is never mistaken for an
  absent window.
- `press` and `type` still reach it. When the addressed process answers
  accessibility requests the events are posted to it directly, exactly as
  before; when it does not, the bridge brings that process forward and posts
  to the session tap instead. The activation is why the events land in the
  window you addressed and nowhere else, and a process that cannot be brought
  forward is refused rather than typed into blindly.
- `type` with `--process` and no element query types into whatever that
  process has focused. This is the only way into a window with no tree.
- `wait --process <name>` with no query waits on that process's window:
  `--for exists` is the readiness gate after the action that opens it, and
  `--for absent` asserts it closed, which a process that exited also satisfies.
  While a second helper runs, the name means the one with the panel, so
  `exists` waits for the picker's window and `absent` holds once it closes,
  whether the picker helper has exited yet or not.
  A selector that never resolved, a misspelled name for instance, is
  indistinguishable from one that exited and so satisfies `absent` at once;
  assert `exists` first when the point is that a window was there and went away.
  Every other `--for` state is refused as `USAGE`, because the tree-based states
  would answer from an empty query instead of observing the window.
- `screenshot --process <name>` captures that process's largest window at any
  window layer, so a panel above the application window is captured; without
  the selector the tracked application is still captured at layer 0.

### Snapshot node

```json
{ "role": "button", "id": null, "label": "Add", "value": null, "enabled": true, "focused": false,
  "frame": { "x": 128, "y": 561, "w": 133, "h": 40 }, "platformRole": "AXButton", "path": "0/0/0/0/9/2", "children": [] }
```

### Scenario file

```json
{
  "version": 1,
  "launch": { "terminateExisting": true, "fresh": false, "arguments": [], "environment": {}, "skip": false },
  "defaults": { "timeoutSeconds": 10 },
  "onFailure": { "screenshot": true, "snapshot": true },
  "continueOnFailure": false,
  "steps": [
    { "name": "ready", "action": "waitFor", "state": "exists", "query": { "text": "Pause sets", "role": "button" }, "timeoutSeconds": 30 },
    { "name": "open-pause-sets", "action": "tap", "query": { "text": "Pause sets", "role": "button" } },
    { "name": "open-first-set", "action": "tap", "query": { "textContains": "My set", "role": "button" } },
    { "name": "targets-ready", "action": "waitFor", "state": "exists", "query": { "text": "Search" }, "timeoutSeconds": 30 },
    { "name": "enter-domain", "action": "type", "query": { "role": "textField" }, "text": "example.com", "clear": true, "submit": true },
    { "name": "finish-adding", "action": "tap", "query": { "text": "Done", "role": "button" } },
    { "name": "row-visible", "action": "scrollTo", "query": { "text": "example.com", "role": "text", "within": { "text": "Saved websites", "role": "group" } } },
    { "name": "after-add", "action": "screenshot" },
    { "name": "after-add", "action": "snapshot" }
  ]
}
```

The shell accounts for the software keyboard. Batch Add / Return keeps focus
for the next entry; tap Done to hide the keyboard and restore iOS bottom
navigation. Search / Back to adding and category changes also clear focus.
Rejected text stays editable and does not require a relaunch.

Actions: `waitFor` (`exists`, `absent`, `enabled`, `disabled`, `settled`),
`precondition` (a `waitFor` that fails with `PRECONDITION_NOT_MET` and its `text` as the remedy, for the
state a scenario starts from, such as no active session or no set an earlier run left behind), `tap` (`repeat`
taps the element, located once, that many times with `seconds` between taps; not on iOS), `type` (`text`, `clear`, `submit`), `press` (`key`, `modifiers`),
`assert`, `screenshot`, `snapshot` (`query`, `maxDepth`), `sleep`
(`seconds`), `scrollTo`, `orient` (`orientation`; iOS only), `appearance`
(`appearance`: `light` or `dark`, or none to read it; iOS only, attaches
`appearance-<index>.json` with the mode before and after), `terminate`, and
`relaunch`. `openURL` (`url`) opens a link on iOS and Android, as a message or a camera scan does. iOS only: `launchApp` (`bundleId`, brought forward without being
terminated), `terminateApp` (`bundleId`, ended if it runs, for example Safari
before `openURL`, because the first page an already running Safari opens after
a website pause ends can hang), `sleepUntil` (`atEpochMs`: waits for that
instant on the device clock; each iOS step result carries `startedAtEpochMs`),
`probeURL` (`url`, `text`: one fresh load in a new Safari process with a
cache-busting `probe` query; the result's `observed` is `blocked` for Safari's
restricted page, `open` when `text` appears, or `none`, with the load start in
`observedAtEpochMs`; `retries` reloads at once, in a fresh Safari process, a
load that showed nothing within the step's timeout, and the result's
`probeRetries` counts those loads; the observation never fails the step, so a timed probe
series reads every result), and `pressKeys` (`secret`: the name
`devicePasscode`; the host reads the value from the configured Keychain item
and passes it only through the test runner environment, and key-tap lines are
removed from the xcodebuild log; when the keypad's keys are not in the
accessibility tree, the driver finds the standard 3 x 4 keypad in a fresh
screenshot and taps each key at its measured position through SpringBoard, and
those coordinate-tap lines are removed too (the run's `.xcresult` bundle under
the ignored `build/verification/` keeps XCTest's own activity log, key and
coordinate taps included, unredacted). On the test iPhone (iOS 26.5) the
Screen Time "Enter iPhone Passcode" keypad is readable in Dark appearance and
unreadable in Light, so Light takes the screenshot path. The measured
geometry is the test iPhone's 375 x 812 pt keypad; on another screen size an
unreadable keypad may go unfound. An optional `pressKeys` passes only when no
keypad is found; a keypad it cannot type, or one
still on screen 10 s after typing, fails the step), `swipeBack`, the system back gesture:
a drag from the leading screen edge most of the way across, `swipeLeft` (`query`), a quick swipe
toward the leading edge across the matched element, which reveals a list row's swipe actions, `swipeDown`
(`query`), a drag from the matched element to the foot of the screen, which pulls a system sheet down by its title or
grabber, and
`adjustWheels` (`values`, optional `query`), which turns a system picker's wheels to the given values,
first wheel first, within the matched element or the first picker on screen; tap a compact time picker
first to open its wheels, and tap the element with id `PopoverDismissRegion` to close them. `clock` (`text`: `network` or a local `YYYY-MM-DDTHH:MM`; device) drives Settings > General > Date & Time as the `clock` command describes, under the same check: the host refuses the whole scenario with `USAGE` when a step's time is a week or more from the host's clock, and reports its reading as JSON in `observed`, with the Settings screenshots as the step's artifacts. Any step can set `optional: true`: a missing
element or a wait timeout then passes, for surfaces that appear only on some
paths such as a Face ID retry. It means "this surface may not appear", not "skip it when it misbehaves": a step that found its surface and then failed still fails. An optional iOS system step (a `springboard` query, `pressKeys`) on another target is such a miss, so a fixture shared by the Mac and the iPhone can answer the iPhone's sheets. On iOS a pending system sheet belongs to the
running app, and activating the app for a new driver run dismisses it, so a
consent flow must stay inside one scenario (see
`fixtures/scenarios/screen-time-consent.json`).

A scenario starts or activates Posato before its first step unless
`launch.skip` is `true`. A check of what a closed Posato leaves in force, such
as a scheduled pause the monitor extension started, sets it and drives only
other applications.

`scrollTo` performs native scrolling on both hosts, not an existence check.
It chooses the largest visible scroll area in the requested scope, moves
toward the end, reverses when visible content stops changing, and stops at the
timeout or attempt bound. A matching row must be inside the viewport. Use
`query.within: {"text":"Saved websites","role":"group"}` for website rows,
including on iOS where the outer Compose scroll wrapper spans the whole screen.
On compact Session (iPhone 13 mini), that wrapper fills the window and does
not move the inner vertical scroll; `scrollTo` then swipes the screen instead
of dragging the wrapper. Session's sync row (iCloud or Folder sync) and the Mac-only This Mac row are
initially collapsed. Tap the row by its id, `session_sync_row` or
`mac_setup_row` (`QUALITY-030`), before addressing its actions, then
unscoped `scrollTo` for the offscreen action. The row's label still reads
"iCloud, <status>" or "Folder sync, <status>" for flows that read the status. The
[sync recipe](../../.agents/skills/verify-posato/features/sync.md) has the
compact-iPhone sequence; the
[Session recipe](../../.agents/skills/verify-posato/features/sessions.md)
covers explicit helper checks.
`scrollTo` reports reached only when the element's centre is on screen, so
a following tap lands on the element and not on a bar clipping its edge.
Visibility does not require static row text to be individually tappable.
When `scrollTo` fails on a collapsed row's actions, check whether the
section is expanded: a failure snapshot showing only the `iCloud,` header
and none of its actions is the signature of a still-collapsed section,
so expand it first and retry before assuming scrolling cannot reach them.
The 50-row fixture allows 60 seconds per step; cleanup allows 90 seconds for
finding the first row from an arbitrary retained scroll position. Desktop pointer and wheel
events are sent through the session event tap only after validating the
tracked process and bringing its window forward; losing the foreground is
a refusal. Coordinates come from the current accessibility bounds, never
hardcoded screen positions. Read-only find/wait/snapshot do not scroll.

On Android, Linux, and Windows, `scrollTo` scrolls the page as a person
would until the element is in view: Android swipes the screen; Linux turns
the mouse wheel with `xdotool` over the center of the largest named scroll
pane in the query's `within` scope, else in the whole tree, else over the
window's center; Windows brings Posato's window forward and does the same
with a wheel event at bounds from the Java Access Bridge. Compose lazy
lists publish only the rows they compose, and a tap there is the element's
accessibility action. On Linux and Windows the element counts as reached
once all of it is inside the page, 48 pixels clear of its top and foot for
a guide marker, or once the page stops at either end with part of it in
view. Their
scroll bars' accessible values would scroll without a pointer, but on Linux
setting one crashes Posato's JVM in java-atk-wrapper, and the Java Access
Bridge has no way to set one. On these three targets `scrollTo` gives up
once the page stops changing in both directions, before its timeout, so it
is not a wait: `waitFor` a row that appears late first.

`launch.fresh` resets application state, so the app opens on the first-install
flow instead of `Session`. `terminateExisting: true` (the
scenario default) restarts the app; false reuses it. A failed step records
`failure-<index>-screenshot.png` and `failure-<index>-snapshot.json`. A failed
`run` names the step in its error message by its 0-based index, name, and
action, writes every step's result to `run-result.json` in the run directory,
and names that file and the step's evidence in the hint.

Canonical scenarios in `fixtures/scenarios/`:

- `first-install.json` / `first-install-skip.json`: the six-step first-run
  flow of the Mac and iOS on a fresh database (`launch --fresh` or `reset`),
  full and skip variants. Run the skip variant as a prelude before any older
  recipe after a fresh launch or reset; older recipes assume the app opens on
  `Session`. Linux, Windows, and Android have no iCloud step and use `flow
  onboard --skip-access` instead.
- `onboarding-deferred-access-<mac|ios|linux|android|windows>.json`: defer
  access on the permission step and assert each platform's Summary notice
  and device noun.
- `website-edit.json`: short-list editor/keyboard regression, draft retention,
  cancellation, saved edit and cleanup read back after real relaunches. Reserve
  `edit-proof.example` and `changed-proof.example` before running.
- add-website and remove-website (including desktop variants) use inline Add,
  Done, real scrolling, and row menus.
- `website-row-menu-ios.json` and `website-row-menu-desktop.json` open Edit,
  Open briefly…, and Daily limit… through a website row's menu button
  (`targets_website_menu`) and remove a row with it, on a set named `Menu`
  with `example.com` and `news.example`; the iOS variant also swipes a row
  open and checks that the menu closes it. The desktop variant runs with
  `-t android`, `-t linux`, and `-t windows` too.
- website-batch-list adds 50 synthetic domains plus duplicate/invalid input,
  tests both list ends, search, and draft retention. Its cleanup companion
  removes those 50 domains through UI. Reserve these names before running.
- session-start variants select 25 minutes and use the real review/start path.
- session-early-end relaunches before verifying and ending the active session.
- session-expiry variants select a real five-minute duration with arrow
  buttons, await natural expiry, then remove the fixture website.

Read the maintained [.agents/skills/verify-posato](../../.agents/skills/verify-posato/SKILL.md)
and its feature map for exact setup, native picker limits, and cleanup.

### Guide screenshots

`guide capture` makes the screenshots of one help guide on one target, in
every shipped language, with a numbered marker on each control the guide
asks the reader to press (`QUALITY-029`). It reads the guide's source in
the `HELP-001` format, described in `docs/help/README.md`: the guide's
directory holds a file per platform (`mac.md`, `iphone.md`, `android.md`,
`linux.md`, `windows.md`), and the YAML front matter of that file lists
the screens. The command picks the file of the target's platform.
`fixtures/guides/daily-limit/` is the driver's sample of the format for
every platform.

```shell
posato-control guide capture -t android --udid <serial> --guide docs/help/en/guides/daily-limit --language en,pl
posato-control guide capture -t desktop --vm primary --guide tools/posato-control/fixtures/guides/daily-limit --out <dir>
```

Each screen becomes `<language>/<guide>/<platform>/<screen>.png` under
`--out`, the layout of `docs/help/screenshots/`. Without `--out` the
images stay in the run directory under `guide-screenshots/`. `--screen ID`
takes only the named screens, `--language` only the named languages (the
default is every shipped language), and `--guide -` reads the platform
file from standard input, with the guide named by `--guide-id`.

- Start from a set-up Posato with no data, as `docs/help/README.md`
  requires: `launch --fresh` and `flow onboard` on the target.
- Before a screen the command runs the `setup` commands that no earlier
  screen ran, in English, each as a run of its own under `setup/` in the
  run directory. A command an earlier screen ran is not run again, and
  `flow set` for a set that exists adds only the websites it lacks, so a
  later screen can repeat the set with a `--budget`. `--skip-setup` leaves
  setup out, for a rerun on the state an earlier run made.
- For each language the command launches Posato again in it (`launch
  --language`), waits for the window to show content, runs the screen's
  `reach` steps from the screen the application opens on, and after a
  second and a half captures the screen and its accessibility tree.
- A screen with a `gap` is not captured. The envelope lists it under
  `gaps` with its text.
- Each marker's `query` must match exactly one element. None fails with
  `ELEMENT_NOT_FOUND` and more than one with `ELEMENT_AMBIGUOUS`, naming
  the screen and the tree kept in `guide-trees/`. Two matches with the
  same bounds count as one, because Compose can publish a control twice.
- Queries use ids, or the synthetic data the setup typed, such as
  `example.com` or the set name `Work`, never translated text. A website
  row's menu button is `targets_website_menu` with the row's domain in its
  label (`id: targets_website_menu, textContains: example.com, role: button`).
- The Mac capture is Posato's window, and the markers follow its tree's
  bounds at the window's scale. The phones capture the whole screen: iOS
  bounds are points, Android bounds are pixels. The Linux and Windows
  guests capture their whole screen, and the command crops it to Posato's
  window, without the invisible border of a maximized Windows window. On
  Linux, java-atk-wrapper counts each element's parent offset twice, so the
  guest helper undoes it from the window down before any frame reaches the
  driver (`observed` 2026-12-15).
- The Windows clone image shows a OneDrive backup reminder over the
  bottom right of the screen. It outlives OneDrive's processes, and the
  guest agent's UI Automation does not reach it, so it can cover a marked
  control, and such an image must not be published. `QUALITY-030` removes
  the reminder from the golden image.
- A `tap` marker is a ring around the element with its number in a badge
  on the top left corner, in the brand board's Clay with a white edge. A
  `swipeLeft` marker adds an arrow pointing left across the element.
  `DESIGN.md` sets the style under "Help and what's new".
- An element whose center lies outside the captured image, such as a
  control below the first screen of a long page, fails with
  `ELEMENT_NOT_FOUND` and writes no image: the screen's `reach` must end
  with the control in view. The check knows the image's bounds only, so a
  system window drawn over Posato still needs a look at the image.
- A run that captured another language ends by launching Posato in
  English, because the Mac and Android keep a per-app language and the
  flows that follow read English labels.
- With `--vm` the relay sends the guide's `mac.md` over standard input.
  The guest's JDK, shared from the host, cannot load the font library that
  draws the badges' numbers, so the guest leaves each capture's markers in
  `<screen>.markers.json` and the host draws them after the run directory
  is copied back. When the run succeeds, the host copies the images it
  took to `--out`; images an earlier run with the same `--run-id` left in
  the run directory stay there. A relayed command ends after 30 minutes,
  so in a VM capture a few languages per run rather than all six.

## Tart VMs

`-t desktop --vm primary|peer|legacy|ventura` runs a desktop command inside a Tart guest: the
host forwards it to the guest's own copy of the driver through `tart exec`,
which runs in the logged-in user's Aqua session, sends a scenario file (or,
for `--scenario -`, the host's own standard input) on standard input, and copies the guest's run directory to
`<run>/guest/` in the host's run directory, together with the command's envelope as `envelope.json`, the evidence of
commands such as `observe` that write no other file. `build` stays on the host; follow it
with `vm sync`. A command that starts the development package (`launch`, `run` unless its scenario sets `launch.skip`,
`flow`, `vm onboard`, and `tap`, `type`, `press`, `wait`, and `update-consent`, which launch Posato when it is not
running; `type` and `wait` with `--process` and no element query are exempt) refuses with `PACKAGE_OUTDATED` when the host staged another package than the one the
last `vm sync` copied; the guest records that package, because every worktree shares a line's clone. Every `--vm`
command and `vm onboard` also refuse with `TOOL_OUTDATED` when the guest's driver (distribution and bridge) is
not the one this worktree would sync, so a rebuilt `installDist` needs `vm sync` before it applies; a scenario travels over
standard input, so an edited fixture needs none. The one-time setup of the golden VMs, device registration,
test Apple Account, and Keychain items is in
[the unattended verification guide](../../docs/development/unattended-verification.md).

- `vm create` refuses while the line's golden VM runs (a golden VM and its
  clone share a provisioning identity, and running both re-identifies one) or
  when two guests already run. Clone names are shared by every worktree on the
  machine, so `vm create` records the creating worktree, run, time, and
  process in `posato-owner.json` inside the clone's Tart directory, which
  `vm destroy` (or `tart delete`) removes with the clone. A refusal over an
  existing or running clone names that owner and whether its worktree and
  process still exist; pick a free line or ask its session, and destroy only
  a clone your worktree created. The VNC address, which carries the session
  password, stays in an owner-only file under
  `~/.tart/posato-control/<clone>/` (Tart's home, moved with `TART_HOME`) and
  is deleted by `vm destroy`. Like the clone names it is machine-wide, and so
  is the copy of the host JDK that guests run the driver with, so a running VM
  stays reachable from any checkout after the worktree that created or booted
  it is removed. Each host JDK version gets its own copy, which stays after
  an update for guests still running it; delete old `jdk-*` copies there when
  no VM is running. A VM started by a driver from before this layout keeps its
  address in that checkout's `build/verification/vm/<line>/`: shut it down and
  boot it again, or destroy and create a clone, and delete those old files.
- On a host with `machine-ledger`, the maintainer's optional ledger of
  large artifacts, on `PATH` or in `~/.local/bin`, `vm create` claims a lease
  `tart:<clone>` for the clone's Tart directory right before `tart clone`:
  5 GB, the expected growth of a copy-on-write clone (the 20 GB minimum
  already covers the rest of a run), for 24 hours. The claim also carries
  the memory the guest will take, read from the golden VM with `tart get`
  (a clone inherits it). A claim the ledger refuses below its disk reserve
  stops the clone with `DISK_SPACE_LOW` and the ledger's reason;
  `--allow-low-disk` claims below the reserve instead. A claim beyond the
  ledger's memory budget, or during another session's quiet measurement,
  stops the clone with `HOST_MEMORY_COMMITTED` and the ledger's list of what
  runs; no flag overrides it. `vm destroy` releases the lease once the clone
  is gone. `linux create` and `linux destroy` do the same for
  `tart:posato-run-linux`, without `--allow-low-disk`. Do not add a claim of
  your own for a clone: the ledger then counts it twice and can refuse the
  next `vm create`. Without the ledger, or when a call fails or times out, the driver
  logs one line and goes on.
- A window capture in the guest, such as a `screenshot` or a failure's
  evidence, can raise "tart-guest-agent is requesting to bypass the system
  private window picker" once the golden VM's approval has lapsed. It takes
  the focus, so later presses fail as not frontmost. A relayed command that
  captured leaves a note, and the next relayed command, no sooner than 3 s
  after the capture, reads the screen once and allows the request. A capture
  in the middle of a scenario is covered only from the next command; `vm prompt picker-bypass` answers it by hand.
- `vm prompt` locates dialogs by text recognition on the framebuffer and types
  secrets from the login Keychain; labels assume an English guest. The first
  click on a dialog that is not frontmost only activates it; the prompts click
  twice where needed.
- Code signatures do not validate from a directory share, so the package runs
  from the guest disk; only the JDK comes from a read-only share.

### Notarized candidates

`vm install --dmg <candidate>.dmg` replaces the development package in a clone
with a notarized candidate, for update and release checks:

1. It refuses when Posato runs or `/Applications/Posato.app` exists; a later
   build arrives through the update path, so each candidate needs a fresh clone.
   The exception is the manual move between releases, such as from 1.0, which
   has no updater, to a later version: with `--replace`, the installed
   application goes to the guest user's Trash first, as Finder's Replace does,
   and the user's data stays where it is. The result names the replaced
   version.
2. The image is copied to the guest and quarantined, as a download would be,
   then opened in Finder. The application is dragged onto the Applications
   link over VNC. A copy made with `ditto`, `cp`, or a scripted Finder
   `duplicate` is translocated at launch, and Sparkle refuses to update a
   translocated application; the drag sets the quarantine flag that prevents
   it.
3. The image is ejected, the synced development package deleted, and every
   other Posato bundle unregistered from LaunchServices (the golden image
   keeps stale entries). A second registered bundle can take over launch
   resolution for the helper and the installer, so the command fails if one
   remains.
4. It records Gatekeeper's assessment and the signature, opens the candidate
   through LaunchServices, answers Gatekeeper's first-open question, requires
   that the process runs from `/Applications`, and quits it. A replaced
   installation whose setup is complete opens with the update-consent sheet,
   which refuses the quit; the command then terminates the process instead of
   answering the sheet, and records that as `firstOpenQuit`.
5. A marker under the guest's `build/verification/` then points every desktop
   command at `/Applications/Posato.app`. `vm sync` copies only the driver and
   repeats the single-bundle check.
6. `launch` then opens the candidate through LaunchServices, as Finder does,
   and tracks the process it starts. Launched by the guest agent directly, the
   agent would be responsible for the application: macOS records its App
   Management denial for the agent, and Sparkle then asks for an administrator
   for every later update (`observed` 2026-09-25).

The evidence is `candidate-install.json` in the run directory. After an
update relaunches the application, `launch -t desktop --vm <line> --adopt`
tracks the new process.

## Linux and Android

`-t android` and `-t linux` are targets like the others: `doctor`, `build`,
`install`, `launch`, `terminate`, `status`, `snapshot`, `find`, `tap`, `type`,
`press`, `wait`, `run`, `screenshot`, `logs`, `db`, `reset`, `cleanup`,
`observe`, and every `flow` take them. Both read the same element tree as the
Mac and iOS (roles, labels, paths), so a query or a scenario step means the
same thing on each target. Posato's shared Compose screens draw the same
controls on the Mac, Android, and Linux; flows branch only for iOS.

**Android** runs on a phone or an emulator: `--udid <adb serial>`, or the
serial in `posato.android.serial`. `devices list` shows what adb lists. Never
use an emulator another person works on.

- The tree is read with UIAutomator (`uiautomator dump`), the framework under
  Appium and Maestro; it covers the whole screen, so the VPN and permission
  requests are addressed like Posato's own controls. A Compose control
  (a clickable view with its texts and role marker as children) reads as one
  button labelled by its texts. Taps, text, keys, and swipes use `input`; text
  is printable ASCII without `%`.
- `build -t android` builds the debug APK. `install -t android --grants
  all|settings|none` installs it: `all` (the default) also gives the VPN
  consent and notifications, so no request appears;
  `settings` gives only what a person switches on in Settings (usage access,
  display over other apps, exact alarms) and leaves the
  requests to onboarding, as a person meets them; `none` gives nothing.
- `flow onboard -t android [--website W]` walks first-run onboarding from
  whatever step it shows, answering each system request with its allow
  button. `reset -t android --yes` uninstalls (`--keep-install` clears data).
- `doctor -t android` reports the device and its Android version, the APK,
  the installation, a connected network other than a VPN (`android.network`;
  without Wi-Fi or mobile data every website reads as unreachable), another
  app's active VPN (a website pause turns it off),
  strict private DNS (which bypasses website pausing), and a screen lock
  (after a reboot Posato runs only once a person unlocks the phone).
- `observe -t android --website URL --application PACKAGE --expect
  blocked|allowed` reads the address the name resolves to (a pause answers
  `0.0.0.0` or `127.0.0.1`) and opens the package's launcher activity with
  `am start` to see whether "Paused by Posato" covers it. A name that does
  not resolve on a device without a network fails with
  `PRECONDITION_NOT_MET` instead of reading as `unreachable`.
- `db -t android` and `logs -t android` copy the databases through `run-as`
  and read logcat. A scenario's `openURL` step opens a link, such as
  `posato://join?code=...`, as a camera scan or a message would.
- `android shell --script S` runs an `adb shell` script on the device.

**Linux** runs in a Tart Ubuntu clone, `posato-run-linux`, of the golden VM
that `posato.vm.linuxGolden` names (its one-time setup is in
[the unattended verification guide](../../docs/development/unattended-verification.md)).

- `linux create [--golden openbox|gnome] [--session xorg|wayland]` clones
  the Openbox golden, or the GNOME golden (GDM, Ubuntu's `ubuntu` session
  with its AppIndicator extension; Xorg unless `--session wayland`), boots
  it with the host directory
  `build/verification/linux-share/posato-sync` mounted at `/mnt/shared`, and
  waits for the X11 session; `boot`, `stop`, and `destroy` manage the clone,
  and `linux exec --script S` runs a shell script as the session user. Do not
  run the Linux clone and a macOS clone at the same time: two virtualization
  guests under load have crashed the Linux guest.
- `build -t linux` builds the package inputs on the host; `install -t linux`
  packages a `.deb` with `jpackage` in the clone and installs it with `apt`.
- The tree is Posato's accessibility tree on AT-SPI, read in the guest with
  `pyatspi` (the helper `src/main/resources/linux/posato-atspi.py`). `launch
  -t linux` starts Posato with the guest's `java-atk-wrapper`, on a session
  bus kept in `/tmp/posato-dbus`, so Compose publishes its semantics there.
  java-atk-wrapper counts each element's parent offset twice, and the
  guest helper corrects the frames it reports; `tap` still performs the
  element's accessibility action, as the Mac presses,
  and `type` focuses the field through AT-SPI before `xdotool` types.
- In a GNOME session (the GNOME golden line) `launch -t linux` writes the
  session's own bus address to `/tmp/posato-dbus` instead of starting a
  private bus, turns toolkit accessibility on, and keeps the shell's AT-SPI
  bus, so Posato's status icon reaches the shell's StatusNotifierWatcher.
- `linux tray [--activate LABEL | --open]` reads Posato's StatusNotifierItem
  and its dbusmenu layout over the session bus with
  `src/main/resources/linux/posato-tray.py`, clicks an enabled menu item, or
  activates the icon; `linux screen [--name N]` captures the whole screen
  (`import -window root`, or `gnome-screenshot -f` on Wayland, where GNOME
  Shell's own Screenshot method refuses other callers); `linux relogin`
  restarts the display manager and waits for the user's new session, so
  autostart entries run; `linux session xorg|wayland` switches the GNOME
  line's session and keeps the clone's data.
- `linux check socket [--path /run/posato/helper.sock] [--line L] [--expect
  connected|refused]` connects to the pausing service's Unix socket as the
  session user, as Posato does, sends one line, and reads one answer (`reply`),
  as `windows check pipe` does on Windows; a refused connection is a result,
  not a failure. With `--line status` the result also names
  `appliedSession` and `expiredSession` from the answer
  `ok<TAB>applied<TAB>expired` (`null` for `-`). Another line, such as a
  malformed `apply`, shows the service's refusal (`error<TAB>request`).
- `linux check routing [--name N]... [--expect present|absent]`
  (`PLATFORM-007`) reads whether the resolver's drop-in
  `/run/systemd/resolved.conf.d/zz-posato.conf` is in place (`present`), the
  lines of `resolvectl dns` and `resolvectl domain` (`dns`, `domains`), and
  what each `--name` resolves to through `getent ahosts` (`lookups`).
- `launch -t linux` returns once Posato's tree can be read on AT-SPI, up to
  60 s; the process registers seconds after it starts, and an earlier read
  failed with "Posato is not on the accessibility bus".
- `flow onboard -t linux` installs the pausing service; the guest's polkit
  rule lets the session user approve `pkexec` without a password. On a clone
  that already has the service (after `launch --fresh`), the access step
  shows it installed and the flow continues past it.
- `observe -t linux --website URL --application PATH` reads `getent ahosts`
  (a pause answers `0.0.0.0` or `::`) and starts the program on Posato's
  session bus, then checks whether a process still runs that file.

## Windows

`-t windows` drives Posato in a Tart Windows 11 ARM64 clone,
`posato-run-windows`, of the golden VM that `posato.vm.windowsGolden` names,
through the Tart fork in `posato.vm.windowsTart` with its own
`posato.vm.windowsTartHome` (one-time setup in
[the unattended verification guide](../../docs/development/unattended-verification.md#the-windows-golden-vm)).
`doctor`, `build`, `install`, `launch`, `terminate`, `status`, `snapshot`,
`find`, `tap`, `type`, `press`, `wait`, `run`, `screenshot`, `logs`, `db`,
`reset`, `cleanup`, and every `flow` except `export`, `import`, and `icloud` take it.

- `windows create` claims a `machine-ledger` lease with the golden's memory,
  clones the golden, boots it headless with
  `build/verification/windows-share/posato-sync` shared as `Z:\posato-sync`,
  and waits for the guest agent (about 30 s). On each boot it turns Windows
  Update off and adds Defender exclusions for the driver's folders in the
  disposable clone, since both otherwise starve the guest within minutes, and
  copies the guest scripts in. `windows boot`, `stop`, and `destroy` manage
  the clone; `destroy` also ends the lease.
- A clone with UAC on (`EnableLUA` 1, set in the guest and followed by a
  guest restart such as `shutdown /r`, not `windows stop`, after which the
  guest agent did not come back) runs as a person's computer does: the guest
  agent stays elevated, but `launch` starts Posato and the bridge probe reads
  it with the signed-in user's filtered token, through a one-time interactive
  scheduled task (`src/main/resources/windows/posato-limited.ps1`), because
  an elevated probe cannot reach a window of a lower integrity level. `windows
  exec --limited` runs a script the same way, and `whoami /groups` there shows
  Administrators as deny-only.
- `windows exec --script S [--as-other-user] [--limited]` runs a PowerShell script in the
  signed-in administrator's console session, which reaches the desktop, and
  prints its exit code and output. The guest agent passes only the low byte
  of an exit code (msiexec's 1620 arrives as 84), so a script that reports a
  larger code prints it. Commands avoid WMI (`Get-CimInstance`), whose
  provider has hung in the guest.
- `build -t windows` builds `:desktopApp:windowsPackageInputs` on the host,
  copies them into the running clone, runs `desktopApp/windows/package-msi.ps1`
  there (jpackage with the golden VM's JDK and WiX 3.14, downloaded once into
  the clone), and copies the arm64 MSI back to
  `desktopApp/build/windows/msi/`; `--windows-version 1.6.0` packages another
  version than the app's (`package-msi.ps1 -Version`), such as a higher one
  for a major-upgrade check. `install -t windows` installs that MSI, or
  the one `--package <file>.msi` names, with `msiexec /i /qn /l*v` and keeps
  the end of the log under the run's `logs/` on failure; `windows uninstall -t windows [--package <file>.msi] [--product Posato]`
  removes it with `msiexec /x`. The clone has UAC off, so the one
  administrator approval a person gives is not driven.
- `launch -t windows [--fresh]` starts the installed `Posato.exe` (the MSI's
  registered install location, else `C:\Program Files\Posato`) through a
  hidden `cmd` that keeps its output in `C:\Tools\posato.log` and
  `posato-error.log` for `logs`, and returns once the tree can be read.
  `--fresh` removes `%LOCALAPPDATA%\Posato`. Before it starts Posato it
  turns OneDrive off in the clone: the policies `KFMBlockOptIn` and
  `DisableFileSyncNGSC`, no `OneDrive` login entry, and OneDrive's processes
  stopped. The image's OneDrive otherwise shows a "Turn On Windows Backup"
  reminder over the bottom right of the screen, which covers Posato's
  controls in screenshots. The golden image is not changed.
- The tree is Posato's Compose tree on the Java Access Bridge, read by
  `src/main/resources/windows/posato-jab.py` in the guest. While a modal
  dialog of Posato, such as Swing's **Choose apps**, takes the input, the
  tree is that dialog's, as a person's clicks would reach it. `tap` runs the
  element's accessible click action with no pointer input; Compose refuses
  the bridge's text setter, so `type` focuses the field and sends Unicode
  keyboard input to Posato's window, and `press` sends keys such as
  `return` or `ctrl+a`. Arguments travel to the probe as JSON on standard
  input, so quotes and non-ASCII text arrive intact.
- `screenshot -t windows` captures the primary screen (the fork's guest also
  reports a second display).
- `flow onboard -t windows` meets the access step with **Check the pausing
  service**, since the MSI installed the service. `flow session --end-early-after S`
  ends the started pause with **End session early** after S seconds, on
  every target.
- `windows check` reads a fact in the guest with
  `src/main/resources/windows/posato-checks.ps1`, and `--expect` turns it
  into an assertion that fails with `ASSERTION_FAILED`:
  - `connect --host H [--port 80|443] [--expect allowed|blocked]`: the
    addresses the name resolves to, `Test-NetConnection`'s TCP result, and
    `curl.exe`'s exit code and HTTP status;
  - `process --name N [--expect running|absent]`: processes with that image
    name, with path, session, and owner;
  - `service [--name PosatoHelper] [--state Running] [--expect
    present|absent]`: the service's state, start type, and `sc qc` output;
  - `filters [--match Posato] [--expect present|absent]`: Windows Filtering
    Platform filters whose name or description matches, or whose provider or
    sublayer name does, from `netsh wfp show filters` and `show state`;
  - `routing [--name N]... [--expect present|absent]` (`PLATFORM-007`):
    whether the service's NRPT rule `PosatoResolver` is in place
    (`present`), its server, the rule Windows applies to every name
    (`effective`), and what each `--name` resolves to (`lookups`, empty when
    Windows finds no address);
  - `run-value [--name Posato] [--expect present|absent]`: the signed-in
    user's start-at-login value under `HKCU\...\CurrentVersion\Run`;
  - `pipe [--name app.posato.helper] [--line L] [--as-other-user] [--expect
    connected|refused]`: connects to the named pipe, sends one line, and
    reads one answer; a refused connection is a result, not a failure.
- `--as-other-user` runs as `posato-other`, a standard local user (member of
  Users only) that the check creates in the clone, through a one-time
  scheduled task. The user gets the batch logon right that a scheduled task
  needs; its password is new on each call and travels only on standard
  input. It proves what a foreign caller gets, such as a refused pipe.
- The service name, pipe name, filter text, and product name are the
  defaults `PosatoHelper`, `app.posato.helper`, `Posato`, and `Posato`;
  each check takes another with its option.

Not drivable yet: the tray icon and its menu (the Java Access Bridge does
not reach the notification area), the UAC prompt (off in the clone), the
Windows file dialogs that export and import open, and an `observe -t
windows` equivalent (use `windows check connect` and `windows check
process`).

The folder workspace runs between any of these devices and Mac guests with
`flow folder` and `relay` between their folders. Each device keeps its own
local folder: macOS guests `$HOME/PosatoSync`, the Linux clone
`/mnt/shared/posato-sync`, the Windows clone `Z:\posato-sync` (`relay
--windows`, through the host side of that share), and Android
`/sdcard/PosatoSync`.

## Evidence and state

- `<runs>/<run-id>/` holds screenshots, snapshots, logs,
  driver result bundles, and reset backups, and every command's envelope as
  `envelope.json`, also for a host `vm` command or a refusal, so each run id a
  `Verified` line cites has a directory. `<runs>` lies outside the checkout
  and is shared by every worktree and clone, so evidence outlives the
  worktree that made it: `$POSATO_RUNS_DIR` when set, otherwise
  `$XDG_STATE_HOME/posato/verification/runs` (`~/.local/state/...` when
  `XDG_STATE_HOME` is unset); `--artifacts DIR` overrides it for one command.
  A macOS guest keeps its runs in its own checkout, and the relay copies them
  to the host. The checkout's `build/verification/latest` points at its
  newest run.
- `run-result.json` in the run directory holds each step's result (`index`,
  `name`, `action`, `ok`, `error`, `artifacts`) of a failed `run`. On iOS
  every driver invocation also leaves `driver/DEVICE-<n>/result.json`
  (`SIMULATOR-<n>` on the Simulator), the driver's own step results, next to
  that invocation's `.xcodebuild.log`.
- `build/verification/state.json` tracks the processes this tool started;
  `terminate` and `cleanup` only touch those.
- `build/verification/transcript.log` records every helper command per run
  id; `--verbose` echoes them to standard error as well.
- Everything under `build/` is ignored by Git. Keep it that way: screenshots,
  logs, device identifiers, and paths never enter tracked files.

## How each target works

**desktop.** `build` stages `desktopApp/build/compose/binaries/main/verification-package/Posato.app`
(ad-hoc signed unless `posato.macos.signingIdentity` is set; the macOS
application picker requires development signing). An Apple Development identity
also requires `-PposatoMacOsSyncProvisioningProfile` pointing at an untracked
`.provisionprofile` for `app.posato.macos.sync`; mixed ad-hoc companion signing
is not a workaround. `launch` runs the bundle's executable with its output in
the run directory. Inspection and interaction use
a single-file Swift bridge (`native/macos/PosatoAxBridge.swift`) compiled on
demand into `build/verification/native/`; it reads the accessibility tree,
presses buttons, focuses fields and types through keyboard events, and reports
window ids for `screencapture`. Databases: `~/Library/Application Support/Posato/`.

**simulator.** `build` runs `xcodebuild` against `iosApp/iosApp.xcodeproj`
for the booted (or configured) simulator with signing disabled; `install`,
`launch` (with stdout/stderr capture), `terminate`, `screenshot`, and `logs`
use `simctl`. `db` reads the policy database inside the app container.
Interaction goes through the XCUITest driver.

**device.** `build` signs with the configured team through automatic signing
(the driver signs with the same wildcard development profile and needs no
entitlement); `install`, `launch`, and `terminate` use `devicectl`.
`launch --capture-logs` keeps a `devicectl --console` attachment whose output
`logs` reads; the application lives only as long as that attachment, so
`terminate` ends both. Screenshots and all interaction go through the driver;
`db` is unsupported, and `reset` means uninstall. The iPhone must be on a
cable: when devicectl reports it paired over the local network only, `doctor`
and every device command say so instead of reporting that no iPhone is
connected; an unplugged or switched-off iPhone still reads as not connected.

**iOS driver.** `ios-driver/PosatoDriver.xcodeproj` contains a stub host app
and a UI-testing bundle that drives the installed Posato app by bundle
identifier. `build --driver` (or the first interaction command) runs
`xcodebuild build-for-testing`; every `snapshot`, `tap`, `type`, `wait`,
`run`, and device `screenshot` then runs `xcodebuild test-without-building`
with the scenario passed as a base64 environment variable and reads the
attachments back with `xcresulttool`. Each invocation costs roughly 5 s of
XCUITest startup on the Simulator and 6–12 s on an unlocked iPhone (about a
minute when the runner must be reinstalled or the phone is locked), so prefer
`run --scenario` over many single commands on iOS. `appearance` switches the
whole device to Light or Dark Mode through `XCUIDevice.appearance`, with no
Control Center or Settings navigation, so captures in either mode need no
hand on the phone. The xcodebuild transcript
of every driver run is kept next to its result bundle in the run directory.

## Workflow for an agent

1. `doctor -t <target>` and act on any failed check.
2. `build -t <target>` (add `--driver` on iOS the first time), then `install`
   on iOS.
3. `launch -t <target>` to preserve state. Use `--fresh` only when an empty
   disposable target is intended; it is not routine developer-data cleanup.
4. `snapshot --format text` to learn the current labels, then `run --scenario`
   or single `tap`/`type`/`wait` commands.
5. `screenshot` and `db query` to collect evidence; `logs` when something is
   off.
6. Restore only the rows/selections changed by the run, then `terminate`
   and `cleanup`. Never reset developer data as a substitute for scoped cleanup.

## Development

```shell
./gradlew :posato-control:test :posato-control:detekt :posato-control:ktlintCheck :posato-control:swiftFormatCheck
```

Unit tests cover the query matcher, the scenario runner, the JSON contracts,
and local configuration parsing against synthetic fixtures. End-to-end checks
run the sequences above against the real applications.

After changing how the iOS driver taps, types, or swipes, run
`fixtures/scenarios/driver-settle-ios.json` on the Simulator a few times, at
the default and the largest text size. It acts right after each push, scroll,
and keyboard change without a wait. Without the wait for a still element
before a tap, about one run in four loses the back tap during a push.
