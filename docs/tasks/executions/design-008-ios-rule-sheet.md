# Execution: `DESIGN-008`

- **Brief:** [`../specifications/design-008-ios-rule-sheet.md`](../specifications/design-008-ios-rule-sheet.md)
- **Status:** `done`
- **Review tier:** `standard`
- **Implementer:** coding agent
- **Reviewer:** a separate review agent
- **Branch:** `design-008`
- **Updated:** 2026-12-15

## Plan

1. Add `PosatoSheet`: a dialog off iOS, and on iOS a second Compose view controller presented as the system sheet, with the theme of the screen below and the sheet's latest content.
2. Present the Open briefly and Daily limit choices through it, without touching the row menu that `DESIGN-007` changes.
3. Verify on the test iPhone and on the Android emulator.

## Result

- `PosatoSheet` takes a dialog's slots. On iOS, `PlatformSheet` presents a `ComposeUIViewController` as a page sheet with medium and large detents and the grabber, forwards the colors, type, shapes, and press feedback of the screen below, and reports a pull down through the presentation delegate. While a save runs, `modalInPresentation` keeps the sheet up. When UIKit cannot present it within a second, the same content opens as the drawn dialog, as `PlatformAlert` does. Android and the computers pass the slots to the same `AlertDialog` as before.
- The two rule dialogs call `PosatoSheet` with `dismissEnabled = !busy`; their content, ids, and save path did not change.
- Deviation: with scrolling always on, Compose took every drag and only the grabber pulled the sheet down (`observed` on the Simulator). The content now scrolls only when it overflows, so a drag on it pulls the sheet down as on other system sheets.
- `posato-control` gains the iOS scenario action `swipeDown`, a drag from an element to the foot of the screen; XCUITest's own swipe on the title was too short to close the sheet. The scenario `website-rule-sheet-ios.json` and the `verify-posato` feature map cover the sheet.
- `DESIGN.md` names the sheet among the iOS system controls and lists `PosatoSheet`. Only the iPhone was verified; on an iPad the system may show the page sheet differently.

## Completed-change review

- **Verdict:** approved after one correction
- **Critical or Required findings:** one Required: the feature map and `DESIGN.md` claimed the grabber and detents on the iPad without evidence.
- **Resolution:** both texts and the brief now name the iPhone only.
- **Advisory findings:** the sheet dismisses with animation, so a sheet asked for in the 0.3 s after another closes falls back to the drawn dialog (kept: no path opens one so soon); the sheet's background color is set once, so a switch to Dark Mode while it is up leaves its first frame stale; the title's heading semantics sit on a column without merged descendants.

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| `./gradlew quality` | pass | after a Swift line-length fix, a ktlint fix, and one rerun of the iOS Swift tests, whose runner hung before it connected |
| `flow set --budget` and `--window` on the test iPhone: set, replaced, and off | pass | runs `20261215-220705-f2fb`, `20261215-224713-ceb5`, `20261215-224822-8367` |
| `website-rule-sheet-ios.json` on the test iPhone: both sheets, a pull down, Cancel, rules kept | pass | run `20261215-224804-d779` |
| The same on the Simulator, and `flow set` set, replaced, and off | pass | runs `20261215-220106-67ab`, `20261215-220238-154f`, `20261215-220331-732e`, `20261215-220438-b56e` |
| `flow set` on the `posato-android` emulator, set and off, with screenshots of both dialogs | pass | runs `20261215-225159-0b9c`, `20261215-225323-7aff`, `20261215-214523-07e8` |

## Blockers and accepted risks

- On the emulator three `flow set` attempts failed with `ELEMENT_NOT_FOUND` because a lookup ran during an animation or before the launch settled; the dialog was on screen each time, and a retry passed. The same dialog runs on Android as before this change.
- The test iPhone first reported `DEVICE_AUTOMATION_LOCKED`; a later probe passed without help, and one scenario failed with `xcodebuild` exit 65 while another session took the phone. Both passed after the phone was free.

## Final

- **Status:** done
- **Outcome:** met on the iPhone and Android; the iPad was not verified.
