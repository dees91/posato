<h1 align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset=".github/assets/mark-dark.svg">
    <img src=".github/assets/mark-light.svg" width="29" height="40" alt="">
  </picture> Posato
</h1>

<p align="center"><strong>A little space. For what matters.</strong></p>

<p align="center">
<strong>A free, open-source website and app blocker for Mac, iPhone, Windows,
Linux, and Android. No account needed.</strong>
</p>

<p align="center">
Choose what distracts you and pause it for a while, now or on a schedule,
within the <a href="#limits">limits</a> below.
</p>

<p align="center">
  <a href="https://github.com/dees91/posato/releases/latest"><img src="https://img.shields.io/github/v/release/dees91/posato?display_name=tag&amp;sort=semver" alt="Latest release"></a>
  <a href="docs/product/limits-and-platforms.md#supported-platforms"><img src="https://img.shields.io/badge/macOS-supported-111827?logo=apple&amp;logoColor=white" alt="macOS supported"></a>
  <a href="docs/product/limits-and-platforms.md#supported-platforms"><img src="https://img.shields.io/badge/iOS-supported-2563eb?logo=apple&amp;logoColor=white" alt="iOS supported"></a>
  <a href="docs/product/limits-and-platforms.md#supported-platforms"><img src="https://img.shields.io/badge/Linux-supported-f59e0b?logo=linux&amp;logoColor=white" alt="Linux supported"></a>
  <a href="docs/product/limits-and-platforms.md#supported-platforms"><img src="https://img.shields.io/badge/Android-supported-3ddc84?logo=android&amp;logoColor=white" alt="Android supported"></a>
  <a href="docs/product/limits-and-platforms.md#supported-platforms"><img src="https://img.shields.io/badge/Windows-supported-0078d4" alt="Windows supported"></a>
</p>

<p align="center">
  <a href="https://posato.app"><strong>Website</strong></a> ·
  <a href="#quick-start"><strong>Download</strong></a> ·
  <a href="#how-it-works"><strong>How it works</strong></a> ·
  <a href="#privacy"><strong>Privacy</strong></a>
</p>

<p align="center">
  <img src=".github/assets/demo.gif" width="864" alt="Posato demo: choose websites, pick 45 minutes, and start a pause on a Mac; one pause set change reaching a Mac, an iPhone, a Linux computer, an Android phone, and a Windows computer; optional sync through iCloud or a folder you choose, encrypted on your device">
</p>

Watch the [full 53-second walkthrough](https://posato.app/media/walkthrough.mp4),
which adds opening a pause set, choosing apps on the Mac and the iPhone,
ending a session early, and a schedule whose pause starts on its own.

No Posato account, no analytics, and no Posato-operated server.
Open source under the [Apache License 2.0](LICENSE).
If Posato helps you, star it on GitHub so others can find it.

## Quick start

<p>
  <a href="https://github.com/dees91/posato/releases/latest"><img src="website/public/badges/download-for-mac.svg" width="186" height="56" alt="Download Posato for Mac"></a>
  <a href="https://apps.apple.com/app/posato/id6812237585"><img src="website/public/badges/download-on-the-app-store.svg" width="186" height="56" alt="Download Posato on the App Store"></a>
  <a href="https://github.com/dees91/posato/releases/latest"><img src="website/public/badges/download-for-linux.svg" width="186" height="56" alt="Download Posato for Linux"></a>
  <a href="https://play.google.com/store/apps/details?id=app.posato.android"><img src="website/public/badges/get-it-on-google-play.svg" width="186" height="56" alt="Get Posato on Google Play"></a>
  <a href="https://github.com/dees91/posato/releases/latest"><img src="website/public/badges/download-for-windows.svg" width="186" height="56" alt="Download Posato for Windows"></a>
</p>

- **Mac:** download the signed and notarized DMG from
  [GitHub Releases](https://github.com/dees91/posato/releases/latest), open it, and move Posato to your Applications folder.
  Choose `Posato-<version>.dmg` for Apple silicon or `Posato-<version>-intel.dmg`
  for an Intel Mac.
  Posato 1.1 and later can check for updates after you agree; to move from 1.0,
  quit Posato and replace it with the new version.
- **iPhone:** install Posato from the [App Store](https://apps.apple.com/app/posato/id6812237585).
- **Linux:** download the package for your computer from
  [GitHub Releases](https://github.com/dees91/posato/releases/latest):
  `posato_<version>_arm64.deb` for arm64 or `posato_<version>_amd64.deb` for
  x86-64. Install it with `sudo apt install ./posato_<version>_<arch>.deb`,
  then open Posato and follow the first run. It asks for your password once
  to install the pausing service.
- **Android:** install Posato from
  [Google Play](https://play.google.com/store/apps/details?id=app.posato.android), open it,
  and follow the first run, which asks for the permissions Posato needs to
  pause. On a phone without Google Play, download `Posato-<version>.apk` from
  [GitHub Releases](https://github.com/dees91/posato/releases/latest) and
  open it; when Android asks, allow installing apps from this source.
- **Windows:** download `Posato-<version>-x64.msi`, or
  `Posato-<version>-arm64.msi` for an Arm computer, from
  [GitHub Releases](https://github.com/dees91/posato/releases/latest) and
  open it. Approve the installer as an administrator once; it sets up the
  pausing service. Then open Posato from the Start menu and follow the first
  run. The packages are not signed yet, so Windows SmartScreen may
  stop the installer: choose **More info**, then **Run anyway**.

Posato from Google Play updates there. To update on Linux or Windows, or the
APK on Android, install the newer package the same way.

Posato targets **macOS 13 or later on Apple silicon and Intel Macs**,
**iOS 18 or later**, **Ubuntu 24.04 or later**, **Android 13 or later**, and
**Windows 11 on x64 and Arm**.

To build it yourself, follow the [build instructions](docs/development/README.md#build-from-source).
Unsigned builds let you explore the apps; blocking and sync require Apple
Development signing. The iOS Simulator cannot use Screen Time controls.

## How it works

### Choose what to pause

Group what you want to pause into pause sets, such as one for work and one
for evenings. A set holds website domains and, on each device, the apps
you choose there. A paused website covers its subdomains too, so pausing
`example.com` also pauses `news.example.com`. One set is the default; pick another when you start a pause
or plan a schedule. App choices stay on the device where you made them.

<p align="center">
  <a href=".github/assets/step-websites.png"><img src=".github/assets/step-websites.png" width="960" alt="The pause set Focus on a Mac and an Android phone, side by side, showing the sample domains example.com and example.net"></a>
</p>

### Start a timed pause

Choose a pause set and a duration: a quick choice from 25 minutes to 8 hours,
**Until end of day**, or any length from **5 minutes to 24 hours** (up to 23
hours 59 minutes on iPhone). Review your
choices and start the session. Posato blocks your chosen websites and apps on the device where you start it,
within the [limits](#limits) below. The session ends at the selected time or
when you deliberately end it early. On iPhone, restrictions can linger after the
session ends. On a Mac, a one-time setup lets pauses and schedules start without asking
for your password each time.

<p align="center">
  <a href=".github/assets/step-duration.png"><img src=".github/assets/step-duration.png" width="960" alt="Session setup on a Mac and an iPhone, side by side, with a 45-minute pause selected"></a>
</p>

Screenshots and the demo show synthetic choices in the real apps on a Mac,
an iPhone, an Android phone, and a Windows computer, and the demo names
Linux too; see the
[capture provenance](video/README.md#capture-provenance).

### Plan pauses ahead

Add a schedule with a name, a pause set, weekdays, and hours, such as weekday
mornings from 9 to 11. It starts and ends on its own on each device you set up, even with
Posato's window closed on a computer or the app closed on a phone. Skip the next one or end one
early when plans change. When pauses overlap, Posato pauses everything in
their sets, within each device's limits, and each item stays paused until the
last pause that includes it ends. On Mac and iPhone, Posato can tell you when a pause ends or when one
starts on another device. With iCloud sync, your iPhone can show that notice
within about a minute even while Posato is closed, when a pause starts or
ends early on another Apple device. Scheduled pauses send no such notice.

<p align="center">
  <a href=".github/assets/step-schedules.png"><img src=".github/assets/step-schedules.png" width="960" alt="Schedules on a Mac and an iPhone, side by side, with a weekday schedule named Deep work"></a>
</p>

### Take a break, or let a website in briefly

During a scheduled pause, choose **Take a break** for 5, 10, or 15 minutes:
restrictions lift on that device, and on your other devices once they sync,
then return on their own. Each scheduled pause allows one break, and **End
break** brings restrictions back at once. For a website you want to check
now and then, such as a news site, choose **Open briefly…** in its menu in the
pause set: during a pause it opens every 30 minutes, every hour, or every 2 hours, for
5, 10, or 15 minutes, on each device's own clock. The Session screen shows when
it opens next. Once you take a break or set such a rule, a device on an
earlier version stops syncing until it updates.

<p align="center">
  <a href=".github/assets/step-break.png"><img src=".github/assets/step-break.png" width="960" alt="Posato on a Mac during the scheduled pause Deep work, on a break until 10:03 AM with End break and End early, beside an Android phone choosing to open example.com every hour for 10 minutes"></a>
</p>

### Give a website a daily limit

For a website you need for a few minutes during a pause, choose **Daily
limit…** in its **⋯** menu in the pause set, and pick 15, 30, or 45 minutes,
1 hour, or 2 hours a day. During a pause, Session lists the website under
**Daily limit**, and you open it for 5, 10, or 15 minutes at a time. The
whole window counts as soon as it opens, even if you close the website
sooner, and the minutes renew at midnight. Your devices share one total: a
window you open on one device opens the website on the others once they
sync. A website has either a daily limit or an **Open briefly…** rule, never
both. Once you set a daily limit, a device on Posato 1.8 or earlier stops
syncing until it updates. The guide
[Give a website a daily limit](https://posato.app/help/daily-limit/) shows
the steps on each system.

<p align="center">
  <img src="docs/help/screenshots/en/blog-posato-1-9/mac/session-daily-limit.png" width="560" alt="Session on a Mac during a pause, with example.com under Daily limit and its choices of 5, 10, and 15 minutes">
  <img src="docs/help/screenshots/en/blog-posato-1-9/iphone/limit-dialog.png" width="190" alt="The Daily limit choices for example.com on an iPhone, from 15 minutes to 2 hours">
</p>

### Look back on your scheduled pauses

Below your schedules, **History** shows recent weeks as a quiet calendar: a
filled square for a day your scheduled pauses ran as planned, a ring for a
day when one was ended early, and a dot for a day without a scheduled pause. A
break does not change a day. There are no counts, streaks, or scores. Each
device keeps its own history and never syncs or exports it. Collapse
**History** to hide it, or choose **Clear history** to delete it.

<p align="center">
  <a href=".github/assets/step-history.png"><img src=".github/assets/step-history.png" width="960" alt="History below the Schedules list on a Mac and an Android phone, side by side: filled squares for the days the sample schedules ran as planned, three rings for days ended early, and dots for days without a scheduled pause"></a>
</p>

### Share the session with iCloud

Choose **Sync with iCloud** on one Mac and one iPhone signed in to the same
Apple Account to share your pause sets with their websites, sessions, and
schedules. No QR code or invitation is needed. A device with Posato open, or a Mac with Posato in the menu bar, usually picks up a
change within seconds. A new device joins quickly even when the workspace has
a long history. Sync is best effort, so a change may still arrive late or
not at all. A
session started on your iPhone blocks on the Mac only after you resume it there.
Update Posato on every device: a device on an earlier version can stop
syncing until it updates.

<p align="center">
  <a href=".github/assets/step-icloud.png"><img src=".github/assets/step-icloud.png" width="960" alt="Session on a Mac and on an iPhone linked to one iCloud workspace, each showing when it last synced, with Sync now and Remove workspace"></a>
</p>

### Sync through a folder

To link any mix of Mac, iPhone, Windows, Linux, and Android, keep the workspace in a
folder that Dropbox, OneDrive, Syncthing, iCloud Drive, or another service
keeps in sync. Posato writes only encrypted files there. A device with Posato
open, or a computer where Posato keeps running, usually picks up a change within
seconds of the service delivering it. A workspace uses
iCloud or one folder, never both. Create the workspace on one device, then
choose **Add a device** there. On the other device, take two steps in either
order: choose its copy of the same folder, and scan the QR code with a
camera, open the shared link, or type the pairing code. The device joins as
soon as it has both. The code works for 10 minutes. A device that joins
during a pause starts pausing right away. You cannot remove a single device;
to stop sharing with one, remove the workspace and create a new one in
another folder.

<p align="center">
  <a href=".github/assets/step-folder.png"><img src=".github/assets/step-folder.png" width="960" alt="Add a device on a Mac with a QR code and a pairing code, and an Android phone joining the same folder workspace, with the folder chosen and the code step open"></a>
</p>

### Copy pause sets with a file

To set up a device outside your workspace, such as a Mac on another Apple
Account, choose **Export pause sets…** from the **…** menu in **Pause sets**.
The `.posato` file holds your pause sets with their websites, the default
set, and your schedules, never app choices. **Protect with a code** encrypts
it with a nine-character code that Posato shows once. On the other device,
choose **Import…** to add the sets to yours or replace them; imported
schedules arrive switched off. It is a one-time copy, not sync.

<p align="center">
  <a href=".github/assets/step-export.png"><img src=".github/assets/step-export.png" width="960" alt="Export pause sets on a Mac with Protect with a code switched on and a sample code shown, and the import review on an iPhone with Add to my pause sets selected over Replace my pause sets"></a>
</p>

## Limits

Posato adds deliberate friction; it is not a lock you cannot open.

- **Mac:** blocking works while Posato runs, including in the menu bar with
  its window closed. Quitting Posato stops blocking and new scheduled starts.
  Blocking needs administrator approval; after the one-time setup, starts no
  longer ask for it. Paused apps are quit, so save your work before a session
  starts. Website blocking covers Safari and Google Chrome Stable while they
  use the system proxy settings.
- **iPhone:** restrictions can linger after a session ends. For sessions under
  15 minutes, they clear only when Posato is open at the end or the next time
  you open it.
- **Linux:** websites and their subdomains are blocked by name through
  `/etc/hosts` and a resolver in Posato's service, with no pause page. A
  browser with its own DNS over HTTPS can still reach a subdomain, and on
  some network setups only the website and its `www` name are blocked. Paused
  apps are ended, so save your work before a session starts. A system service, installed once with your
  password, ends the pause on time even when Posato is closed. Closing the
  window keeps Posato running with an icon in the status area. On a desktop
  whose status area does not show app icons, such as GNOME without the
  AppIndicator extension, there is no icon, and Posato stays in the
  background only while a pause runs or a schedule is on. Quitting Posato
  stops new scheduled starts.
- **Android:** websites are blocked by name through a local VPN, with no
  pause page; another VPN cannot run during a pause, and strict Private DNS
  or a browser with its own DNS over HTTPS bypasses the blocking. A paused app is
  covered by a pause screen.
- **Windows:** websites are blocked by the addresses their names lead to,
  and their subdomains by a resolver in Posato's service, with no pause page.
  Blocking a site that shares addresses with other sites can block those
  sites too. A browser with its own DNS over HTTPS, a VPN, or a proxy can
  bypass the blocking, and when Windows itself uses DNS over HTTPS or a local
  DNS proxy, subdomains are not blocked. Paused apps are ended, so save
  your work before a session starts. A system
  service, set up by the installer, ends the pause on time even when Posato
  is closed. Closing the window keeps Posato running with an icon in the
  notification area; quitting it stops new scheduled starts. Posato pauses
  only the Windows account that installed it, and Microsoft Store apps
  cannot be paused.
- **Daily limits:** when a window ends, a page that is already open can stay
  reachable for up to about a minute, longer if the browser kept the
  website's address. A window opened on another device
  reaches an iPhone only when Posato opens there, and a Linux or Windows
  computer only while Posato runs.
- **Sync:** sync is best effort, so a change may arrive late or not at all,
  and so may the iPhone's notice of a pause on another device.
  If every copy of your workspace key is lost, synchronized data cannot be
  recovered.

Read the [full blocking and sync limits](docs/product/limits-and-platforms.md#limits)
for browser coverage, VPN and Private Relay behavior, resuming after sleep,
folder sync and pairing codes, and data recovery.

## Privacy

Posato's developer does not receive your data. Your pause sets, websites, app choices,
sessions, and schedules stay on your devices, and each device keeps the history
of your scheduled pauses to itself: it is never synced or exported. With iCloud sync on, changes are encrypted on your device
before they are stored in your private iCloud database, and with folder sync,
Posato writes only encrypted files to the folder you choose. On Mac, update checks go
to GitHub Releases only after you agree. See the [privacy policy](PRIVACY.md).

## Help

[Posato help](https://posato.app/help/) has guides with the steps on each
system and answers to common questions. The questions are also in the app
under **About Posato**, and they work offline. After an update, Posato shows
once what is new in that version, and the
[Posato 1.9 blog post](https://posato.app/blog/posato-1-9/) shows the new
screens.

## Support and security

- Report bugs, ask questions, and share ideas in [GitHub Issues](../../issues).
  Please do not include website names, app names, device details, screenshots,
  or logs.
- Report security vulnerabilities privately, as described in the
  [security policy](SECURITY.md).
- Pull requests are not accepted at the moment; see
  [contributing](CONTRIBUTING.md).

## Project documentation

- [Development guide](docs/development/README.md) and
  [engineering quality contract](docs/development/engineering-quality-contract.md)
- [MVP scope](docs/product/mvp-scope.md) and [design system](DESIGN.md)
- [Architecture decisions](docs/decisions/) and
  [threat model](docs/security/apple-mvp-threat-model.md)
- [Project wiki](docs/wiki/index.md), including feasibility results that informed
  the design, and the [task workflow](docs/tasks/README.md)

## License

Posato is licensed under the [Apache License 2.0](LICENSE). See [NOTICE](NOTICE)
and [third-party notices](THIRD_PARTY_NOTICES.md).
