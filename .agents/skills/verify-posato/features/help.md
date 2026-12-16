# Help inside Posato

About Posato opens a FAQ bundled with the application, which works offline in
the application's language. After an update to a version whose
`docs/help/en/whats-new/<version>.md` has features for this system, a
"What's new" sheet shows once: a sheet on iPhone and Android, a dialog on the
Mac, Linux, and Windows. A "?" beside some features opens that feature's
guide for the running system on `posato.app`. The content comes from
`docs/help/` at build time (`HELP-003`); the format is
[`docs/help/README.md`](../../../../docs/help/README.md).

## Sub-features

- `help-faq`: About Posato, **Frequently asked questions** (`faq_title`),
  the entries under their topic headings. An entry (`faq_entry_<id>`, hyphens
  as underscores, such as `faq_entry_end_early`) opens its answer in place,
  with only this system's note, and **Read the guide** (`faq_read_guide`)
  where the entry links a guide. A second tap closes it.
- `help-whats-new`: the sheet's title (`whats_new_title`, an id on iOS and
  Android only, since the Mac drops a text's description), one quiet button
  per feature (`whats_new_feature_<id>`, such as
  `whats_new_feature_daily_limit`), and **Continue** (`whats_new_continue`),
  which `flow whats-new` waits for. It shows once per version; the
  version it last showed is the one row of `local_whats_new`, which is never
  synchronized or exported.
- `help-buttons`: the "?" (`help_<guide>`, such as `help_daily_limit`) at
  the end of Session's **Daily limit** section and of the **Daily limit** and
  **Open briefly** dialog titles. Its spoken label is "Help: <guide title>".
  A "?" whose guide is not in `docs/help/` is absent.

A guide opens as
`https://posato.app[/<code>]/help/<guide>/<platform>/`, with `/<code>` only
for a language whose `docs/help/<code>/` exists, and with nothing after the
last slash: no query, identifier, or device data.

## How to get to it (user POV)

- FAQ: About Posato (see [About Posato and licenses](./licenses.md)), then
  **Frequently asked questions**.
- What's new: launch a version with features after a version without them,
  on a device that finished setup before.
- "?": Session during a pause with a daily limit; a website row's **Daily
  limit…** or **Open briefly…**.

## Driving it with posato-control

- **FAQ:** `$PC run -t <desktop --vm primary|android|linux|windows> --scenario tools/posato-control/fixtures/scenarios/faq.json`,
  or `faq-ios.json` with `-t device`, which goes back through the bar. It
  opens and closes `end-early` and returns to Session. Compare the answer in
  the snapshot with `docs/help/en/faq/end-early.md`: the Mac shows the menu
  bar note, Linux the status icon note, Windows the notification area note,
  and the iPhone and Android none. The scenarios do not expect **Read the
  guide**, because the button shows only when the entry's `guide` is under
  `docs/help/en/guides/`. Where it is, open the entry and
  `tap --id faq_read_guide`, then check the address as for "?" below.
- **What's new:** the sheet needs a bundled version that has features, so a
  verification build before the release sets `Version.xcconfig` to that
  version locally and restores it afterwards. Then:
  - a fresh setup (`launch --fresh` with `first-install-skip.json`, or `flow
    onboard --skip-access`) records the version and shows nothing:
    `$PC flow whats-new --expect absent`, also after a second `launch`;
  - an update shows it once: install the build over a set-up Posato of an
    older version (on the iPhone and Android, over the installed build; in
    a desktop clone, over a build of the older version that finished
    setup), `launch`, and `$PC flow whats-new`; on the iPhone run `install`
    before `launch`, since `launch` there keeps the installed build. The
    flow reports the features
    and presses **Continue**; then `launch` again and `flow whats-new
    --expect absent`. `db query --sql "SELECT version FROM local_whats_new"`
    reads the recorded version where `db` works.
- **"?":** `flow set --name Work --website example.com --budget
  example.com=30`, `flow session --set Work`, then on Session
  `tap --id help_daily_limit`; the system opens the browser on the guide.
  Take the screenshot of the browser's address (`vm screenshot` in a clone,
  `screenshot` on the iPhone and Android) and go back to Posato. The dialogs'
  "?" is the same button inside **Daily limit…** and **Open briefly…**,
  reached as `flow set` reaches them.

## Gotchas

- The sheet covers Session, so after installing a newer version over a
  set-up Posato run `flow whats-new` before any other flow, with the
  expectation that fits the update:
  - `--expect shown` when the new version's `<major>.<minor>` is newer than
    the recorded one (a Posato from before 1.9 has no record) and
    `docs/help/en/whats-new/<major>.<minor>.md` of the new build has a
    feature for this system;
  - `--expect absent` otherwise: a patch update such as 1.9.0 to 1.9.1, a
    version without that file, or one with no feature for this system.
- A clone or emulator without a browser opens nothing when a link is
  pressed; Posato stays as it was. The Linux golden has no browser, so
  register a recorder as the https handler with `linux exec` first: a
  script in `~/.local/bin` that appends its argument to `/tmp/opened-urls`,
  a `.desktop` file whose `Exec` runs it with `%u`, and `xdg-mime default
  <file>.desktop x-scheme-handler/https`. After the tap, `/tmp/opened-urls`
  holds the guide's address. On Windows, Edge starts with the address but
  shows no window in the clone: stop `msedge` first, tap, then read the
  command lines of `msedge.exe` through `Get-CimInstance Win32_Process`
  inside a job with a timeout, since WMI can hang there; one ends with the
  guide's address.
- Flows run in English. For another language, set the application's language
  as [the feature map](./README.md) describes; the FAQ and the sheet follow
  it, and links then open `/<code>/help/...` once `docs/help/<code>/` exists.
