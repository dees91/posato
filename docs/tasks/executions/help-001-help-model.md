# Execution: `HELP-001`

- **Brief:** [`help-001-help-model.md`](../specifications/help-001-help-model.md)
- **Status:** `done`
- **Review tier:** `standard`
- **Implementer:** implementing agent
- **Reviewer:** independent review agent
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
   on" note, and drive every screen they name on the test iPhone and, disk
   permitting, the Mac in a Tart clone.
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
  the `DESIGN.md` additions, all accepted (see "Maintainer decisions").
- The examples are the guide `daily-limit` (iPhone and Mac blocks, an
  "Only on" note in each) and the FAQ entry `end-early`. The other three
  blocks of `daily-limit` come with `HELP-004`.
- Corrections to the brief's draft lists, from the code and the feature
  map. Notifications when a pause starts or ends exist only on the iPhone
  and the Mac. Subdomains are new in 1.9 on the Mac, Android, Linux, and
  Windows, not on the iPhone. The iPhone's choosing of apps moves from the
  platform-only topic to the shared `choose-apps` guide. The Mac gains a
  platform-only topic for starting pauses without the password, and
  Android's permissions topic adds notifications. The Popular list's "Sync
  an iPhone and a Mac" and "Plan a pause with a schedule" became the
  titles of the iCloud and schedule guides.
- Gaps for `QUALITY-029`: the Mac website row's menu button has no id, so
  the Mac `row-menu` and `limit-dialog` screens cannot be reached in every
  language. Synthetic set and website names stay English in every
  language. A `window-open` screen spends the day's allowance, so each
  language starts from fresh data or a new day.

## Completed-change review

- **Verdict:** changes-required, then corrected.
- **Critical or Required findings:** the iPhone `window-open` reach waited
  for a choice to become disabled, but Session removes the choices once a
  window opens; the FAQ example said only the Mac's menu bar has **End
  session early…**, while the Linux status icon and the Windows
  notification area have it too; the product page cited corrections the
  record did not hold yet.
- **Resolution:** the reach waits for the choices to go and starts by
  tapping its destination; the FAQ has a note for each computer; this
  record holds the corrections.
- **Advisory findings taken:** the fallback for a guide without the
  application's platform, the expiry of the "new in" tag, where fixed
  labels live, matching translated "What's new" features by `id`, and
  prose fixes in the guide and the product page.

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| `verifyEnglishText`, `verifyWikiLog`, `verifyRoadmapRevision`, `verifyMandateProvenance` | pass | after the last correction |
| Front matter and YAML parse | pass | the reviewer parsed every block |
| iPhone `row-actions` and `limit-dialog` reach, on the test iPhone | pass | run `20261215-125940-d8be`: the swipe shows **Remove**, **Open briefly…**, and **Daily limit…**; the dialog shows the five choices and **Save** |
| iPhone `session-limit` and `window-open` reach | pass | run `20261215-130045-e0d7`: **Daily limit** lists the website with **5 min**, **10 min**, and **15 min**; after **5 min** the choices go and the row reads "Open until HH:MM · 25 min left today" |
| Mac screens in a Tart clone | blocked | `posato-control vm create --line primary` refused with `DISK_SPACE_LOW` (exit 3); the Mac steps rest on the feature map's verified recipe for daily limits |

## Blockers and accepted risks

- The Mac run waits for disk above the driver's reserve; `QUALITY-029`
  drives the Mac screens when it takes them, and the two Mac gaps above
  stay listed in `mac.md`.
- The iPhone session run used a pause another verification had left
  running on the test iPhone, so one 5-minute window of that pause's
  website was spent; the set this run created was deleted.

## Maintainer decisions

All `user-confirmed` on 2026-12-15; no HELP-001 decision is left open.

- The help product page is accepted, with the corrected lists in "Result":
  pause notifications only on the iPhone and the Mac, subdomains new in 1.9
  everywhere but the iPhone, the iPhone's choice of apps inside the shared
  `choose-apps` guide, and the two added platform-only topics.
- The Popular list keeps its guide titles: Start your first pause, Sync an
  iPhone and a Mac, Plan a pause with a schedule, and the release's new
  guide.
- The four `DESIGN.md` proposals are accepted and now stand in
  `DESIGN.md` under "Help and what's new": the topic-first `/help` layout
  with the "Your system" row and the platform strip, the offline FAQ
  screen under About Posato, the "What's new" sheet shown once after an
  update, and the "?" icon that opens the guide for the running system.

## Final

- **Status:** `done`
- **Outcome:** met; the maintainer accepted the product page and the
  `DESIGN.md` additions. The Mac screens are unverified for the reason
  above.
