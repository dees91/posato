# `DOCS-010`: Prepare the public packaging for Posato 1.9

- **Review tier:** `standard`
- **Tier reason:** The README, site, limits pages, privacy translations,
  store text, and release notes change no product behavior, but they make
  the public claims about daily limits, subdomains, the iPhone's push
  notice, and help in six languages; one independent completed-change
  review covers claim accuracy, translations, and links.
- **Dependencies:** `SYNC-030`, `SYNC-028`, `MACOS-025`, `TARGETS-014`,
  `PLATFORM-007`, `TARGETS-015`, `HELP-002`, `HELP-003`, `HELP-004`,
  `DESIGN-007`, `DESIGN-008`, `QUALITY-030`, and `QUALITY-031` are merged.
  `RELEASE-013` publishes what this row prepares.
- **Integration group:** `PR-RELEASE-1-9-MEDIA`, wave R1.9/W6.
- **Authority:** [release roadmap](../release-roadmap.md),
  [availability and limits](../../product/limits-and-platforms.md),
  [`PRIVACY.md`](../../../PRIVACY.md), the
  [localization guide](../../development/localization.md),
  [releasing](../../development/releasing.md), the
  [1.9 blog post](../../../website/src/pages/_blog/posato-1-9.md), and the
  [`DOCS-009` brief](docs-009-release-1-8-media.md) (the recipe this row repeats).
- **Record:** [docs-010-release-1-9-media.md](../executions/docs-010-release-1-9-media.md)

## Outcome

`RELEASE-013` can publish 1.9 without writing anything: the README,
`posato.app`, the limits pages, the privacy policy translations, the App
Store What's New, the Google Play release notes, the update feed notes, and
the GitHub release notes describe daily limits, subdomains, the iPhone's
notice, steadier Mac pauses, and help in every shipped language, and link
the 1.9 blog post and the guides.

## Boundaries

- **Publication.** `releasing.md` step 1 says the packaging pull request
  merges at publication. Merging deploys `posato.app` and shows the README
  at once, so the pull request merges in `RELEASE-013` step 6, not before,
  unless the maintainer accepts an early merge as for 1.5 to 1.8. Nothing
  is uploaded to App Store Connect or Google Play, and no GitHub Release is
  edited.
- **Copy.** Claims stay within the merged rows' records, the limits page,
  and the blog post. The checkpoint join is not claimed: a person cannot
  tell it from the 1.8 join. The update sentence that `releasing.md` step 2
  requires goes into every What's New and the feed notes. The App Store
  text names no other mobile platform. No em or en dashes in public copy.
- **Privacy.** The five translated privacy pages gain the `SYNC-028`
  changes that `PRIVACY.md` already has; the effective date is
  `RELEASE-013`'s (step 6.1).
- **Media.** The README and site show the 1.9 blog's guide screenshots of
  the daily limit; no store screenshot is retaken.
- **Non-goals:** product or in-app copy, the App Store and Play
  descriptions, and the verified platform matrix.

## Acceptance

- `AC-01`: the limits page and every translated limits page carry the 1.9
  limits, and Availability names 1.9.
- `AC-02`: the README and `posato.app` in every language describe the 1.9
  features, link the blog post and the guides, name the 1.9.0 files, and
  the site builds.
- `AC-03`: the App Store What's New and Google Play release notes in every
  language describe 1.9 within their limits and carry the update sentence.
- `AC-04`: the update feed notes and the GitHub release notes for 1.9 are
  ready, the latter in the execution record.
- `AC-05`: the translated privacy pages match `PRIVACY.md`.

## Verification

- `website/` build, no em or en dash in the built pages, and renders of
  the new step at phone and wide widths.
- `./gradlew quality`.

## Decisions or blockers

- Merge timing needs the maintainer (see Publication).
