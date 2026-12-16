# Execution: `HELP-003`

- **Brief:** [`help-003-help-in-app.md`](../specifications/help-003-help-in-app.md)
- **Status:** `completed`
- **Review tier:** `standard`
- **Implementer:** implementing agent
- **Reviewer:** independent review agent
- **Branch:** `help-003`
- **Updated:** 2026-12-16

## Plan

1. A `buildSrc` task reads `docs/help/` with `snakeyaml-engine` and writes one JSON file per language into the
   shared Compose resources, with the English entry wherever a translation lacks one and the version from
   `Version.xcconfig`.
2. Shared Compose: the FAQ screen under About Posato, the "What's new" sheet on phones and dialog on computers,
   the help icon in `PosatoIcons`, and the "?" buttons of the product page's table, each shown only when its
   guide is bundled.
3. A local table records the last version whose sheet this device showed; setup records the current one.
4. Element ids, `posato-control` scenarios, the `verify-posato` feature file, and one run per target.

## Decisions under the mandate

`mandate-accepted` (mandate 2026-12-15), for the maintainer to confirm:

- **"?" buttons.** This row places them in Session's **Daily limit** section
  and in the **Daily limit** and **Open briefly** dialog titles. The other
  rows of the product page's table sit on a disclosure row (History, iCloud,
  Folder sync), in a system alert (**Take a break?**), or on notices that
  need a failed helper or sync to appear, and are left for a later row. The
  Apps tab is left too: it is a different screen on each system (the Screen
  Time picker on the iPhone, a list of installed applications elsewhere), so
  its "?" needs a place chosen per system.
- **Version.** The sheet compares the version in `Version.xcconfig` at build
  time, by major and minor, so 1.9.1 shows nothing after 1.9.0. A Linux
  verification package reports 1.5.0 at run time, so the run-time version
  could not be used.
- **New installations.** Setup records the current version and shows no
  sheet. A device whose setup finished before 1.9 has no record and sees it.
  The record is written when the sheet appears, so it shows once even if
  Posato is closed with it open.
- **English fallback.** A language without `docs/help/<code>/` shows English
  and links to the English site; a translation missing one file shows that
  entry in English. The help format now says so.
- **Notes.** The FAQ shows its own system's note as a plain paragraph after
  the answer, without an "Only on" label, since there is only one system.
- **Copy.** "Frequently asked questions" and "Read the guide" take the site's
  words in every language; the new strings are "Short answers to common
  questions, also offline", "What's new in Posato <version>", "Show me" for
  a feature that leads to a screen, "Continue", and "Help: <guide title>".
- **Privacy.** No `PRIVACY.md` change: the record is a local setting like
  setup completion, and a link opens the person's browser with no query or
  identifier.

## Result

- `buildSrc` reads `docs/help/` into `files/help/<code>.json` for English
  and each shipped language. The build stops on a release number YAML
  would misread (an unquoted `1.10`), a question under a topic `help.yaml`
  does not list, and a What's new feature whose guide does not exist or
  whose screen the application cannot open.
- About Posato opens **Frequently asked questions**: the questions under
  their topics, each answer opening in place with this system's note only,
  and **Read the guide** where the answer has one.
- What's new shows once per version, as a sheet on the iPhone and Android
  and a dialog on the Mac, Linux, and Windows. A record that cannot be
  read or written shows nothing rather than the sheet at every launch; the
  failed write has a regression test that failed first.
- The "?" sits in Session's **Daily limit** section and in the titles of
  the **Daily limit** and **Open briefly** dialogs. Its id comes before its
  spoken label, so a verification Mac reads the id alone.
- `flow whats-new` waits for **Continue**, since the Mac's tree drops the
  id of a plain text such as the title. Upgrade recipes in `verify-posato`
  and the release checklist now run it first after an update, expecting the
  sheet only for a newer major or minor version with features for the system.
- On Linux and Windows an icon button has no accessible name and publishes
  its id as its description, which the driver read as a label. It now takes
  a nameless button's description as its id when it has an id's shape, and
  a Windows press compares that id; each case had a failing test first.

## Completed-change review

- **Verdict:** two Required findings, both corrected.
- **Required:** the upgrade recipes would stop at the new sheet, so
  `updates.md`, `onboarding.md`, and `releasing.md` now run `flow
  whats-new` first; the builder accepted content the application would
  silently drop, so it now stops on it, with a failing test for each case
  written before the check.
- **Recommended, done:** a failed read of the record shows nothing; help is
  cached per language, since Android changes the language without ending
  the process; an FAQ question says whether pressing it shows or hides the
  answer; the Apps tab deferral is recorded above; the help format names
  the Markdown the application renders.
- **Recommended, declined:** narrowing the task's inputs to skip
  screenshots, since a rerun of the task costs seconds.
- **Optional, declined:** distinct ids per **Read the guide**, keeping open
  answers across navigation, and reading help off the main thread.

## Verification

The runs of the committed tree, with its own version and `docs/help`, are in
the `Verified` lines of the pull request, one per target. That bundle has no
What's new file and no guide for the FAQ entry's **Read the guide**, so they
cover the FAQ, the absent sheet, and the "?".

The runs below are supplemental evidence for the update path and for content
the committed bundle lacks. They are from before the review corrections and
cannot be reproduced from this tree alone: each used a local
`Version.xcconfig` of 1.9.0 and the `docs/help` content of `HELP-004`, copied
in and not committed, and the update path first set up a 1.8.0 build of the
same code. Their FAQ scenarios also waited for **Read the guide**. Run ids
are those of `posato-control`.

| Check run | Result | Evidence |
| --- | --- | --- |
| `./gradlew quality` | passed | after the rebase onto main |
| Android emulator, update | sheet once with `daily_limit` and `subdomains`; absent after a relaunch; record `1.9` | `20261216-002240-f785`, `20261216-002253-f5bf` |
| Android, fresh setup | no sheet, also after a relaunch | `20261215-234822-917e`, `20261215-234836-4080` |
| Android, FAQ and "?" | `faq.json` passed, no note; the browser opened `/help/daily-limit/android/` | `20261216-002307-37e8`, `20261216-002523-7509` |
| iPhone, update over 1.8.0 | sheet once with `daily_limit` and `pause_notice`; absent after a relaunch | `20261215-235124-1b96`, `20261215-235145-8235` |
| iPhone, fresh setup | no sheet, also after a relaunch | `20261215-235703-42ea`, `20261215-235712-d3cd` |
| iPhone, FAQ and "?" | `faq-ios.json` passed, no note; Safari opened the iPhone guide | `20261216-002719-cc27`, `20261216-002853-afab` |
| Mac (`primary`), update | dialog once with `daily_limit` and `subdomains`; absent after a relaunch; record `1.9` | `20261216-013049-a7cf`, `20261216-013106-1c99`, `20261216-013112-c605` |
| Mac, FAQ and "?" | the menu bar note; Safari opened the Mac guide | `20261216-013125-a919`, `20261216-013157-98f9`, `20261216-013213-835d` |
| Linux, update | dialog once with `daily_limit` and `subdomains`; absent after a relaunch; record `1.9` | `20261216-012151-0941`, `20261216-012201-106c`, `20261216-012206-e111` |
| Linux, FAQ and "?" | the status icon note; the https handler received `/help/daily-limit/linux/` | `20261216-012213-5c34`, `20261216-012639-30b1` |
| Windows, update | dialog once with `daily_limit` and `subdomains`; absent after a relaunch; record `1.9` | `20261216-014331-55e4`, `20261216-014403-2b11`, `20261216-014412-5b85` |
| Windows, FAQ and "?" | the notification area note; Edge started with `/help/daily-limit/windows/` | `20261216-014414-fcf9`, `20261216-015811-13eb` |

## Blockers and accepted risks

- Until `HELP-004` merges, `docs/help` on main has no
  `whats-new/1.9.md`, so the application shows no "What's new".
- The Linux golden has no browser and Edge shows no window in the Windows
  clone, so those two "?" checks read the address handed to the system
  instead of a page.
