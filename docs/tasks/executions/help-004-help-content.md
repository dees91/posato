# Execution: `HELP-004`

- **Brief:** [`help-004-help-content.md`](../specifications/help-004-help-content.md)
- **Status:** `done`
- **Review tier:** `standard`
- **Implementer:** implementing agent, with writing agents in their own worktrees
- **Reviewer:** two independent review agents, one for the English and one for the translations
- **Branch:** `help-004`
- **Updated:** 2026-12-15

## Plan

1. Write the English sources by topic in three parallel worktrees, each
   checking its steps, labels, and element ids against the code and the
   feature maps: getting started and pauses (with the daily-limit
   corrections and its three missing blocks); pause sets, schedules, and
   sync; installation, troubleshooting, and the platform-only topics. Then
   "What's new" for 1.9.
2. Run `guide capture` from the `QUALITY-029` branch on the test iPhone and
   the `posato-android` emulator in English, and fix every screen that fails.
3. Translate into `pl`, `de`, `fr`, `es`, and `pt`, one writer per language,
   and add `docs/help/<code>/` to `verifyEnglishText`.
4. Capture again in Polish on both targets; an independent review of the
   whole change, with a back-translation of the four languages the
   maintainer does not read.

## Result

- `docs/help/en/` holds all 27 FAQ entries, the 24 shared guides with a
  file for each system the product page lists, the 10 platform-only
  topics, and `whats-new/1.9.md`: the daily limit on every system, then
  subdomains on the Mac, Android, Linux, and Windows, and the iPhone's
  notice of a pause from another device. Each of `pl`, `de`, `fr`, `es`,
  and `pt` has the same 185 files, and `verifyEnglishText` accepts
  `docs/help/<code>/`; the localization page names the help among the
  steps of a new language.
- `daily-limit` gains its Android, Linux, and Windows blocks. They show the
  same window line as the Mac without **Close now** and post no
  notification, so they need no "Only on" note. The `QUALITY-029` findings
  are in: the iPhone waits for the set's page before a swipe, the Mac
  reaches the row menu by `textContains: example.com, role: button`, and
  each `window-open` screen carries a comment that it spends the day's
  allowance.
- Deviation in an accepted list: the `keep-running` difference in the
  help product page said the Mac has no login switch. The code has **Open
  Posato at login** in Session's **This Mac** options, so the guide and
  that one bullet now say so (`user-confirmed`).
- 64 screens carry a `gap`, because an element has no id, no command
  reaches the state, or the capture failed. The missing ids: Session's iCloud and folder sync
  row, the menu beside **New set**, a set row's menu outside the iPhone,
  the **Pause notifications** switch, the Mac's **This Mac** row and its
  password switch, and the iPhone's **Pause set** picker. The missing
  commands: starting a scheduled pause a few minutes ahead (`take-a-break`),
  a second device for pairing, and a way to show **Restrictions need
  attention** or a Mac update. The failed captures: the iPhone's saved
  schedule (`schedule-a-pause`) and `schedule-history`, and the Android
  review screen of `first-pause`. Each `gap` names its cause, and
  `QUALITY-030` closes them.
- After `DESIGN-007` merged, the `add-websites`, `daily-limit`, and
  `open-briefly` screens on the Mac, Android, Linux, and Windows reach a
  website's menu by its id, `targets_website_menu`, with the website's
  name. These reaches were not captured again. The iPhone keeps the swipe,
  which still works.
- `DESIGN-008` merged after the captures: on the iPhone, **Open briefly…**
  and **Daily limit…** now open the system sheet with the same element ids.
  The iPhone captures of those two choices show the earlier dialog and were
  not taken again.
- Driver findings outside this row: `flow schedule` fails on an iPhone with
  a 12-hour clock (the hour wheel has no `06`); `flow set --make-default`
  does not find the set's menu on the iPhone; on the emulator `flow
  onboard` misses the notification request after `launch --fresh` unless
  the permissions are granted again with `install --grants all`.

## Completed-change review

- **English, verdict:** changes-required, then corrected. 16 Required
  findings in four classes: FAQ answers longer than two sentences;
  claims beyond `PRIVACY.md` or the limits page (one kind of access, local
  notices only, a free Google Play listing); labels and paths the
  repository does not hold (store buttons, Gatekeeper, System Settings
  paths, About This Mac); and steps the code contradicts (the Mac login
  switch, the Android permission order, the folder pairing step, the
  removal of a workspace on other devices). All were fixed after a check
  in the code; none was declined.
- **Translations, verdict:** Polish approved for structure, labels, and
  meaning; German, French, Spanish, and Portuguese changes-required, then
  corrected: the iPhone's own **1h**, the update dialog's labels taken from
  the bundled update library's strings, and four softened or strengthened
  claims. The back-translations of What's new, three FAQ entries, and the
  daily-limit guide match the English in all four languages.
- **Pull request review:** five P2 findings, all accepted and corrected in
  six languages: gaps for the three failed captures; the websites Session
  lists under Open briefly; the device's limit on websites added during a
  pause; Android's first unlock after a restart; and the Mac update, which
  a running pause refuses instead of delaying, also in the `update` guide.

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| `verifyEnglishText`, `verifyWikiLog` | pass | after the last correction |
| Structure of every translation: files, allowed keys, and the order of `{n}`, `screen:`, `guide:`, `faq:`, `[!only]` | pass | 185 files in each of five languages |
| Bold labels against each language's catalogs | pass | about 990 per language; the rest are system or update-library labels |
| `guide capture` on the test iPhone, English | pass | runs `20261215-152546-69db`, `20261215-152744-34eb`, `20261215-152900-2b5b`, `20261215-153235-5d50`, `20261215-153706-8e6b`, `20261215-160331-2376`, `20261215-160538-cf55` |
| The same in Polish | pass | runs `20261215-154800-1c9f`, `20261215-154944-9983`, `20261215-155056-6036`, `20261215-155613-60cd`, `20261215-155936-c27a`, and the two above |
| iPhone `schedule-a-pause`, `schedule-history` | blocked, marked as gaps | `flow schedule` setup fails, as described under Result |
| `guide capture` on the `posato-android` emulator, `daily-limit` in English | pass | run `20261215-161836-b160`: the row menu, the limit dialog, Session's limit, and an open window with 25 minutes left |
| The same, `first-pause` in English and Polish | partial | run `20261215-205643-1719`: the set and length screens in both languages; the review screen failed when the application had not finished launching, so it is marked as a gap |
| The other Android guides, and `daily-limit` in Polish | blocked | another verification drove the same emulator during the runs, its sets appeared in the middle of a capture, and it installed its own build over Posato; `adb` then stopped answering (`COMMAND_FAILED`, "adb did not finish within 120 s"), and a rerun after reinstalling failed in setup with `ELEMENT_NOT_FOUND` (run `20261215-211559-1e36`) |

Mac, Linux, and Windows screens rest on the code, the feature maps, and the
`QUALITY-029` samples; no clone was created for this row.

## Blockers and accepted risks

- The Android captures of every guide but `daily-limit` and `first-pause`
  wait for the emulator to be free of other runs; the steps rest on the
  code and the feature maps until then.
- The gaps above wait for element ids and driver commands; `HELP-002`
  builds a guide with a gap from its steps, without that screenshot.
- The German catalog gives ending a break and ending a pause the same
  label, and spells the Linux service two ways; the help quotes the
  catalog as it is.
- The iPhone app picker's **Save** and **Cancel** are not translated in
  the application, so every language quotes them in English.

## Final

- **Status:** `done`
- **Outcome:** met for the content. The iPhone screens are verified in
  English and Polish; Android only for the two guides above. The screens
  listed under Result stay gaps, and Polish waits for the maintainer's
  reading.
