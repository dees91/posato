# Execution: `QUALITY-031`

- **Brief:** [`../specifications/quality-031-guide-images.md`](../specifications/quality-031-guide-images.md)
- **Status:** `done`
- **Review tier:** `standard`
- **Implementer:** implementation agent
- **Reviewer:** independent review agent
- **Branch:** `quality-031`
- **Updated:** 2026-12-16

## Plan

1. Capture every Android guide on the `posato-android` emulator and every iPhone guide on the test iPhone, one guide per fresh install, all six languages.
2. Capture the Linux and Windows guides, each in its own clone, destroyed before the next.
3. Show the Mac `scrollTo` fault in a clone, fix it, then capture the Mac guides and the blog screens.
4. Shrink the images without loss, look at each, commit them, and check the site build for placeholders.
5. Independent completed-change review, then the closeout.

## Result

- 1,080 images are committed under `docs/help/screenshots/`, one for each screen without a `gap` on its platform, in `en`, `pl`, `de`, `fr`, `es`, and `pt`. `oxipng -o max --strip safe` shrank them, and a pixel comparison of each with its original found no difference.

  | Platform | Images | Size after shrinking |
  | --- | ---: | ---: |
  | Android | 204 | 20.6 MiB |
  | iPhone | 198 | 22.5 MiB |
  | Mac | 252 | 24.4 MiB |
  | Linux | 216 | 9.6 MiB |
  | Windows | 210 | 4.9 MiB |
  | Total | 1,080 | 82.1 MiB |

- Each guide ran from a new install: `launch --fresh --language en`, then `flow onboard` on Android, Linux, and Windows, and the first-install skip on the Mac and the iPhone. On the iPhone the skip allows Screen Time as `fixtures/scenarios/screen-time-consent.json` does; without it the Session screens read "Restrictions need attention".
- The Mac `scrollTo` fault from `QUALITY-030` is fixed. In the guest the wheel went to a point another window covered, and a page just launched ignored the first wheel. The bridge now turns the wheel at a point no other window covers, moves the pointer there first, skips the cursor's own window, and turns it again, up to five times, until the page's rows move. `remove/mac` and `mac-no-password/mac` are captured and their `gap` lines removed.
- On the Mac a button's accessibility help merges its children's descriptions, such as "session_preset_1_h, 1 hour", so a query by id did not find it. The bridge and `desktopControlId` now take the leading part when it has the shape of a control id.
- On Linux and Windows `scrollTo` stopped with the element at the window's foot, and the images showed a control cut off: on Linux **Sync now** in German, Spanish, and French, and on Windows **Review session** as a two-pixel sliver. Both now scroll until the whole element is 48 pixels inside the page, or until the page stops at either end with part of the element in view; Android keeps its rule, since its tap lands at the element's center. On the iPhone **Choose folder…** sat half under the tab bar; `scrollTo` there now also waits until the element ends above the bar.
- The schedule guides set up a schedule on the default set, which was empty, so their screens showed nothing to pause. They now create a Work set with `example.com` and pass `--set Work`. They wait for **Add schedule** before tapping it, since it renders late on the desktop, and on the desktop and Android they wait for the start time instead of **Save schedule**, which German pushes below the window on Android.
- Five screens stay gaps, each with its cause in its file: `website-still-opens/mac` (a failed apply needs the host's network switch during the pause), the `blog-posato-1-8` iPhone and Mac screens (an iCloud workspace with a long history; a "Syncing" state shorter than the capture's wait), and the `blog-posato-1-9` Android and iPhone screens (the browser's own page; a system notification).
- Decisions (`user-confirmed`, 2026-12-17): the images use the light appearance on every target, and the iPhone was set back to dark afterwards; the schedule guides use a Work set rather than the default set.

## Completed-change review

- **Verdict:** one independent review, no Critical findings and one Required, fixed. With the new rule, Linux `scrollTo` threw ELEMENT_NOT_FOUND for an element in the top 48 pixels of a page scrolled back to its start, since only the forward end accepted a partly shown element. `PageScroller` now accepts it at either end, and `PageScrollerTest`, written first, failed on it before the change.
- Accepted Recommended fixes: the end rule applies only on Linux and Windows, since on Android it took an element whose center stayed off the page as reached, and a tap there lands at the center (the same test failed on it before); the posato-control README says that iOS accepts an element still under the bar after three pans; the wiki notes the Mac correction.
- Declined: skipping the iOS bar check for an element in the bar itself or in a sheet over it, since the extra pans stop after three, as for an element that never reports itself hittable; the Optional slower Mac wheel at a page's end and a unit test of the merged control id, which the before and after runs cover.

## Verification

Each capture ran `guide capture --language en,pl,de,fr,es,pt` with the guide's setup, after the new install above. Each image was looked at in a sheet per guide with the six languages side by side, and a script checked that no marker touches an image's edge and that no image is black.

| Check | Result | Evidence |
| --- | --- | --- |
| Mac `scrollTo` to **Remove this Mac** before the fix, in a clone | failed: the Session page stayed where it was, ELEMENT_NOT_FOUND | runs `q031-mac-remove-baseline2`, `-baseline3`, `q031-mac-loop4` |
| The same after the fix, 20 times in a row, and 15 times right after launch | passed | runs `q031-mac-fixed-loop1` to `-loop20`, `q031-mac-early-d1` to `-d15` |
| Mac `first-pause` before and after the control-id fix | ELEMENT_NOT_FOUND `id=session_preset_1_h`; then passed in six languages | runs `q031-mac5-first-pause`, `q031-mac-idfix-first-pause`, `q031-mac6-first-pause` |
| Linux `pause-not-reached` before and after the scroll fix | **Sync now** cut at the foot in three languages, 22 of its 44 pixels shown; then whole in all six | runs `q031-linux-pause-not-reached`, `q031-linux2-pause-not-reached` |
| Windows `first-pause` before the scroll fix, and `start-a-pause` on the same page after it | **Review session** two pixels high; then whole | runs `q031-windows-first-pause`, `q031-windows-start-a-pause`, `q031-windows2-first-pause` |
| iPhone `folder-sync` before and after the tab-bar fix | **Choose folder…** half under the tab bar; then clear of it | runs `q031-iphone2-folder-sync`, `q031-iphone5-folder-sync` |
| Android captures, emulator | all 204 images | runs `q031-android-*`, `q031-android2-*`, `q031-android-wo-*` |
| iPhone captures, test iPhone | all 198 images | runs `q031-iphone2-*`, `q031-iphone4-*`, `q031-iphone5-*`, `q031-iphone6-*` |
| Mac captures, clone | all 252 images; `update` from a package built with `--update-feed` | runs `q031-mac5-*` to `q031-mac8-*`, `q031-mac9-update` |
| Linux captures, clone | all 216 images | runs `q031-linux-*`, `q031-linux2-*` |
| Windows captures, clone | all 210 images; `first-pause` and `daily-limit` again in a new clone, after Windows' activation notice appeared in the first one | runs `q031-windows-*`, `q031-windows2-*` |
| Lossless shrinking | every image identical in pixels to its original | local |
| `npm run build` in `website/`, then a search of `dist/` for `screen-missing` | 1,002 pages; the placeholder only on `website-still-opens/mac`, in each of the six languages; no em or en dash | local |
| `PageScrollerTest` before and after the review fix | two of three failed: ELEMENT_NOT_FOUND for the top element, and an Android element reached with its center off the page; then all passed | local |
| `./gradlew :posato-control:check`, `./gradlew quality` | passed | local |

## Blockers and accepted risks

- For a while the test iPhone refused automation (DEVICE_AUTOMATION_LOCKED, "Timed out while enabling automation mode", from `posato-control doctor -t device`) while it reported itself unlocked. It came back without anyone touching it (run `q031-iphone-doctor11`), and the iPhone captures resumed.
- After about three hours the first Windows clone drew Windows' "Activate Windows" notice over the window's lower right corner, in the `daily-limit` images. A new clone took `daily-limit` again without it, and the verify-posato help-guides gotchas say to watch that corner.
- A few Mac screenshots came out black; a relaunch and a new capture cleared them. The cause is `open`.
- On the iPhone, in French and Spanish, the daily-limit row of a website with an open window breaks the name into "exa", "mpl", "e.co" beside the long window status (`daily-limit/iphone/window-open`). The image shows the application as it is; the layout fix is follow-up work outside this row.
- `flow icloud remove`, which timed out in `QUALITY-030`, did not run: no guide's setup links iCloud.

## Final

- **Status:** `done`
- **Outcome:** every declared guide and blog screen without a `gap` has an image in all six languages on its platform, and the site shows the placeholder only on `website-still-opens/mac`. The Mac, Linux, Windows, and iPhone scroll faults failed before their fixes and pass after them.
