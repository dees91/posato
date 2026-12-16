# Execution: `QUALITY-029`

- **Brief:** [`../specifications/quality-029-guide-screenshots.md`](../specifications/quality-029-guide-screenshots.md)
- **Status:** `done`
- **Review tier:** `standard`
- **Implementer:** implementation agent
- **Reviewer:** independent review agent
- **Branch:** `quality-029`
- **Updated:** 2026-12-16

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
- Linux frames come from java-atk-wrapper, which counts each element's parent offset twice: an element's reported offset from its parent is its true offset plus the parent's own. The first Linux run drew every marker off its element. The guest helper now undoes the doubling from the window down, and the corrected frames matched the screenshot for every element checked. Taps on Linux go by accessible action, so only the markers, their check for duplicates, `near` ranking, and the scroll wheel's point read these frames.
- After `DESIGN-007` (#297) the sample guides open a row's menu by its id, `targets_website_menu`, and the domain in its label, and `flow set` finds the websites a set already has by the same button. Before it, they picked the button by its place among those whose label holds the domain.
- Against `HELP-001`'s own `iphone.md`, `row-actions` was captured in English and Polish and `limit-dialog` in English; the Polish `limit-dialog` failed because its reach swipes the row while the set's page is still sliding in. A `waitFor` on the row after the tap, as the driver's sample has, avoids it. This note goes to `HELP-001` with the others below.

- New dependency: `org.snakeyaml:snakeyaml-engine` 2.10 in the driver only, to read the guides' YAML front matter. It is Apache-2.0, has no runtime dependencies, implements YAML 1.2, and builds only maps, lists, and scalars, never arbitrary objects.

## Completed-change review

- **Verdict:** three independent reviews, no Critical findings. The third, on the Linux frame correction, found no Required issues; its Recommended fixes, stale comments about Linux frames and the walk's assumptions stated in the helper, are applied. The first, on the interim JSON list, asked for the evidence still pending then. The second, on the `HELP-001` format, found two Required issues, both fixed: the YAML dependency had no recorded review, and the relay failed with a raw exception for a guide directory without `mac.md`. Accepted Recommended fixes: every target ends a run in English, the wait after a launch ignores the window title and a refused snapshot, the relay's 30-minute limit and the scope of the website check are documented, and the guide id must be an identifier. Declined: the `flow set` envelope still lists every `--website`, and unknown keys in a screen are still ignored, since the format adds fields such as `new_in`.
- **Pull request review:** five findings. Four are fixed, each with a regression test that failed first: a marker outside the image is refused, `--artifacts` stays on the host with `--vm`, `--out` receives only the images the current run took, and the Linux and Windows crop is the part of the window the screen shows. The fifth, the OneDrive reminder over marked controls on Windows, moves to `QUALITY-030` by maintainer decision.

## Verification

Each run started from a set-up Posato with no data, and each image was checked by eye for the screen, the language, and the marker positions.

| Check run | Result | Evidence |
| --- | --- | --- |
| `guide capture` on the `posato-android` emulator, sample guide, `en,pl`, with setup | 6 images, 4 markers each language | run `20261215-131700-9ea0` |
| The same on the test iPhone | 6 images | run `20261215-133245-2de5` |
| `HELP-001`'s own `iphone.md` on the test iPhone | 3 images, then the Polish `limit-dialog` failed as described under Result | run `20261215-133026-4508` |
| `guide capture -t desktop --vm primary`, setup and the first two screens | Session failed before the wait for its limit choices was added | run `20261215-141300-c926` |
| The same with `--skip-setup` after that fix | 6 images, markers drawn on the host | run `20261215-141447-c339` |
| Android, two screens in Polish after the review fixes | passed, and Posato ended in English | run `20261215-135321-78b8` |
| `guide capture -t linux`, sample guide, `en,pl`, with setup, before the frame correction | 6 images, every marker off its element | run `20261215-210107-5047` |
| The same after the correction | 6 images, markers on their elements | run `20261215-214808-1825` |
| The same at the head, after the review's text fixes, on a fresh clone | 6 images, markers on their elements | run `20261215-220409-2d3f` |
| `guide capture -t windows`, sample guide, `en,pl`, with setup | 6 images, markers at their elements' bounds, but the clone image's OneDrive reminder hides the control under marker 1 in the English `row-menu` and under marker 3 in `limit-dialog`, so these images cannot be published | run `20261215-211604-236e` |
| `./gradlew quality` after the pull request review's fixes | passed | local |
| `guide capture -t desktop --vm primary` after those fixes, with setup, `en,pl`, `--artifacts` and `--out` | 6 images, markers on their elements; the run landed under the `--artifacts` directory and the images under `--out` | run `20261216-013718-7e51`, under `build/verification/quality-029/artifacts/` |
| The same with `--skip-setup`, `--human`, and a named `--run-id`, then `--screen row-menu --language pl` with the same id and another `--out` | 6 images, then only the one image of the second run | run `20261216-quality-029-mac` |
| `guide capture -t linux` after those fixes, with setup, `en,pl`, on a fresh clone | 6 images, markers on their elements | run `20261216-014608-d75d` |
| `guide capture -t windows` after those fixes, with setup, `en,pl`, one run per screen | 6 images, but 8 pixels of the taskbar at the bottom edge: a maximized window's invisible border lies over it | runs `20261216-quality-029-win-1`, `-win-2`, `-win-3` |
| The same on a fresh clone after the crop left out that border | 6 images of 1024 by 720 without the taskbar, markers at their elements' bounds; the OneDrive reminder still hides the control under marker 3 in both languages | runs `20261216-quality-029-win-4`, `-win-5`, `-win-6` |
| After the merge of `DESIGN-007`, with setup, `en,pl`, on the Mac clone | 6 images, markers on their elements; then `flow set` with one new website took the set from 2 to 3 websites | runs `20261216-quality-029-mac-2`, `-mac-3` |
| The same capture on the Linux clone | 6 images, markers on their elements | run `20261216-quality-029-linux-2` |
| The same on the Windows clone, one run per screen | 6 images, markers at their elements' bounds; the OneDrive reminder hides the control under marker 3 | runs `20261216-quality-029-win-7`, `-win-8`, `-win-9` |
| The same on the `posato-android` emulator | 6 images, markers on their elements | run `20261216-quality-029-android-2` |
| The same on the test iPhone | 6 images, markers on their elements | run `20261216-quality-029-iphone-2` |

## Blockers and accepted risks

- Linux and Windows waited for disk space first: `posato-control linux create` refused with `DISK_SPACE_LOW` through two waits, of 45 and 60 minutes. Both ran once space was freed, one clone at a time, and each clone was destroyed after its run.
- The Windows clone image shows a OneDrive backup reminder over the bottom right of the screen. It stays after OneDrive's processes are stopped, and the guest agent's UI Automation does not see it, so the driver cannot close it. Answering it once in the golden image should remove it; that work is `QUALITY-030`, and Windows images are published only after it.
- The marker style, Clay with a white edge and a number, is accepted and stands in `DESIGN.md` (`mandate-accepted`, mandate 2026-12-15). The step badge on the help pages keeps the site's primary color.
- The `swipeLeft` marker shape is drawn by code no run has exercised yet: no screen in the sample or in `HELP-001`'s files marks a swipe.

## Final

- **Status:** `done`
- **Outcome:** `guide capture` ran on all five targets in English and Polish, and again on all five after the review fixes and the merge of `DESIGN-007`. Windows images wait for `QUALITY-030` before they can be published.
