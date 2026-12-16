# `QUALITY-031`: Commit the guide and blog images

- **Review tier:** `standard`
- **Tier reason:** Committed images and a driver fix in `posato-control`; no change to the synchronized model, a helper, privacy, or the applications' behavior. A wrong image costs a recapture, not a release.
- **Dependencies:** `QUALITY-029` (#295), `HELP-004` (#298), `QUALITY-030` (#304), all merged.
- **Integration group:** `PR-GUIDE-IMAGES`
- **Authority:** [Release roadmap](../release-roadmap.md) row `QUALITY-031`; [`docs/help/README.md`](../../help/README.md); [`website/README.md`](../../../website/README.md); the `QUALITY-030` record, "Result" and "Blockers"; coordinator mandate of 2026-12-15 (`mandate-accepted`).
- **Record:** [`../executions/quality-031-guide-images.md`](../executions/quality-031-guide-images.md)

## Outcome

Every guide and blog screen declared under `docs/help` has an image for its platform in each of the six shipped languages under `docs/help/screenshots/<code>/`, and the built site shows no "Screenshot coming soon", or the record names each screen that still lacks one and why.

## Boundaries

- `guide capture` runs on the `posato-android` emulator, the test iPhone, and Linux, Windows, and Mac Tart clones, each guide from a fresh set-up Posato, with Posato set to each language in turn.
- The images are shrunk without loss before they are committed; no image is scaled, cropped, or recoloured after the capture.
- The Mac `scrollTo` that leaves the Session page in place in the guest (`QUALITY-030`) is fixed test-first, and `remove/mac` and `mac-no-password/mac` are captured with it.
- A blog screen's `gap` closes where an element id now reaches it; a screen of the browser or a system notification stays a gap.
- `website-still-opens/mac` may stay a gap if no small driver hook lets the capture cause a failed apply.
- If an image shows that a guide step or a UI string is wrong in some language, the copy is fixed in the same pull request under the localization rules.
- Non-goals: no new screens or markers, no video, no change to the site's image pipeline.

## Acceptance

- `AC-01` — Each screen without a `gap` has a committed image on its platform in `en`, `pl`, `de`, `fr`, `es`, and `pt`, and each image was looked at.
- `AC-02` — `npm run build` in `website/` produces no "Screenshot coming soon", or the record lists each placeholder left with its cause.
- `AC-03` — The Mac `scrollTo` fault fails in a clone before its fix and passes after it.
- `AC-04` — The record states the number and total size of the committed images per platform.

## Verification

<!-- Unattended by default (AGENTS.md): macOS in a Tart VM with --vm, never on the host Mac; iOS on the test iPhone. -->

- `guide capture` for every guide and blog file on its target, all six languages.
- The site build and a search of `dist/` for the placeholder.
- `./gradlew :posato-control:check` and `./gradlew quality`.

## Decisions or blockers

- Devices and clones are shared: one Tart clone at a time, the test iPhone and the emulator waited for through `machine-ledger`.
