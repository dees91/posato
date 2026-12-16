# Help guide screenshots

The help guides on `posato.app` show Posato's own screens with a numbered
marker on each control the reader presses. `guide capture` makes them from
the running application on each platform and in every shipped language, from
the guide's source in the `HELP-001` format (`docs/help/README.md`,
`QUALITY-029`).

## Sub-features

- `guide-capture`: every screen in the front matter of the guide's platform
  file (`mac.md`, `iphone.md`, `android.md`, `linux.md`, `windows.md`), in
  each requested language, written as
  `<language>/<guide>/<platform>/<screen>.png`.
- `guide-setup`: the screens' `setup` commands run once each, in English,
  as runs under `setup/` in the run directory.
- `guide-markers`: each marker is found in the accessibility tree and drawn
  at that element's bounds, a ring for `tap` and a ring with a left arrow
  for `swipeLeft`; a marker that matches nothing, several elements, or an
  element outside the image fails the run.
- `guide-languages`: Posato is launched again in each language with `launch
  --language`, and the guest or phone stays English.

## How to get to it (user POV)

A reader opens a guide on `posato.app` and sees the platform's screens in
their language. Nothing in the application changes.

## Driving it with posato-control

Preconditions: a set-up Posato with no data on the target (`vm onboard` in
a Mac clone, `launch --fresh` and `flow onboard` on Android, Linux, and
Windows, the test iPhone with no `Work` set and no running session),
because the screens' `setup` commands create what the screens show. Start
each guide from `launch --fresh --language en`: Posato keeps the language
of the last launch on Mac and Android, and a stopped capture leaves it in
another language. On the test iPhone, allow Screen Time during that
onboarding (the steps of `screen-time-consent.json` at the permission step);
without it a session screen shows "Restrictions need attention" instead of
"Restrictions active".

- Mac: `$PC guide capture -t desktop --vm primary --guide
  docs/help/en/guides/daily-limit --language en,pl`, or the driver's sample
  `tools/posato-control/fixtures/guides/daily-limit`. Result: the envelope
  lists each screen with its file and each marker's rectangle, and any
  screen with a `gap`; the images are under `guest/guide-screenshots/` in
  the run directory, or in `--out`.
- iPhone, Android, Linux, Windows: the same command with `-t device --udid
  <id>`, `-t android --udid <serial>`, `-t linux`, or `-t windows`.
- All languages: leave out `--language`, or pass `all`. One screen: add
  `--screen <id>`.
- Rerun on the state an earlier run made: add `--skip-setup`.
- Proof: open each image and check the screen, its language, and that each
  numbered ring sits on the control the guide names, with nothing drawn
  over that control. The trees behind the markers are in `guide-trees/` of
  the run.
- Windows: every `launch -t windows` turns OneDrive off in the clone (its
  backup and sync policies, its login entry, its processes), so OneDrive's
  "Turn On Windows Backup" reminder no longer covers the window. The golden
  image keeps OneDrive.

## Gotchas

- Every screen starts from a fresh launch, so its `reach` begins with a tap
  on its destination, such as `nav_pause_sets`.
- Address controls by id or by the synthetic data the setup typed
  (`example.com`, `Work`). A translated label works in one language only.
- A screen whose `reach` changes the data, such as opening a website for a
  few minutes, cannot be taken again in the next language; take it with
  `--screen` and one `--language` per run, after a setup that restores it.
- The daily-limit guide leaves a running 60-minute session and the `Work`
  set: end the session early and delete the set on the test iPhone, or
  destroy the clone.
- On the test iPhone a setup command can fail once with "The application
  failed to launch" from xcodebuild; run that command by hand and continue
  with `--skip-setup`.
- Setup commands run through the driver's own launcher under
  `tools/posato-control/build/install`, not the copy that started the
  capture. Rebuilding the driver while a capture runs breaks its next setup
  with a class-loading error.
- In a fresh Mac clone the guest agent's screen-recording prompt can stay
  over Posato's window. Desktop `scrollTo` turns the wheel beside it, but
  close it with `vm prompt picker-bypass` before a screen that shows the
  area under it.
- The folder guides link with `flow folder link --clear`, which removes a
  workspace left by an earlier guide or run. Without it a second link finds
  that workspace and waits for a pairing code.
- `take-a-break` starts a schedule three minutes ahead with `flow schedule
  --start-in 3 --await-start`, so its setup takes about five minutes.
- A guide that leaves the iPhone linked to a folder hides **Sync with
  iCloud** and **Choose folder…** from later guides: take the iCloud and
  folder-chooser screens first, or start again from a fresh install.
- A Windows clone that has run for about three hours draws Windows' "Activate
  Windows" notice over the window's lower right corner, and every later
  image carries it. Look at that corner, and capture from a new clone once
  the notice appears.
