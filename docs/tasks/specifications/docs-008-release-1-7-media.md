# `DOCS-008`: Prepare the public packaging for Posato 1.7

- **Review tier:** `standard`
- **Tier reason:** The limits page, README, site, privacy policy
  translations, store text, and release notes change no product behavior,
  but they make the first public claims about the history of scheduled
  pauses and the 1.7 fixes in six languages; one independent
  completed-change review covers claim accuracy, translations, synthetic
  captures, and links, and an independent copy review covers the public
  English text.
- **Dependencies:** `SESSION-012`, `SESSION-011`, `HISTORY-002`,
  `SCHEDULE-008`, `MACOS-032`, and `ANDROID-004` are merged, so the captures
  show the final 1.7 interface. `RELEASE-011` publishes the files this row
  links.
- **Integration group:** `PR-RELEASE-1-7-MEDIA`, wave R1.7/W2.
- **Authority:** [release roadmap](../release-roadmap.md),
  [the history decision](../../product/history-decisions.md),
  [DESIGN.md](../../../DESIGN.md),
  [availability and limits](../../product/limits-and-platforms.md),
  [`PRIVACY.md`](../../../PRIVACY.md), the
  [localization guide](../../development/localization.md), and the
  [`DOCS-007` brief](docs-007-release-1-6-media.md) (the recipe this row repeats).
- **Record:** [docs-008-release-1-7-media.md](../executions/docs-008-release-1-7-media.md)

## Outcome

`RELEASE-011` can publish 1.7 without writing or capturing anything: the
limits page, the README, `posato.app`, the privacy policy translations, the
App Store description and What's New, the Google Play description and
release notes, the update feed notes, and the GitHub release notes describe
Posato 1.7, the calm history of scheduled pauses, and its fixes, in every
shipped language, with real History screenshots.

## Boundaries

- **Merge.** `agent-delegated` (2026-12-05): the pull request goes to
  `babysit-pr` and merges when reviewed, before `RELEASE-011`, as the owner
  chose for 1.5 and 1.6, so `posato.app` shows the 1.7 copy and file names
  before the release. Nothing is uploaded to App Store Connect or Google
  Play and no GitHub Release is edited; that is `RELEASE-011`. The privacy
  policy takes the merge date as its effective date in every language.
- **Copy.** History is described within the decision's limits: kept on each
  device, never synchronized or exported, no counts or streaks, "ran as
  planned" is not proof of enforcement. The fixes are named only where the
  surface's readers meet them. Every site page and store listing changes in
  all six shipped languages; the App Store text names no other mobile
  platform. Clarity review, no em or en dashes in public copy.
- **Privacy.** The five `PRIVACY.md` translations gain the history text that
  `HISTORY-002` added to the English policy.
- **Media.** Only new things, as in `DOCS-007`: History with recorded days on
  the Mac in a Tart VM and on Posato's Android emulator, synthetic sets and
  schedules, the days made by moving the guest clock, never by writing the
  database. A new still pairs the two. Existing stills, the hero, and the
  social preview stay, since no screen they show changed.
- **Non-goals:** product or in-app copy, new App Store or Play screenshots,
  and the verified platform matrix, which `RELEASE-011` updates from its own
  checks.

## Acceptance

- `AC-01`: the limits page carries the history limits in English and in
  every translated limits page, and its Availability section names 1.7.
- `AC-02`: the README and `posato.app` in every language describe the
  history with real Mac and Android screenshots and synthetic content, name
  the 1.7 file names, and the site builds.
- `AC-03`: the App Store and Google Play text in every language has the 1.7
  description, What's New, and Play release notes within their limits.
- `AC-04`: the update feed notes and the GitHub release notes for 1.7 are
  ready, the latter in the execution record.
- `AC-05`: the `PRIVACY.md` translations match the English history text.

## Verification

<!-- Unattended by default (AGENTS.md): macOS in a Tart VM with --vm, never on the host Mac; iOS on the test iPhone. -->

- `website/` build and a check at phone and wide widths; `video/`
  `npm run media`.
- Capture runs cited by their ignored run directories; a privacy scan of
  every new tracked PNG.
- `./gradlew quality`.

## Decisions or blockers

- None open; decisions taken under the maintainer's overnight delegation
  are recorded as `agent-delegated` in the execution record.
