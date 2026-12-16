# Execution: `DESIGN-007`

- **Brief:** [`../specifications/design-007-row-menu-button.md`](../specifications/design-007-row-menu-button.md)
- **Status:** `done`
- **Review tier:** `standard`
- **Implementer:** implementing agent
- **Reviewer:** independent review agent
- **Branch:** `design-007`
- **Updated:** 2026-12-15

## Plan

1. Give the shared item menu an element id for its button, a group gap, and a callback when it opens; draw the iOS system menu with an inline group for Remove.
2. Show the menu on every website row, iOS included, with the stopwatch for Open briefly… and the label "More actions for <website>"; close the list's open swipe when a menu opens; keep the swipe's label inside a word.
3. Update `DESIGN.md`, the `posato-control` flows and scenarios, and the `verify-posato` skill and feature map.
4. Run the flows and scenarios on the Mac, iPhone, Android, Linux, and Windows; then the completed-change review.

## Result

- Every website row in a set's Websites tab ends in ⋯ on all five
  platforms. The Mac, Linux, Windows, and Android already drew this menu
  with the same four items in the same order; they gain the stopwatch for
  **Open briefly…**, a divider before **Remove**, and the label "More
  actions for <website>". The iPhone had only the swipe and now has the
  system menu, with **Remove** as a destructive item in a group of its own.
- The button has the element id `targets_website_menu` on every platform,
  and the menu items keep their ids. On the iPhone the ids are set by key,
  because Kotlin exposes no `accessibilityIdentifier` on `UIButton` and
  a cast to its protocol fails at run time. On a desktop verification
  host an icon button publishes its label as text, so the id and the label
  no longer merge into one string.
- On the iPhone, opening a menu closes the list's open swipe, and a swipe
  label wraps only between words, centered, shrinking to three quarters of
  its size when one word does not fit.
- `flow set --window` and `--budget` open the dialogs through the button,
  the desktop scenarios find the button by id next to its label, and the
  Mac daily-limit guide reaches its two screens, so its gaps are closed.
- The two iOS defects from the mock-up: the "Open briefly…" swipe label
  was in the swipe component and is fixed here. The Daily limit and Open
  briefly dialogs are centered alert dialogs, while `DESIGN.md` describes
  them as the system sheet on iOS. They are a separate component and iOS
  has no system sheet component yet, so this row reports it and does not
  change it.

## Completed-change review

- **Verdict:** no Critical or Required findings, in either pass.
- **First pass, Recommended findings taken:** the iPhone scenario proves
  that the menu closed the swipe; the driver anchors a row's menu by its
  full label, so `window.example` no longer matches `a.window.example`;
  the scenarios use the same anchor; the swipe label's measurement is
  keyed on its inputs. Optional wording fixes in the skill and the feature
  map were taken too.
- **Second pass, on the desktop id correction:** one Recommended finding,
  that the KDoc say the icon gets no description of its own, taken.

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| `./gradlew qualityLint` | pass | after the rebase on `main` |
| Compile and lint of `shared` for the JVM, Android, and iOS | pass | after the last correction |
| Test iPhone: `website-row-menu-ios.json` | pass | run `20261215-144558-98ff`: the menu with the stopwatch, the gap, and the red **Remove**; the swipe closed by the menu; a tap on the row edits |
| Test iPhone: `flow set --window --budget` with `window.example` and `a.window.example` | pass | run `20261215-144630-2e55`: the rule went to `window.example` |
| Android emulator: `website-row-menu-desktop.json` | pass | run `20261215-145850-c3dd`, before the desktop id correction moved the label from the icon to the button |
| Mac clone: `flow set --window --budget` with `window.example` and `a.window.example` | pass | run `20261215-153530-b365` |
| Mac clone: `website-row-menu-desktop.json` | pass | run `20261215-153612-0b41`: Edit, Open briefly…, Daily limit…, a divider, Remove |
| Mac clone: `remove-website-desktop.json` | pass | run `20261215-153714-2f81` |
| Mac clone: the daily-limit guide's reach to the limit dialog | pass | run `20261215-153726-5ebb` |
| Linux clone: `flow set --window --budget` | pass | run `20261215-164702-2928` |
| Linux clone: `website-row-menu-desktop.json` | pass | run `20261215-164756-7809` |
| Windows clone: `flow set --window --budget` | pass | run `20261215-205625-a8c6` |
| Windows clone: `website-row-menu-desktop.json` | pass | run `20261215-205746-1b10` |

## Blockers and accepted risks

- Android was not run again after the desktop id correction, because
  another session was driving the emulator. On Android the correction only
  moves the label from the icon to the button, which the review checked;
  the scenario anchors on that label.
- The iPhone runs predate the correction too. The iOS menu is the native
  one, which the correction does not touch.
- The Daily limit and Open briefly dialogs on iOS stay centered alerts.
  `DESIGN.md` describes the system sheet; that needs its own row.
