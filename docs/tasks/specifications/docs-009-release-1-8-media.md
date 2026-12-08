# `DOCS-009`: Prepare the public packaging for Posato 1.8

- **Review tier:** `standard`
- **Tier reason:** The limits page, README, site, privacy policy, store
  text, and release notes change no product behavior, but they make the
  first public claims about sync latency, joins on a long history, and the
  local summary of older synchronized changes, in six languages; one
  independent completed-change review covers claim accuracy, translations,
  and links, and an independent copy review covers the public English text.
- **Dependencies:** `SYNC-029`, `SYNC-027`, `IOS-008`, `SYNC-022`, and
  `DESIGN-006` are merged. `RELEASE-012` publishes the files this row
  links.
- **Integration group:** `PR-RELEASE-1-8-MEDIA`, wave R1.8/W2.
- **Authority:** [release roadmap](../release-roadmap.md),
  [ADR 0006](../../decisions/0006-apple-mvp-encrypted-operation-and-convergence.md)
  (checkpoint and local compaction amendments),
  [availability and limits](../../product/limits-and-platforms.md),
  [`PRIVACY.md`](../../../PRIVACY.md), the
  [localization guide](../../development/localization.md),
  [releasing](../../development/releasing.md), and the
  [`DOCS-008` brief](docs-008-release-1-7-media.md) (the recipe this row repeats).
- **Record:** [docs-009-release-1-8-media.md](../executions/docs-009-release-1-8-media.md)

## Outcome

`RELEASE-012` can publish 1.8 without writing anything: the limits page,
the README, `posato.app`, the privacy policy, the App Store What's New, the
Google Play release notes, the update feed notes, and the GitHub release
notes describe faster and steadier sync and the action feedback in every
shipped language.

## Boundaries

- **Merge.** The pull request goes to `babysit-pr` and merges when
  reviewed, before `RELEASE-012`, as for 1.5 to 1.7, so `posato.app` shows
  the 1.8 copy and file names before the release (accepted by the
  maintainer for this release). Nothing is uploaded to App Store Connect or
  Google Play and no GitHub Release is edited; that is `RELEASE-012`.
- **Copy.** Claims stay within what 1.8 does: a device in use picks up a
  change within seconds, sync is still best effort; a new device joins a
  long iCloud history quickly; local work no longer grows with the history;
  one press links or removes a long-history workspace where it was measured;
  every action shows progress and a failure with a next step. Nothing
  promises the checkpoint join, which needs checkpoints that 1.9.0 is the
  first release to write. The App Store text names no other mobile platform.
  Store availability is claimed only after review. No em or en dashes in
  public copy.
- **Privacy.** `PRIVACY.md` and its five translations describe the local
  summary that replaces older synchronized changes (bounded join phase 3),
  with the planned publication date as effective date.
- **Media.** None. No screen in the existing stills, walkthrough, or store
  screenshots changed; the new progress states are transient.
- **Non-goals:** product or in-app copy, new screenshots, the App Store and
  Play descriptions (no claim in them changed), and the verified platform
  matrix, which `RELEASE-012` updates from its own checks.

## Acceptance

- `AC-01`: the limits page and every translated limits page qualify sync
  latency, and its Availability section names 1.8.
- `AC-02`: the README and `posato.app` in every language describe the
  faster sync and join, name the 1.8 file names, and the site builds.
- `AC-03`: the App Store What's New and Google Play release notes in every
  language describe 1.8 within their limits.
- `AC-04`: the update feed notes and the GitHub release notes for 1.8 are
  ready, the latter in the execution record.
- `AC-05`: `PRIVACY.md` and its translations describe the local summary of
  older changes, with one effective date.

## Verification

- `website/` build, and no em or en dash in the built pages; only paragraph
  text changes, so the phone and wide renders of `DOCS-008` are not repeated.
- `./gradlew quality`.

## Decisions or blockers

- None open; decisions are recorded as `agent-delegated` in the execution
  record.
