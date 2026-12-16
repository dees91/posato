# `HELP-003`: Help inside the application

- **Review tier:** `standard`
- **Tier reason:** New screens, a sheet, and icon buttons in shared Compose on every platform, a build step that reads `docs/help/`, and one device-local table for the sheet. The synchronized model, the helpers, the export format, and the privacy boundary do not change, so no named High-risk reason applies.
- **Dependencies:** `HELP-001` (merged, #293). `HELP-004` (#298) writes the content and may land later, so the build bundles whatever `docs/help/` holds.
- **Integration group:** `PR-HELP-APP`
- **Authority:** [Release roadmap](../release-roadmap.md) row `HELP-003`; [help product page](../../product/help.md), "In the applications"; [help source format](../../help/README.md); [`DESIGN.md`](../../../DESIGN.md), "Help and what's new".
- **Record:** [`../executions/help-003-help-in-app.md`](../executions/help-003-help-in-app.md)

## Outcome

On iPhone, Mac, Android, Linux, and Windows, About Posato opens a FAQ that works offline in the application's language, a "What's new" sheet shows once after an update to a version that has entries, and a "?" beside the features the product page lists opens that feature's guide for the running system on `posato.app`.

## Boundaries

- The build reads `docs/help/` and bundles it; nothing under `docs/help/` is copied by hand. A language without a help directory, or a file a translation lacks, falls back to English.
- The FAQ shows the entries grouped by `help.yaml` topics, and only the running system's notes. A guide link opens `/help/<guide>/<platform>/`, under `/<code>/` when the language has help, and carries no query, identifier, or device data.
- The sheet compares the bundled version with the last one this device showed; the record stays in a local table that is never synchronized or exported. A new installation records its version when setup finishes and shows no sheet.
- A "?" shows only where its guide exists in the bundle.
- Non-goals: the content (`HELP-004`), the site (`HELP-002`), guides inside the application, a language switch.

## Acceptance

- `AC-01` About Posato opens the FAQ on every platform; an answer opens in place, shows only its own system's note, and **Read the guide** opens the right URL.
- `AC-02` After an update to a version with entries the sheet shows once, with the features for that system, each leading to its target; a new installation and the next launch show none.
- `AC-03` The "?" of the daily limit and Open briefly opens the guide for the running system in the application's language.
- `AC-04` Adding a FAQ entry, a "What's new" file, or a translation to `docs/help/` changes the application with no code edit.
- `AC-05` The FAQ, the sheet, and the "?" buttons have stable element ids, and `posato-control` flows and the `verify-posato` feature map cover them.

## Verification

- `./gradlew quality`, then one representative run per target through `posato-control`: the Mac and Linux and Windows in Tart clones, the test iPhone, and the `posato-android` emulator.
- The sheet needs a version that has entries, so verification builds set `Version.xcconfig` to 1.9.0 locally, after setting up with the committed version, and record it.

## Decisions or blockers

- Decisions taken under the 2026-12-15 mandate are listed in the execution record.
