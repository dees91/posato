# Execution: `QUALITY-029`

- **Brief:** [`../specifications/quality-029-guide-screenshots.md`](../specifications/quality-029-guide-screenshots.md)
- **Status:** `active`
- **Review tier:** `standard`
- **Implementer:** implementation agent
- **Reviewer:** pending
- **Branch:** `quality-029`
- **Updated:** 2026-12-15

## Plan

1. Add `guide capture`: read a guide's source, run its setup commands in English through the existing flows, then for each screen and language launch Posato in that language, reach the screen, capture it, find each marker in the accessibility tree, and draw the markers on the image.
2. Map element frames onto the capture on each target, and crop full-screen captures of the Linux and Windows guests to Posato's window.
3. Relay the command into the macOS guest with the platform file over standard input, and copy the images and setup runs back.
4. Capture the daily-limit guide in English and Polish on each target.
5. Document the command in the README, the skill, and the feature map; independent completed-change review.
6. When `HELP-001` defined its format (#293, `docs/help/README.md`), replace the interim JSON list with that format: YAML front matter per platform file, setup per screen, a fresh launch before each screen, `gap`, and numbered markers with a `swipeLeft` shape.

## Result

- Pending.

## Completed-change review

- **Verdict:** pending

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| Pending | | |

## Blockers and accepted risks

- None yet.

## Final

- **Status:** `active`
- **Outcome:** pending
