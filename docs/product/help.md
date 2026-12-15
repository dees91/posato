# Help

## Status

- **Status:** Accepted (`HELP-001`)
- **Provenance:** `user-confirmed` (2026-12-15). The maintainer first
  settled the information architecture, the "Did this help?" links, and
  the Popular list, then accepted the rest of this page: the lists with
  the corrections the execution record names, the Popular guide titles,
  and the four `DESIGN.md` additions, which `DESIGN.md` now holds.

Posato's help is a set of guides and an FAQ, written once in
[`docs/help/`](../help/README.md) and built into the help pages of
`posato.app` (`HELP-002`) and the FAQ inside the applications (`HELP-003`).
`HELP-004` writes the content listed here in every shipped language, and
`QUALITY-029` takes the screenshots.

## Source format

[`docs/help/README.md`](../help/README.md) defines the format, and this
page does not repeat it. In short, a guide is a directory with an
`index.md` for what is the same on every system and one `<platform>.md`
for each system it covers. Each platform file names its screens, the
`posato-control` commands that reach them, and the tap markers by element.
A FAQ entry is one file with a question, a short answer, an optional guide
link, and optional platform notes. "What's new" has one file per version.
Translations repeat the English paths under the language code. The
examples are the guide [`daily-limit`](../help/en/guides/daily-limit/index.md)
and the FAQ entry [`end-early`](../help/en/faq/end-early.md).

## On posato.app

The site has no search, scripts, or cookies, and no video in 1.9. Every
shipped language has the same pages under its prefix (`/pl/help/...`).

| Page | Shows | Built from |
| --- | --- | --- |
| `/help/` | The topic categories in `help.yaml` order, then FAQ; a "Your system" row of five platform tiles; the Popular list | `help.yaml` (`topics`, `platforms`, `popular`), `topics.yaml` |
| `/help/<topic>/` | The topic's guides by `order`, each with the number of systems it covers and a "new in <version>" tag where one applies | `index.md` (`topic`, `order`, `title`, `summary`, `new_in`), the platform files present |
| `/help/<guide>/` | What the feature is and how it works, then a choice of system | `index.md` |
| `/help/<guide>/<platform>/` | A strip of plain links to the same guide on the other systems it covers, a sidebar of topics, the summary, the steps with screenshots and numbered tap markers, "Only on <system>" notes, related links, and "Did this help? Yes / No, contact us" | `index.md` (`summary`, `related`), `<platform>.md` |
| `/help/<platform>/` | That system's own topics first, then every shared guide linked to its variant for that system, in the home page's topic order | every guide with a file for that platform |
| `/help/faq/` | Every FAQ entry grouped by topic, each note labelled "Only on <system>" | `faq/*.md` |

A guide with one platform file is a platform-only topic: it lives in
"Installation and permissions" and has only its variant page. A guide's
"new in" tag on the category page shows the guide's `new_in`, or else the
newest platform `new_in`, with the systems it applies to.

"Did this help? Yes" leads to the guide's related links and counts nothing
(`user-confirmed`, 2026-12-15). "No, contact us" opens the support page.

The Popular list is chosen by hand at each release: one or two guides for
what the release adds, then three fixed ones (`user-confirmed`,
2026-12-15). For 1.9: Give a website a daily limit; Start your first
pause; Sync an iPhone and a Mac; Plan a pause with a schedule. The
maintainer kept these titles, which are also the titles of the guides they
open (`user-confirmed`, 2026-12-15).

## In the applications (built by `HELP-003`)

- **FAQ.** Bundled with the application from the same files, so it works
  offline in every shipped language. About Posato opens it. It groups the
  entries by the same topics and shows only its own platform's notes. An
  entry with a guide link opens `/help/<guide>/<its platform>/` on
  `posato.app`.
- **Guides** are web-only. The application opens a guide's variant for its
  own platform in the application's language, and the link carries no
  identifier, query, or device data.
- **"What's new"** shows once after an update, with the two or three
  features of `whats-new/<version>.md` whose `platforms` include its own.
  Each leads to its `target`, a screen of the application or a guide. The
  record that the sheet was shown stays on the device.
- **"?" entry points** open the guide named here for the application's own
  platform:

| Where | Guide |
| --- | --- |
| Session's Daily limit section, and the Daily limit dialog | `daily-limit` |
| The Open briefly dialog | `open-briefly` |
| A set's Apps tab | `choose-apps` |
| The **Take a break?** question in Session | `take-a-break` |
| **History** in Schedules | `schedule-history` |
| Session's **iCloud** row, and its **Folder sync** row | `sync-iphone-and-mac`, `folder-sync` |
| The **Sync needs attention** notice | `sync-needs-attention` |
| The Mac's **Restrictions need attention** notice | `website-still-opens` |

## FAQ questions

Grouped by topic in `help.yaml` order. The identifier is the file name.

- **Getting started:** What does Posato do, and what does it not do?
  (`what-posato-does`) Which devices does it run on? (`devices`) Is it
  free, and does it need an account? (`free-and-account`) What does Posato
  know about me? (`privacy`)
- **Pauses:** Can I end a pause early? (`end-early`) Why did a website open
  during a pause? (`website-opened`) What happens to apps that are open
  when a pause starts? (`open-apps`) What is a daily limit, and when does
  it renew? (`daily-limit`) How is "Open briefly" different from a daily
  limit? (`open-briefly-or-limit`)
- **Pause sets and limits:** What is a pause set? (`pause-set`) Does a
  paused website cover its subdomains? (`subdomains`) Why are apps chosen
  on each device separately? (`apps-per-device`) Can I move my sets to
  another device without sync? (`move-sets`)
- **Schedules:** Does a schedule start when Posato is closed?
  (`schedule-closed`) What is a break, and how many can I take? (`breaks`)
  Why does the history show blank days? (`blank-days`)
- **Sync:** iCloud or a folder: which should I choose? (`icloud-or-folder`)
  How fast does a pause reach my other devices? (`sync-speed`) What if I
  lose the workspace key? (`lost-key`) How do I stop syncing with one
  device? (`stop-one-device`)
- **Installation and permissions:** Why does Posato need these
  permissions? (`permissions`) How do I update Posato? (`update`) How do I
  remove Posato completely? (`remove`)
- **Troubleshooting:** A website still opens during a pause.
  (`website-still-opens`) My other device did not start the pause.
  (`pause-not-started`) "Sync needs attention" appears.
  (`sync-needs-attention`) Restrictions need attention on my Mac.
  (`restrictions-need-attention`)

## Guides

Systems: iPhone I, Mac M, Android A, Linux L, Windows W. The systems of
each guide were checked against the code and the verification feature map,
and the example guide's screens against the running applications; the
corrections to the brief's draft are in the
[execution record](../tasks/executions/help-001-help-model.md).

| Topic | Guide (identifier) | Systems | New in 1.9 |
| --- | --- | --- | --- |
| Getting started | Set up Posato after installing (`set-up`) | I M A L W | |
| Getting started | Start your first pause (`first-pause`) | I M A L W | |
| Pauses | Start a pause and end it early (`start-a-pause`) | I M A L W | |
| Pauses | Open a website briefly during a pause (`open-briefly`) | I M A L W | |
| Pauses | Give a website a daily limit (`daily-limit`) | I M A L W | all |
| Pauses | Notifications when a pause starts or ends (`pause-notices`) | I M | I: the notification of a pause from another Apple device |
| Pauses | Keep Posato running with its window closed and open it at login (`keep-running`) | M L W | |
| Pause sets and limits | Create and use pause sets (`pause-sets`) | I M A L W | |
| Pause sets and limits | Add websites, with their subdomains (`add-websites`) | I M A L W | M A L W |
| Pause sets and limits | Choose apps to pause on this device (`choose-apps`) | I M A L W | |
| Pause sets and limits | Export and import pause sets (`export-import`) | I M A L W | |
| Schedules | Plan a pause with a schedule (`schedule-a-pause`) | I M A L W | |
| Schedules | Take a break in a scheduled pause (`take-a-break`) | I M A L W | |
| Schedules | Read the history of scheduled pauses (`schedule-history`) | I M A L W | |
| Sync | Sync through a folder (`folder-sync`) | I M A L W | |
| Sync | Add a device with a pairing code (`pairing-code`) | I M A L W | |
| Sync | Remove a workspace (`remove-workspace`) | I M A L W | |
| Sync | Sync an iPhone and a Mac (`sync-iphone-and-mac`), through iCloud | I M | |
| Installation and permissions | Install Posato (`install`) | I M A L W | |
| Installation and permissions | Update Posato (`update`) | I M A L W | |
| Installation and permissions | Remove Posato (`remove`) | I M A L W | |
| Troubleshooting | A website still opens during a pause (`website-still-opens`) | I M A L W | |
| Troubleshooting | A pause did not reach another device (`pause-not-reached`) | I M A L W | |
| Troubleshooting | Sync needs attention (`sync-needs-attention`) | I M A L W | |

What differs between the variants of a shared guide, and so needs an
"Only on <system>" note or its own steps:

- `daily-limit`: **Close now** is only on the Mac; the notification at the
  end of a window is only on the Mac and iPhone, and only the Mac's says
  how many minutes are left.
- `pause-notices`: Android, Linux, and Windows post no notification when a
  pause starts or ends. The iPhone's notification of a pause from another
  device comes only from an Apple device through iCloud.
- `keep-running`: Linux and Windows have **Open Posato at login** in About
  Posato; the Mac has it in Session's **This Mac** options, and its
  one-time setup turns it on.
- `update`: only the Mac updates from inside Posato. The iPhone and Android
  update from their stores, the Android APK by downloading the new one,
  and Linux and Windows by installing the new package over the old one.
- `add-websites`: the iPhone already paused subdomains through Screen Time
  before 1.9.
- `folder-sync` and `pairing-code`: on Linux and Windows the pairing link
  is pasted into the code field. A phone shares the link, and a computer
  copies it.
- `choose-apps`: Linux cannot pause an app started by a script, an
  interpreter, or Flatpak, and Windows cannot pause Microsoft Store apps.
- Rows: the iPhone opens a row's actions with a left swipe, the other
  systems with the row's menu.

## Platform-only topics

One variant each, in "Installation and permissions":

| System | Guide (identifier) |
| --- | --- |
| iPhone | Allow Screen Time (`screen-time`) |
| Mac | Approve the background helper and finish the one-time setup (`mac-setup`) |
| Mac | Allow the pause page in your browser: the Automation permission (`mac-automation`) |
| Mac | Start pauses without the administrator password (`mac-no-password`) |
| Mac | Download Posato for an Intel Mac (`mac-intel`) |
| Linux | The Posato system service (`linux-service`) |
| Linux | The status icon, and a desktop that shows none (`linux-status-icon`) |
| Windows | The installer warning and Smart App Control (`windows-installer`) |
| Android | Allow the VPN, notifications, usage access, display over other apps, and exact alarms (`android-permissions`) |
| Android | Install Posato without Google Play (`android-without-store`) |

Choosing apps on the iPhone is in the shared guide `choose-apps`, so
`screen-time` covers only the Screen Time consent.

## `DESIGN.md` check

Before this row, `DESIGN.md` described the site as a product page,
limits, privacy policy, support, and a not-found page. It had no help
pages, FAQ screen, "What's new" sheet, or "?" entry point, and
`PosatoIcons` had no help icon. The maintainer accepted the four additions
below (`user-confirmed`, 2026-12-15). The authority for them is now
[`DESIGN.md`, "Help and what's new"](../../DESIGN.md#help-and-whats-new),
where `HELP-002` and `HELP-003` read them; the list below is the record of
what was accepted.

- **Help pages.** The site's existing tokens and its 820-pixel column. The
  topic sidebar sits above the steps on a page narrower than 600 pixels,
  and beside them, at most a quarter of the column, from 600 pixels up. The
  platform strip is a row of plain text links with the current system
  marked, not tabs. The "Only on <system>" note uses the notice style of
  surfaceContainer with an outlineVariant border and a heading. A tap
  marker is a filled primary circle with its number in the surface color,
  the same badge on the screenshot and beside the step that cites it.
- **FAQ screen.** A secondary screen under About Posato, like Licenses:
  topic headings, then disclosure rows whose answer opens in place, and a
  "Read the guide" quiet button where the entry links one.
- **"What's new" sheet.** A sheet on iPhone and Android and a dialog on
  computers, shown once after an update: the version, two or three
  features each with a title, a sentence, and a quiet button to its
  target, and one **Continue**.
- **"?" entry point.** A new `PosatoIcons` symbol, a question mark in a
  circle drawn in the existing stroke, as a quiet icon button with the
  accessibility label "Help: <guide title>" at the end of the section or
  dialog title it belongs to.
