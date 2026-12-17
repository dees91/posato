# Posato Privacy Policy

Effective December 17, 2026.

Posato does not send your pause sets, website list, app choices, sessions,
schedules, or workspace data to its developer. There is no Posato account, no
analytics, no advertising, and no Posato-operated server. This policy covers
Posato for Mac, iPhone, Linux, Android, and Windows. Optional iCloud or folder sync,
the blocking on each device, and macOS update requests are described below.

## Data Posato keeps on your devices

To work, Posato stores on each device:

- your pause sets: their names, which set is the default, which website
  domains each contains, for each website whether it opens briefly during a
  pause and how often and for how long, or its daily limit, and which apps you chose for each on
  that device,
  stored as system-provided selections that Posato cannot read as app names
  on iPhone; on Mac, Linux, Android, and Windows, Posato stores which apps
  they are;
- your sessions: when they start and end, which pause set each used, and
  whether they ended early;
- for a website with a daily limit, each window you asked for during a
  pause: which website, when it started, for how long, which day it counted
  for, the limit that applied, and whether you closed it early; with sync
  off they stay on the device for two days, and with sync on at least 8
  days, as part of the history of synchronized changes below;
- your schedules: their names, their pause sets, the weekdays and times they
  repeat, whether each is on, which scheduled pauses you skipped or ended
  early, and when you took a break in one, for how long, and whether you
  ended it early;
- a history of your scheduled pauses: for each day of the last year
  that had one, whether they ran as planned or one was ended early.
  Each device works it out from your schedules and keeps its own; it is
  never synchronized or exported, and **Clear history** in Schedules
  deletes it;
- settings such as whether sync is on, which folder you chose for folder
  sync, and whether the macOS helper is enabled;
- when sync is on, when this device last finished syncing.

Each device also records when each schedule last changed on it, so the
history counts only pauses that started after the change; it sends this
nowhere and deletes it with the schedule.

Posato does not record when a website opened briefly, whether you visited
it, or for how long. For a website with a daily limit it records only the
windows you asked for, never whether you visited the website, which pages,
or how long you used it.

This data stays in Posato's private storage on the device until you change or
remove it. On Mac, iPhone, Linux, and Windows, this data, except app choices on iPhone,
can also be included in your device backups, such as iCloud Backup, Time
Machine, a backup of your Linux home folder, or a backup of your Windows user
folder, under your backup settings.
On Android, Posato excludes its data from Android backups and device
transfers. On Mac, moving Posato to the Trash does not delete this data; it
remains in Posato's application data folder until you remove it. On Linux,
removing the package does not delete it either; it remains in Posato's folder
in your home folder's application data until you remove it. On Windows,
uninstalling Posato does not delete it; it remains in the `Posato` folder of
your user account's local application data until you remove it.

When sync is on, through iCloud or a folder, Posato also keeps the history
of synchronized changes in its private storage on each linked device. The
history records:

- every pause set created, renamed, or deleted;
- every website added to or removed from a set;
- every rule set or cleared for a website to open briefly during a pause;
- every daily limit set or cleared for a website, and every window asked
  for or closed early;
- which set is the default and which set each session and schedule used;
- when past sessions started, when they were scheduled to end, and whether
  they were ended early;
- when each break in a scheduled pause started, how long it was, and whether
  it was ended early;
- when each change was made.

Entries from before Posato 1.3 also record changes to the shared app group
name it used then. Changing or removing a website or a set does not erase its
earlier entries from this history right away. From Posato 1.8, after a device
syncs, it can replace entries older than 8 days with one summary of the pause
sets, websites, and schedules those entries add up to. The summary can leave
out the names and websites of deleted sets, the details of deleted schedules,
and any session, break, or skipped or ended scheduled pause more than about a
month old, and keeps no daily-limit window more than two days old. On Mac and iPhone, Posato also keeps with this history a one-way
hash of an identifier that the system provides for the device, so that it can
recognize its own changes; Posato does not sync it. The history, including any
summary, stays until **Remove workspace**
completes on that device or Posato's data is removed from it, and it can be
included in device backups like the data above.

Posato does not collect browsing history, the pages you visit, which pages were
blocked, how often you open apps, usage scores, or any other activity record
beyond the daily-limit windows described above.
The history of scheduled pauses above stays on the device and holds no
websites, apps, or times.

## iCloud sync

iCloud sync is optional and off until you choose **Sync with iCloud**.

- Your pause sets (their names, their websites, each website's rule for
  opening briefly during a pause or its daily limit, and which is the
  default), the daily-limit windows you asked for,
  in changes from before Posato 1.3 the shared app group name, session start
  and end, and your schedules, including skipped and ended scheduled pauses
  and breaks taken in them, are encrypted on
  your device before they are stored in the private CloudKit
  database of your own iCloud account. Posato's developer cannot read or access
  them.
- Each change, and each device's registration, is stored as a separate
  encrypted record, and these records
  accumulate in your iCloud database until you choose **Remove workspace**;
  Posato does not clean them up automatically.
- The encryption key is shared between your devices through iCloud Keychain.
- App choices are never synchronized; each device keeps its own.
- Apple operates iCloud and can observe technical information needed to provide
  it, such as your account association, timing, record sizes, and counts, under
  Apple's own privacy policy.
- When you start a pause, or end one early, on a device that syncs with
  iCloud, Posato also saves a small record that says only that a pause
  started or ended, so that your iPhone can show a notice. It holds no
  pause set, website, app, or device name, and no pause length. Apple can
  see when these records are written.

**Remove workspace** deletes Posato's synchronized records, including the
pause notice records and your iPhone's notice subscriptions, from your iCloud
database, its history of synchronized changes on the device where you remove it,
and the workspace key from iCloud Keychain, so your other devices lose access to
the workspace too; their own copies of your pause sets, sessions, and change
history stay on those devices until you remove the workspace there. Pause
sets and websites saved on the device where you remove the workspace stay on
that device. Apple
may retain backups for a period under its own policies. If every copy of the
key is lost, synchronized data cannot be recovered.

## Folder sync

Folder sync is optional and off until you choose a folder in Posato. It is
the only sync on Linux, Android, and Windows, and on Mac and iPhone it
replaces iCloud sync for that workspace.

- Posato writes a `Posato` folder inside the folder you choose. It holds one
  file with random workspace identifiers and, for each change, a separate
  file encrypted on your device with the same encryption as iCloud sync: your
  pause sets (their names, their websites, each website's rule for opening
  briefly during a pause or its daily limit, and which is the default), the
  daily-limit windows you asked for, session
  start and end, and your schedules, including skipped and ended scheduled pauses
  and breaks taken in them. App choices are never synchronized; each device keeps its own.
- These files accumulate in the folder until you choose **Remove workspace**,
  which deletes Posato's folder from it. Posato does not clean them up
  automatically.
- Posato does not upload anything itself. The service that keeps the folder
  in sync, such as Dropbox, OneDrive, iCloud Drive, or Syncthing, copies the
  files under its own privacy policy. It cannot read their content, but it can
  observe technical information such as file names, which are random, file
  sizes, counts, and when files change, and it may keep earlier versions or
  deleted files for a while.
- In folder sync, each device keeps the workspace key in a file in Posato's
  private storage that only your user account can read, not in iCloud
  Keychain. On Android, the file is also sealed with a key that never leaves
  that phone's Android Keystore. On Mac, iPhone, Linux, and Windows the key
  file can be included in device backups like the data above.
- To add a device, Posato on a device in the workspace shows a one-time
  pairing code, also as a QR code and as a `posato://` link that contains only
  that code. It places the workspace key in the folder, encrypted with a key
  derived from the code. It deletes that file when the new device has joined,
  when you close the code, or, once the code has expired after 10 minutes,
  the next time Posato starts or shows a new code. Posato shows the QR code
  but does not use your camera. If you share the link through a message,
  mail, or the clipboard, it passes through the app you choose. Anyone who
  has the code or the link and can open the folder, or a copy of that file
  in its file history, can recover the workspace key, even after the code
  expires, so share them only with your own devices.

**Remove workspace** deletes Posato's folder from the folder you chose, if
this device can still reach it, and the workspace key file and the history of
synchronized changes on the device where you remove it. Other devices keep
their own copies of your pause sets, sessions, change history, and key file
until you remove the workspace there. The sync service may keep earlier
versions of the files under its own policy. If every copy of the key is lost,
synchronized data cannot be recovered.

## Screen Time on iPhone

On iPhone, Posato uses Apple's Screen Time framework to block the websites and
apps you choose. Your app choices are opaque system selections that stay on the
device; Posato does not receive app names or usage from Screen Time. So that
a schedule can start while Posato is closed, Posato keeps a copy of your
schedules, the breaks taken in them, and each pause set's websites, their
rules for opening briefly, and app choices in storage shared only with its own Screen Time extension on the same iPhone. It never leaves
the device, is excluded from device backups, and is deleted when Posato's data
or the workspace is removed.

## Blocking on Mac

On Mac, Posato's background helper blocks chosen websites by routing browser
traffic through a local proxy on your Mac while a session is active. The helper
examines each request only long enough to allow or block it and does not store
or send it. To show its pause page in the current Safari or Chrome tab, Posato
may use Automation permission; it reads only the current tab's address at that
moment and keeps no record. For a website that opens briefly during a
pause, the pause page's address carries only the time it opens next, and for
a website with a daily limit only the minutes left today, never the website. Posato does not decrypt HTTPS traffic.

If you choose to start sessions on a Mac without an administrator password,
the helper keeps a record of that permission in a system file that only the
system can read. The record holds your Mac account's user number and system
identifier and your Mac's hardware identifier. It never leaves your Mac and
is deleted when you turn the option off or remove Posato from this Mac.

## Blocking on Linux

On Linux, Posato installs, once and with your password, a pausing service
that runs with system permissions. Only your user account and the system
can send it requests. While a pause runs, the service:

- adds each paused website and its `www` name to the system file
  `/etc/hosts`, which other user accounts on the computer can read, and removes
  them when the pause ends;
- asks the system's name service to send the computer's name lookups to a
  resolver inside the service. The resolver answers a paused website and its
  subdomains with an address that leads nowhere and passes every other
  lookup unchanged to the DNS servers your computer already uses. It only
  compares each name with the pause: it keeps no record of the names, logs
  none, and sends a paused name nowhere. The change is undone when the pause
  ends and leaves your own network settings as they were. If the service
  stops unexpectedly, the change is undone at once, so names keep
  resolving;
- ends the paused programs you chose that run under your user account,
  checking which program each running process is, without reading or keeping
  what you do in it.

The service keeps your user name and user number in a system configuration
file, and the pause it enforces, with its websites and program locations, in
a system file that only the system can read, so a restart keeps the pause.
After the pause ends, the file with the pause keeps only the session's
identifier until Posato reads it. Removing the package removes the service, restores
`/etc/hosts` and the name service, and deletes both files. Nothing the service handles leaves your
computer.

While a website with a daily limit is open for a window, the service
remembers in memory the network addresses it gave out for that website, so
that it can end the website's connections when the window closes. It
forgets them at the close and never writes or logs them. The file with the
pause also holds the times a website is open for a window you asked for,
until the pause ends.

## Blocking on Windows

On Windows, the Posato installer sets up a pausing service that runs with
system permissions, with administrator approval. Only your user account and
the system can send it requests. While a pause runs, the service:

- looks up the addresses of each paused website and its `www` name about
  once a minute and adds Windows Filtering Platform rules that stop your user
  account's connections to them, then removes the rules when the pause ends;
- adds a temporary Windows name resolution rule that sends the computer's
  name lookups to a resolver inside the service. The resolver answers a
  paused website and its subdomains with an address that leads nowhere and
  passes every other lookup unchanged to the DNS servers your computer
  already uses. It only compares each name with the pause: it keeps no
  record of the names, logs none, and sends a paused name nowhere. The rule
  is removed when the pause ends and leaves your own network settings as
  they were. If the service stops unexpectedly, Windows sends names to
  those servers and the rule is removed at once, so names keep resolving;
- ends the paused programs you chose that run under your user account,
  checking which program each running process is, without reading or keeping
  what you do in it.

In files that only the system and administrators can open, the service
keeps your account name and its security identifier, and the pause it
enforces, with its websites, program locations, and the times a website
is open for a window you asked for, so a restart keeps the
pause. After the pause ends, the file with the pause keeps only the
session's identifier until Posato reads it. Uninstalling Posato removes the
service, its rules, and both files. Posato reads the Start menu's shortcuts
so that you can choose programs to pause; the list stays on the computer.
Nothing the service handles leaves your computer.

## Blocking on Android

On Android, Posato needs several permissions, each given in Android's own
settings:

- **VPN.** While a pause with websites runs, Posato runs a local VPN that
  carries only name lookups, the questions your phone asks to find a website's
  address. It answers paused names itself and passes every other lookup to the
  DNS server of the network you are on, or to Google Public DNS when that
  network offers none Posato can use. No other traffic enters the VPN, and
  Posato does not record or keep lookups.
- **Usage access.** While a pause with apps runs, Posato checks about twice a
  second which app is in front, so it can cover a paused app with its pause
  screen. It keeps only the app in front at that moment, in memory, and does
  not record app usage.
- **Display over other apps**, to show the pause screen.
- **Notifications and exact alarms**, so that pauses and schedules start and
  end on time while Posato is closed. A silent notification shows while Posato
  keeps them running.
- **The folder you choose for folder sync**, picked in Android's folder
  picker. Posato reads and writes only that folder. Posato 1.6.0 and earlier
  asked for access to all files instead and also used it only for that
  folder.

Posato reads the list of apps you can open from the launcher, so that you can
choose apps to pause; the list stays on the phone. The pause it enforces, with
its websites, app package names, and the times a website is open for a
window you asked for, is kept in Posato's private storage until
the pause ends, so a restart keeps it.

## Export and import

You can export your pause sets to a file and import it on another device.
The file holds your pause sets' names and websites, the rule for each
website that opens briefly during a pause, the daily limit of each website
that has one, which set is the default, and
your schedules. It never holds the daily-limit windows you asked for, app
choices, sessions, history, device names, or sync keys. Posato writes the file only where you save or
share it, and it sends nothing anywhere itself.

- Without a code, anyone who gets the file can read your pause sets and
  websites.
- With **Protect with a code**, the file is encrypted with a key derived
  from a nine-character code that Posato shows once and does not keep. The
  code stops a casual reader of a file that reaches the wrong person, but
  someone who has the file and spends a lot of computing power on guessing
  could open it, so send the file and the code only where you trust them.
- On iPhone, a shared file is a temporary copy that Posato deletes when the
  share sheet closes, and an imported file is read from a temporary copy
  that Posato deletes after reading it.

An import changes your pause sets and schedules like edits made by hand; if
sync is on, the changes reach your other devices.

## Notifications

On Mac and iPhone, Posato can show local notifications when a pause ends or starts
on another device. They are created on your device by your device's
notification system; Posato sends nothing to a server for them. You can turn
them off in About Posato or in your device's settings.

When a window you opened for a website with a daily limit ends, the device
you opened it on can also show a notice with the minutes left today. It
never names the website, and the same switch turns it off.

On an iPhone that syncs with iCloud and keeps these notifications on, a pause
started or ended early on another device can also arrive as a push
notification while Posato is closed. iCloud sends it through Apple's push
service, which gives your iPhone a push token for Posato; the notification
text is generic and names no pause set, website, or device. Turning the
notifications off, or stopping iCloud sync, stops them.

## Updates on Mac

Posato for iPhone, Linux, Android, and Windows does not check for updates itself. On
Mac, Posato asks before checking for updates automatically. If you agree, it
checks once a day while the app is running. You can turn automatic checks
off or choose Check for updates yourself. Each update requires your action
to download and install, and installation waits until no session is active.

Update information and downloads come from GitHub Releases through Sparkle,
an update library included in Posato. Requests do not contain your website
list, app choices, sessions, iCloud data, an installation identifier, or a
system profile. Posato compares versions and system requirements on your Mac.

GitHub and the content delivery networks it uses can receive your IP address, request time,
the resource requested, and technical connection information. A download
address identifies the version you request. They handle this information
under [GitHub's privacy statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement).
GitHub makes aggregate download counts available; Posato adds no usage
analytics or tracking identifier. Opening a release or support link in your
browser is subject to that website's policies and your browser settings.

Update preferences are stored on this Mac and are not synchronized through
iCloud. Sparkle stores update-check state and temporary update files locally.

## Diagnostics

Posato does not collect or upload diagnostics, crash reports, or telemetry.
Apart from the sync you choose, the lookups the Android VPN passes on, and the
update requests described in the Updates on Mac section, Posato makes no network requests
of its own.
Your operating system or app store may collect diagnostics under your device
settings and their own policies; Posato does not access or add to them.

If you ask for help, share only what you choose. Please do not include website
names, app names, device details, screenshots, or logs in public reports.

## Children

Posato is not designed for managing another person's device and does not
collect data from anyone.

## Changes

Changes to this policy will be published at the same address with a new
effective date.

## Contact

Privacy questions: privacy@posato.app
