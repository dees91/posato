# Execution: `HELP-003`

- **Brief:** [`help-003-help-in-app.md`](../specifications/help-003-help-in-app.md)
- **Status:** `active`
- **Review tier:** `standard`
- **Implementer:** implementing agent
- **Reviewer:** pending
- **Branch:** `help-003`
- **Updated:** 2026-12-15

## Plan

1. A `buildSrc` task reads `docs/help/` with `snakeyaml-engine` and writes one JSON file per language into the
   shared Compose resources, with the English entry wherever a translation lacks one and the version from
   `Version.xcconfig`.
2. Shared Compose: the FAQ screen under About Posato, the "What's new" sheet on phones and dialog on computers,
   the help icon in `PosatoIcons`, and the "?" buttons of the product page's table, each shown only when its
   guide is bundled.
3. A local table records the last version whose sheet this device showed; setup records the current one.
4. Element ids, `posato-control` scenarios, the `verify-posato` feature file, and one run per target.

## Decisions under the mandate

`mandate-accepted` (mandate 2026-12-15), for the maintainer to confirm:

- pending

## Result

- pending

## Completed-change review

- **Verdict:** pending

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| pending | | |

## Blockers and accepted risks

- None yet.
