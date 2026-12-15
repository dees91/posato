# Execution: `HELP-001`

- **Brief:** [`help-001-help-model.md`](../specifications/help-001-help-model.md)
- **Status:** `active`
- **Review tier:** `standard`
- **Implementer:** implementing agent
- **Reviewer:** pending
- **Branch:** `help-001`
- **Updated:** 2026-12-15

## Plan

1. Publish the source format first, in [`docs/help/README.md`](../../help/README.md),
   with `help.yaml` and the topic names, so that `QUALITY-029` reads the
   screens and tap markers from it while it works in parallel.
2. Check the systems of each guide in the draft lists against the code,
   the feature map, and the running applications where the list is
   uncertain.
3. Write the help product page, `docs/product/help.md`, for the
   maintainer's acceptance: the lists, the site and in-app structure, the
   "?" entry points, and the `DESIGN.md` proposals.
4. Write one FAQ entry and one guide with two platform blocks and an "Only
   on" note, and drive every screen they name on the Mac in a Tart clone
   and on the test iPhone.
5. Independent completed-change review, then closeout.

## Result

- [`docs/help/README.md`](../../help/README.md) is the source format, pushed
  first and kept stable since: `help.yaml`, `topics.yaml`, FAQ entries,
  guides as `index.md` plus one file per system, screens with English
  `setup` commands and language-independent `reach` steps, markers named by
  element query, links by identifier, "What's new" per version, and
  translations under the language code.
- [`docs/product/help.md`](../../product/help.md) holds the lists with
  identifiers, the site and in-app structure, the "?" entry points, and
  the `DESIGN.md` proposals, for the maintainer's acceptance.
- The examples are the guide `daily-limit` (iPhone and Mac blocks, an
  "Only on" note in each) and the FAQ entry `end-early`. The other three
  blocks of `daily-limit` come with `HELP-004`.
- Corrections to the brief's draft lists, from the code and the feature
  map: notices when a pause starts or ends exist only on the iPhone and the
  Mac; subdomains are new in 1.9 on the Mac, Android, Linux, and Windows
  but not the iPhone; the iPhone's choosing of apps moves from the
  platform-only topic to the shared `choose-apps` guide; the Mac gains a
  platform-only topic for starting pauses without the password, and
  Android's permissions topic adds notifications. The Popular list's "Sync
  an iPhone and a Mac" and "Plan a pause with a schedule" became the
  titles of the iCloud and schedule guides.
- Gaps for `QUALITY-029`: the Mac website row's menu button has no id, so
  the Mac `row-menu` and `limit-dialog` screens cannot be reached in every
  language; synthetic set and website names stay English in every
  language; a `window-open` screen spends the day's allowance, so each
  language starts from fresh data or a new day.
