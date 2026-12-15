# Execution: `QUALITY-029`

- **Brief:** [`../specifications/quality-029-guide-screenshots.md`](../specifications/quality-029-guide-screenshots.md)
- **Status:** `active`
- **Review tier:** `standard`
- **Implementer:** implementation agent
- **Reviewer:** pending
- **Branch:** `quality-029`
- **Updated:** 2026-12-15

## Plan

1. Add `guide capture`: read the screen list, prepare the state in English through the existing flows, then for each language relaunch Posato in it, reach each screen, capture it, find each marker in the accessibility tree, and draw the markers on the image.
2. Map element frames onto the capture on each target, and crop full-screen captures of the Linux and Windows guests to Posato's window.
3. Relay the command into the macOS guest with the list over standard input, and copy the images back to `--out`.
4. Write the daily-limit list for the five platforms and capture it in English and Polish on each target.
5. Document the command in the README, the skill, and the feature map; independent completed-change review.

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
