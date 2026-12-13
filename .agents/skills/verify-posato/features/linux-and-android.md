# Linux and Android

Posato on Linux (a `.deb` for Ubuntu 24.04 or later) and Android (13 or
later) shows the same Session, Pause sets, and Schedules screens as the Apple
applications. During a pause, Linux maps each blocked website and its `www`
name to `0.0.0.0` and `::` in `/etc/hosts`, answers the website and its
subdomains from a resolver inside the service through a runtime
`systemd-resolved` drop-in (`PLATFORM-007`), and ends the chosen applications, through
a root service installed once with the person's approval. Android answers
blocked names with `0.0.0.0` and `::` through a local DNS-only VPN, and covers a
chosen application with a block screen. Neither shows a pause page.

## Sub-features

- `linux-onboarding`: first run installs the pausing service through
  `pkexec` and reports "Pausing service installed".
- `linux-websites`: a pause writes a marked block of four lines per website
  to `/etc/hosts`; ending it restores the file exactly.
- `linux-resolver`: during a pause the drop-in is in place, a listed
  website's subdomains answer `0.0.0.0`, a name that only ends in the same
  letters and other names resolve through the link's own server, and the
  drop-in is gone after the end, a stop or crash of the service (until it
  starts again), and the package's removal.
- `linux-apps`: **Choose apps** lists desktop entries (with none, it says
  "No applications were found to choose from."); a chosen
  application's processes end while a pause runs and stay allowed after it.
- `linux-self-clear`: with the application closed, the service clears the
  block at the session end, and the next launch shows "The session ended at"
  and acknowledges the ended session, so the service's status no longer names
  it (`SESSION-011`).
- `linux-refusal`: the service refuses a request with a malformed host and
  applies nothing.
- `linux-removal`: removing the package clears an applied block and the
  service.
- `android-onboarding`: first run walks through the grants and reports each
  as on.
- `android-websites`: a pause answers blocked names with `0.0.0.0` or
  `127.0.0.1`; other names resolve; ending it releases them.
- `android-apps`: a chosen application is covered by "Paused by Posato"
  within one polling interval; the launcher, Settings, the phone, and Posato
  are never offered.
- `android-background`: a pause or schedule applies with Posato in the
  background and after a reboot.

## How to get to it (user POV)

- Linux: install the package, open Posato from the applications menu, follow
  the first-run flow, and press **Allow pausing on this computer**.
- Android: open Posato, follow the first-run flow, and turn on each access it
  asks for.
- Both: **Manage apps** on Session or a pause set, then **Apps** and
  **Choose apps**.

## Driving it with posato-control

Android and Linux are targets like the Mac and iOS: the shared commands and
every `flow` take `-t android` or `-t linux`, and queries name the same roles
and labels (see the driver README, "Linux and Android").

Preconditions: Linux uses the clone from `$PC linux create` and no macOS
clone runs at the same time. Android uses a phone or Posato's own emulator,
chosen with `--udid <serial>` or `posato.android.serial`, never an emulator
someone else works on; `$PC devices list` shows what adb lists. Run `$PC
doctor -t android|linux` first: it names a phone with no Wi-Fi or mobile
data, another app's VPN, strict private DNS, or a screen lock on the phone,
and a missing clone or package.

- **Install and onboarding, as a person meets them:** `$PC build -t
  <target>`, `$PC install -t android --grants settings` (or `install -t
  linux`), `$PC launch -t <target>`, then `$PC flow onboard -t <target>
  [--website example.org]`. On Android it answers the VPN and notification
  requests; on Linux it installs the pausing service. Proof: the flow ends on
  Session after the access step read "Access allowed" on Android or "Pausing
  service installed" on Linux (the result's `access`); on Linux `$PC linux exec --script
  'systemctl is-active posato-helper'` prints `active`. `install -t android`
  without `--grants` gives every grant, for runs that do not test onboarding.
- **Grant disclosures (Android, `ANDROID-003`):** after `install -t android
  --grants none`, each **Allow access** press opens the next missing grant;
  usage access and display over other apps first show a dialog that says what
  the grant is for, with **Continue** (`android:id/button1`, opens the
  Settings page) and **Not now** (`android:id/button2`, stays on Posato).
  Proof: `snapshot` lists the dialog's title before `dumpsys activity
  activities` shows the Settings activity on top. Grant the page with
  `$PC android shell --script 'appops set app.posato.android
  GET_USAGE_STATS allow'` (or `SYSTEM_ALERT_WINDOW`) and press back.
- **Deferred access:** after `install -t linux` on a clone with no pausing
  service, or `install -t android --grants none`, run
  `onboarding-deferred-access-<linux|android>.json`. It presses Not now at
  the access step and asserts Summary: "Allow pausing on this computer before
  pausing websites or apps." and "Saved on this computer" on Linux, then the
  sidebar "On this computer" after Go to Session; "Allow access before
  pausing websites or apps." and "Saved on this phone" on Android. Neither
  may name a Mac.
- **Sets, sessions, schedules:** `flow set`, `flow session [--set S]
  [--minutes M]`, and `flow schedule` as on the Mac.
- **Website pause:** start a pause with `example.org` in its set. Proof: `$PC
  observe -t <target> --expect blocked --website http://example.org/` (the
  name answers `0.0.0.0`, `127.0.0.1`, or `::`), and `--expect allowed` for a
  site outside the set. On Linux also `$PC linux exec --script 'grep -c "#
  posato$" /etc/hosts'` prints `4` per website, and after **End session
  early** the file equals a copy taken before the run.
- **Linux resolver (`PLATFORM-007`):** during the pause `$PC linux check
  routing --expect present --name m.example.org --name notexample.org`
  shows the drop-in, `Global: 127.0.0.153` in `dns`, `0.0.0.0` for the
  subdomain, and a real address for the other name; after **End session
  early** `--expect absent` and `dns` lists no global server. Restart and
  crash: `sudo -n systemctl restart posato-helper` and `sudo -n systemctl
  kill -s KILL posato-helper` remove the drop-in at once (`ExecStopPost=`),
  and it is back within a few seconds; `linux stop` and `linux boot` bring
  it back after the boot (`observed` 2026-12-11). Gates: a dummy link with
  `resolvectl domain dummy0 "~."` and `default-route dummy0 yes` removes the
  drop-in within a few seconds and `/etc/hosts` keeps blocking; a split-DNS link
  (`~corp.example`) keeps its own server (`tcpdump -i any port 53`).
- **Application:** **Manage apps**, **Apps**, **Choose apps**, tick the
  application (Clock on Android, Calculator on Linux), **Choose**. Proof
  during a pause: `$PC observe -t android --expect blocked --application
  <package>` (Samsung's Clock is `com.sec.android.app.clockpackage`, the
  stock one `com.google.android.deskclock`) or `$PC observe -t linux --expect
  blocked --application /usr/bin/gnome-calculator`; after the end the same
  command with `--expect allowed`. A change to app covering in
  `androidApp/.../GuardService.kt`, and every release, proves it on the
  wired test phone as well as the emulator (see Gotchas).
- **Linux service status:** `$PC linux check socket --line status` asks
  the service's socket as the session user, as Posato does. Its `reply` is
  `ok<TAB><applied session or -><TAB><expired session or ->`, also read into
  `appliedSession` and `expiredSession` (`observed` 2026-12-05: both `null`
  idle, the session id applied during a pause, both `null` after **End
  session early**; the map's earlier pass read the expired session after the
  self-clear). Pass another line instead of `status` for the refusal: a
  malformed request such as `--line "$(printf 'apply\tbad\t1\tnot_a_host\t')"`
  answers `error<TAB>request` and `/etc/hosts` keeps no Posato line
  (`observed` 2026-12-05).
- **Linux self-clear:** start a pause, then `$PC linux exec --script 'pkill
  -x posato; sudo -n timedatectl set-ntp false; sudo -n date -s "+30
  minutes"'`. Proof: `/etc/hosts` is restored within seconds, and the status
  above names the session in `expiredSession`; after `$PC launch -t linux` the screen
  shows "The session ended at" and the status reads `ok - -`. Destroy the
  clone afterwards instead of reusing it (see the skill's "Waits and
  time").
- **Linux removal:** with a pause running, `$PC linux exec --script 'sudo -n
  apt-get remove -y posato'`. Proof: `grep -c "# posato$" /etc/hosts` prints
  `0` and `systemctl is-active posato-helper` no longer prints `active`
  (`observed` 2026-12-05 during a pause: `0` and `inactive`). On a clone,
  `install -t linux` packages the build as a `.deb` in the guest and
  installs it with apt, always numbered 1.5.0 whatever the build, so `dpkg
  -s posato` and About both read 1.5.0 (`observed` 2026-12-08); install a
  release's own `.deb` with `install -t linux --package <file>` to prove
  its version or its removal.
- **Linux login:** About, **Open Posato at login** (its label continues
  with the caption, so `tap -t linux --text-contains "Open Posato at login"
  --role button`). Proof: `$PC linux exec --script 'cat
  ~/.config/autostart/posato.desktop'` shows `Exec=/opt/posato/bin/posato
  --background`; turning it off deletes the file (`observed` 2026-12-08).
- **Android background and reboot:** add a schedule that starts in three
  minutes, press Home (`$PC press -t android --key home`), and wait. Proof:
  `observe` reports the website blocked at the start; repeat across `$PC
  android shell --script reboot`. A phone with a screen lock runs Posato only
  after the first unlock, which needs a person; an emulator has none.

- **Linux status icon and background (`LINUX-003`):** use the GNOME line,
  `$PC linux create --golden gnome` (add `--session wayland` once for
  Wayland), where `launch -t linux` uses the session's own bus so the icon
  reaches the shell. `$PC linux tray` reads the icon and its menu over D-Bus,
  `$PC linux tray --activate "End session early…"` clicks an item, and `$PC
  linux screen` captures the whole screen with the top bar. Close the window
  with `xdotool key alt+F4` on Xorg or `wmctrl -c Posato` on Wayland (install
  `wmctrl` in the clone), then prove the process stays (`pgrep -x posato`)
  and a schedule starts (`observe`). `$PC linux relogin` runs the autostart
  entry; `$PC linux session xorg|wayland` switches the session and keeps the
  data. Proof of a login launch: `pgrep -a posato` shows `--background`.

## Gotchas

- On the emulator, `observe --expect allowed` right after End early can
  read `unreachable` with no address, and `example.net` read `unreachable`
  even outside a pause; rerun the observe for up to a minute and use
  `example.org` as the control host (`observed` 2026-12-05). On
  2026-12-08 the paused `example.org` read `unreachable` for about 50 s
  after End early while `example.com` loaded at once.
- An emulator resumed from its quick-boot snapshot can keep a DNS proxy
  that no longer answers: during a pause every name outside the set fails
  (the VPN's forwarded queries to `10.0.2.3` time out) while blocked names
  still answer. Boot it with `-no-snapshot-load`; `ping -c1 www.google.com`
  from `adb shell` resolving during a pause shows forwarding works
  (`observed` 2026-12-12).
- Android flows press Posato's own controls, so `launch` first when another
  app is in front (after `observe --application`, or Home): `flow schedule`
  failed with `ELEMENT_NOT_FOUND` for `nav_schedules` otherwise.
- Do not run the Linux clone together with a macOS clone; the Linux guest has
  crashed under that load. Run cross-device phases with one kind at a time.
- `pkill -f posato` inside `linux exec` matches the shell that runs it; use
  `pkill -x posato`.
- On Android the on-screen keyboard covers the lower screen and takes a
  swipe as gesture typing; scrolling (`scrollTo`, the flows' reveal) puts it
  away with Back first. UIAutomator lists only what is on screen, so reveal a
  control before tapping it.
- Android back: the system Back key or gesture returns one screen; at the top
  of Pause sets or Schedules it returns to Session, at the top of Session it
  leaves Posato. `press -t android --key back` drives it; a predictive
  gesture is an edge swipe on an emulator with gesture navigation (`input
  motionevent DOWN 2 1200`, a few `MOVE`s, `UP`), with a screenshot before
  `UP` showing the previous screen under the current one.
- Linux reads Compose's tree through `java-atk-wrapper`; a program started in
  the guest outside `observe` must use the bus in `/tmp/posato-dbus`, or it
  starts its own AT-SPI bus and Posato's tree disappears until `launch -t
  linux` runs again.
- Samsung One UI publishes the UsageStats `ACTIVITY_RESUMED` event about six
  seconds after its timestamp, so `GuardService` reads ten seconds back; the
  emulator publishes at once and never shows a lookback that is too short.
- Android private DNS set to strict mode, and a browser with its own DNS over
  HTTPS, bypass website blocking by design; the emulator's default settings
  do not.
- On Wayland, `xdotool` input does not reach Posato's window, so flows that
  type or press by text (`flow set`, `flow session` from an empty set) fail;
  prepare data in the Xorg session and switch with `linux session wayland`.
- GNOME's panel never reports that the status menu closed, and the
  AppIndicator extension finds themed icons only through an `index.theme`;
  `LINUX-003` relies on both facts. `linux tray` reads the menu over the
  bus, which works even when the panel's own menu stays empty; prove the
  panel menu with a right click on the icon and a screenshot
  (`gnome-screenshot -f` in the session), and look for `expected "(v)"` in
  the shell's journal.
