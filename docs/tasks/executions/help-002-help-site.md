# Execution: `HELP-002`

- **Brief:** [`help-002-help-site.md`](../specifications/help-002-help-site.md)
- **Status:** `done`
- **Review tier:** `standard`
- **Implementer:** implementing agent
- **Reviewer:** independent review agent
- **Branch:** `help-002`
- **Updated:** 2026-12-15

## Plan

1. A build-time reader of `docs/help/` in `website/src/help/`: `help.yaml`
   and `topics.yaml` through `js-yaml`, the Markdown files through Astro's
   own Markdown import, the screenshots through a Vite glob, so new files
   need no change under `website/`.
2. Routes under `src/pages/[...lang]/help/` and `src/pages/[...lang]/blog/`,
   one set of files for every language, and the fixed labels in each
   `chrome.json`.
3. The 1.8 and 1.9 posts in English, then in every shipped language.
4. Build, preview, link check, screenshots, an independent completed-change
   review, and closeout.

## Result

- `AC-01`: `npm run build` makes the help home, the seven topic pages, the
  FAQ, the five platform hubs, the `daily-limit` page and its iPhone and
  Mac variants from the current source, in English only, because no
  translation of `docs/help` exists yet.
- `AC-02`: a temporary screenshot, a Mac-only guide, a complete Polish copy
  of the source, and `Version.xcconfig` at 1.9.0 each changed the built
  site with no edit under `website/`: the image replaced its placeholder,
  the guide built only its variant and appeared on the Mac hub, `/pl/help/`
  appeared, and the "New in 1.9" tag and the 1.9 post showed. A Polish copy
  missing one file, with a changed reference, or without `topics.yaml`
  stopped the build. The temporary files are removed.
- `AC-03`: the 1.8 post and the 1.9 post exist in all six languages. The
  1.9 post appears once `Version.xcconfig` reaches 1.9, so it goes live
  with the release; its date is left for `RELEASE-013`.
- `AC-04`: see Verification.
- Deviations: links to guides `HELP-004` has not written yet (`related`,
  `popular`, the FAQ link, and three in the 1.8 post) are left out or shown
  as plain text and named in the build log; they link once the guides
  land. The Polish support link and page now read "Kontakt", since
  "Pomoc" names help; the maintainer confirmed this (`user-confirmed`,
  2026-12-15). At the maintainer's request the posts carry screenshots:
  each post's screens are declared under `docs/help/blog/` for
  `QUALITY-029` to take, and a post leaves out an image not taken yet.
  Until `QUALITY-029` lands no image exists, and screens that the capture
  cannot reach yet are declared with a `gap`. `js-yaml`, already in the lockfile through Astro, is
  declared for the two YAML files.

## Completed-change review

- **Verdict:** approved on re-check of b39f14d4, after changes-required.
- **Critical or Required findings:** a translation started without
  `topics.yaml` was skipped silently instead of stopping the build.
- **Resolution:** any file under `docs/help/<code>/` declares the language
  and its `topics.yaml` is required (b39f14d4). The same commit takes the
  advisory findings on titled links, a `help:` link for the posts, synthetic
  website names, the resolver and Mac wording, markers in alt text, notes
  naming another system, the strip label, an unused label, and the Polish
  support heading. Declined: rewording the 1.8 post's guide links, which
  turn into links without an edit when `HELP-004` lands.

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| `npm ci && npm run build` | pass | 59 pages |
| Internal links and anchors of `dist/`, no `<script>`, `style=`, `<style>`, em or en dash | pass | 1,368 references; only the existing language links from `/<code>/404/` to `/404/` fail, as on `main` |
| `dist/` served with the `/*` headers of `public/_headers`, headless browser at 375 x 667 and 1440 x 900, light and dark | pass | no console error or CSP violation, no horizontal overflow; screenshots outside the repository |
| `./gradlew verifyEnglishText verifyLocaleLists verifyWikiLog verifyRoadmapRevision` | pass | |

## Blockers and accepted risks

- None. The pages fill in as `HELP-004` and `QUALITY-029` merge.

## Final

- **Status:** `done`
- **Outcome:** met
