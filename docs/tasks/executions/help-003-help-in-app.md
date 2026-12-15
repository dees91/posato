# Execution: `HELP-003`

- **Brief:** [`help-003-help-in-app.md`](../specifications/help-003-help-in-app.md)
- **Status:** `active`
- **Review tier:** `standard`
- **Implementer:** implementing agent
- **Reviewer:** pending
- **Branch:** `help-003`
- **Updated:** 2026-12-15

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
  need a failed helper or sync to appear, and are left for a later row.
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

- pending

## Completed-change review

- **Verdict:** pending

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| pending | | |

## Blockers and accepted risks

- None yet.
