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

- `posato-control guide capture` reads a guide's platform file in the `HELP-001` format and writes `<language>/<guide>/<platform>/<screen>.png` with numbered markers; `launch --language` sets the language on every target.
- `flow set` on a set that exists adds only the websites it lacks, so a guide's later screen can repeat its set with a daily limit.
- Before each screen the command waits for the launched window to show content: a reach starts with a tap, a tap does not wait, and on Android the first tap once found an empty window.
- Against `HELP-001`'s own `iphone.md`, `row-actions` was captured in English and Polish and `limit-dialog` in English; the Polish `limit-dialog` failed because its reach swipes the row while the set's page is still sliding in. A `waitFor` on the row after the tap, as the driver's sample has, avoids it. This note goes to `HELP-001` with the others below.

- New dependency: `org.snakeyaml:snakeyaml-engine` 2.10 in the driver only, to read the guides' YAML front matter. It is Apache-2.0, has no runtime dependencies, implements YAML 1.2, and builds only maps, lists, and scalars, never arbitrary objects.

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
