# `DESIGN-007`: A visible menu button on a website row

- **Review tier:** `standard`
- **Tier reason:** User interface on every platform. The synchronized model, the helpers, and the privacy boundary do not change, and the menu leads to the dialogs that exist today.
- **Dependencies:** none
- **Integration group:** `PR-ROW-MENU`
- **Authority:** [Release roadmap](../release-roadmap.md) row `DESIGN-007`, revision 64; a clickable mock-up of the iPhone screen, kept outside the repository, that the maintainer accepted on 2026-12-15 (`user-confirmed`).
- **Record:** [`../executions/design-007-row-menu-button.md`](../executions/design-007-row-menu-button.md)

## Outcome

Every website row in a pause set's Websites tab ends in a ⋯ button that opens the row's menu: Edit, Open briefly…, Daily limit…, then Remove in a group of its own. The menu looks and behaves the same on the Mac, iPhone, Android, Linux, and Windows, so a person finds the daily limit without knowing the swipe.

## Boundaries

- On iOS the button is the system menu behind `ellipsis.circle`: a 24 pt icon in a 44 × 44 target, labeled "More actions for <website>", which VoiceOver announces as opening a menu. A tap on the row still edits, and the left swipe keeps Remove, Open briefly…, Daily limit… in that order. Opening the menu closes an open swipe.
- Icons: Edit a pencil, Open briefly… a stopwatch, Daily limit… an hourglass, Remove a trash can. The Mac, Android, Linux, and Windows already draw this menu; they gain the stopwatch, the gap before Remove, and the new label.
- The button has the element id `targets_website_menu` on every platform, so `posato-control`, `QUALITY-029`, and the help guides reach it in every language.
- `DESIGN.md` gives up its rule that an iOS row carries no button besides a switch, for website rows only. Application, schedule, and pause set rows keep their swipes.
- The swipe's "Open briefly…" label no longer breaks inside a word.
- Non-goals: a new action, a change to the Open briefly or Daily limit dialogs, and the iOS sheet that `DESIGN.md` describes for them (reported, not changed).

## Acceptance

- `AC-01` - On each of the five platforms, the ⋯ of a website row opens Edit, Open briefly…, Daily limit…, and Remove, in that order and with those icons, and each item opens the same editor or dialog as the swipe or the row did before.
- `AC-02` - On the test iPhone, a tap on the row edits, the swipe shows its three actions, and pressing ⋯ on a row while another row is swiped open closes the swipe.
- `AC-03` - `posato-control` reaches the button by `--id targets_website_menu` on every target, and the flows and scenarios that open a row's actions use it.

## Verification

- `flow set --window` and `flow set --budget` on the Mac (Tart clone), the test iPhone, the Android emulator, and the Linux and Windows clones, which open the dialogs through the new button.
- A scenario per platform that opens the menu, screenshots it, and removes a website through it; on the iPhone also the swipe, the tap, and the closed swipe.

## Decisions or blockers

- None.
