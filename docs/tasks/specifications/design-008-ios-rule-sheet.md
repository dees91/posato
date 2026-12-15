# `DESIGN-008`: The iOS rule choices open as the system sheet

- **Review tier:** `standard`
- **Tier reason:** User interface on iOS only. The synchronized model, the helpers, and the privacy boundary do not change, and the sheet shows the same choices and saves through the same path as the dialog does today.
- **Dependencies:** none
- **Integration group:** `PR-RULE-SHEET`
- **Authority:** [Release roadmap](../release-roadmap.md) row `DESIGN-008`, revision 66; [`DESIGN.md`](../../../DESIGN.md), "Release 1.6 website windows" and "Release 1.9 daily limits", which name the system sheet on iOS for both choices.
- **Record:** [`../executions/design-008-ios-rule-sheet.md`](../executions/design-008-ios-rule-sheet.md)

## Outcome

On iPhone and iPad, **Open briefly…** and **Daily limit…** on a website row open the system sheet from the bottom of the screen, with a grabber and medium and large detents, in place of the dialog in the middle of the screen. The sheet holds what the dialog holds: the title, the choice groups, the captions, **Cancel**, **Save**, and **Don't open** or **No limit** for a website that already has the rule.

## Boundaries

- A shared `PosatoSheet` component, with the system sheet on iOS through UIKit and the existing dialog on Android, the Mac, Linux, and Windows.
- Behaviour stays as it is: saving one rule clears the other, a save keeps the sheet open and busy until it is stored, and a failed save says so in the sheet. While a save runs, the sheet cannot be pulled down.
- A pull down or Cancel closes the sheet without a change, like Cancel in the dialog.
- The element ids stay, so `flow set --window` and `flow set --budget` keep working.
- Non-goals: the row menu and its button (`DESIGN-007`, #297), any change on another platform, and new copy.

## Acceptance

- `AC-01` - On the test iPhone, **Daily limit…** and **Open briefly…** open the system sheet with a grabber; choosing and pressing **Save** sets the rule and closes the sheet, and the row shows its caption.
- `AC-02` - On a website that has a rule, the sheet offers **No limit** or **Don't open**, which clears it; a limit saved on a website with an Open briefly rule replaces it, and the reverse.
- `AC-03` - Pulling the sheet down closes it without a change.
- `AC-04` - On Android the two dialogs look and work as before.

## Verification

- `flow set --budget` and `flow set --window`, set and off, on the test iPhone, with screenshots of both sheets.
- A pull down on the test iPhone that leaves the rule unchanged.
- `flow set --budget` on the `posato-android` emulator with a screenshot of the dialog.

## Decisions or blockers

- None.
