# About Posato and licenses

About Posato shows short app information and the installed version. Its Licenses
disclosure shows the license, notice, and third-party notices shipped with Posato,
available offline. Each document has its full selectable text and a return path.
On Linux and Windows About also has an **In the background** section with
**Open Posato at login** and **Quit Posato**, and where Posato sends
notifications a **Pause notifications** switch, which shows when the system
denied them.

## Sub-features

- `about-version` opens About Posato and shows the installed application version.
- `licenses-documents` opens every document and reaches its final paragraph.
- `licenses-return` returns to the destination that was selected, Session,
  Pause sets, or Schedules.
- `about-background` (Linux, Windows): **Open Posato at login** writes or
  removes the login entry; **Quit Posato** asks first while schedules are on.
- `about-notifications`: **Pause notifications** turns the pause
  notifications on or off. Both switches stay disabled, with an indicator,
  until the change is saved, and a change that fails says "This setting
  could not be changed. Try again." under the switch. When the system has
  turned notifications off, an **Open Settings** button
  (`notification_open_settings`) opens the system's notification page
  (Android, iOS, the Mac; absent on Linux and Windows).

## How to get to it (user POV)

- After setup, tap About Posato beside the wordmark where navigation is at
  the bottom (iPhone, Android, narrow windows), or below the device label in a
  sidebar (Mac, Linux, Windows). Dismiss the software keyboard with Done first;
  the header button hides while it is up. On iPad landscape About sits at the
  foot of the sidebar and opens as a root screen with a large title and no
  Back.
- Choose Licenses, then License, Notice, or Third-party notices. Scroll to read
  the full text.
- Back to licenses returns to the document list; Back to About Posato returns
  to the information screen; Back returns to the preceding primary destination. The Mac sidebar can also open either primary destination.

## Driving it with posato-control

Preconditions:

- Launch the current application through the CLI, complete first-install skip
  if needed, and pass doctor. These checks need no iCloud or Screen Time consent.
- Start with no active session. The recipe changes no database state and makes
  no application selection.

- **Documents and return:** `$PC run -t desktop --vm primary --scenario tools/posato-control/fixtures/scenarios/licenses.json`;
  on iOS `$PC run -t <sim|device> --scenario tools/posato-control/fixtures/scenarios/licenses-ios.json`,
  which uses the bar's back labels, scrolls the screen rather than the
  `Document text` group (its text is not inside that group on iOS), and ends
  at Session, because an iPhone reaches About only from Session.
  `licenses.json` also runs with `-t android` (`about_title` and the sidebar
  label match there too), and with `-t linux` and `-t windows`, where
  `scrollTo` turns the mouse wheel over the document, which draws only its
  visible paragraphs (`observed` 2026-12-05: the whole recipe passed on both
  clones). There a paragraph counts as reached once it is drawn, so an end
  screenshot can show it at the document's lower edge.
  The recipe enters About Posato from Session, reads the version, opens and
  scrolls every document, captures
  the content and accessibility tree, returns to Session, then proves the
  Pause sets return path.
- **Installed version:** compare the About snapshot with `CFBundleShortVersionString`
  in the iOS app bundle, `jpackage.app-version` in the packaged Mac, Linux,
  or Windows launcher, or the installed package's `versionName` on Android
  (`adb shell dumpsys package app.posato.android`; `ANDROID-004`). An
  unpackaged development run may say Version unavailable. `licenses.json`
  fails at `open-licenses-version-known` when About says Version unavailable;
  its `Version ` wait alone also matches that text, so compare the number
  in the snapshot with the build. A Linux clone reads Version 1.5.0
  whatever the build, because `install -t linux` numbers its package so;
  compare a release with `install -t linux --package <file>.deb`.
- **Login and quit (Linux, Windows):** open About, tap **Open Posato at
  login** (`tap --text-contains "Open Posato at login" --role button`: the
  label continues with its caption); proof `$PC windows check run-value
  --expect present` (the value runs `Posato.exe --background`) or, on
  Linux, `~/.config/autostart/posato.desktop` with `--background`, which
  turning it off deletes. **Quit
  Posato** ends the process (`windows check process --name Posato --expect
  absent`).
- **Text fidelity:** compare the document paragraphs in the captured snapshots
  with the root source files, accounting for rendered Markdown syntax and soft
  line breaks; generated and bundled resources must also match
  the root files byte-for-byte. Do not replace full-document proof with a title
  assertion alone.

## Gotchas

- License and Notice retain plain text. Third-party notices render Markdown
  headings, emphasis, lists, and a responsive component table. Its Apache License
  link appears as Read Apache License, Version 2.0 beneath the paragraph and opens
  the bundled License document.
  They do not fetch a website or launch another application.
- Document bodies scroll in the Document text region, independently of the persistent
  Back to licenses action. The iPhone bottom navigation is hidden in this secondary screen.
- On the test iPhone, `licenses-ios.json` fails now and then at a random scroll
  step ("Failed to get matching snapshot"). Rerun it once before calling a
  failure a regression; a failure at the same step twice is real. On
  2026-12-05 it failed twice at `license-section-0` with the page scrolled
  past "2. Grant of Copyright License." into section 3: the driver's
  `scrollTo` overshoots a short paragraph there (a harness gap, `open`), while
  About, the version, and the document list passed.
- App icon installation is owned by the platform wiring tasks; the licenses
  recipe does not establish Dock, Finder, or Home Screen icon appearance.
