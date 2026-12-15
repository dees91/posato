# Help guide screenshots

The help guides on `posato.app` show Posato's own screens with a numbered
marker on each control the reader presses. `guide capture` makes them from
the running application on each platform and in every shipped language, from
one screen list per guide (`QUALITY-029`).

## Sub-features

- `guide-capture`: every screen of a guide's platform block, in each
  requested language, written as `<guide>/<platform>/<language>/<screen>.png`.
- `guide-markers`: each marker is found in the accessibility tree and drawn
  at that element's bounds; a marker that matches nothing or several
  elements fails the run.
- `guide-languages`: Posato is relaunched in each language with `launch
  --language`, and the guest or phone stays English.

## How to get to it (user POV)

A reader opens a guide on `posato.app` and sees the platform's screens in
their language. Nothing in the application changes.

## Driving it with posato-control

Preconditions: a freshly onboarded Posato on the target (`vm onboard` in a
Mac clone, `flow onboard` on Android, Linux, and Windows, the test iPhone
with no `Work` set and no running session), because the guide's `prepare`
commands create what the screens show.

- Mac: `$PC guide capture -t desktop --vm primary --guide
  tools/posato-control/fixtures/guides/daily-limit.json --language en,pl`.
  Result: the envelope lists each screen with its file and each marker's
  rectangle; the images are under `guest/guide-screenshots/` in the run
  directory, or in `--out`.
- iPhone, Android, Linux, Windows: the same command with `-t device --udid
  <id>`, `-t android --udid <serial>`, `-t linux`, or `-t windows`.
- All languages: leave out `--language`, or pass `all`.
- Rerun after a failed screen: add `--skip-prepare`, since `flow set`
  refuses the set the first run created.
- Proof: open each image and check the screen, its language, and that each
  numbered ring sits on the control the guide names. The trees behind the
  markers are in `guide-trees/` of the run.

## Gotchas

- A screen's `reach` starts where the previous screen left off; the first
  one starts on Session after the relaunch.
- Address controls by id or by the synthetic data the prepare commands
  typed (`example.com`, `Work`). A translated label works in one language
  only.
- The daily-limit guide leaves a running 60-minute session and the `Work`
  set: end the session early and delete the set on the test iPhone, or
  destroy the clone.
- On the test iPhone a prepare command can fail once with "The application
  failed to launch" from xcodebuild; rerun that command by hand and continue
  with `--skip-prepare`.
