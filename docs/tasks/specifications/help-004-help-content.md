# `HELP-004`: The FAQ, the guides, and the 1.9 "What's new" in every shipped language

- **Review tier:** `standard`
- **Tier reason:** Reader-facing copy in six languages that must match the applications and stay within `PRIVACY.md` and the limits page; it changes no product code, synchronized model, helper, or privacy boundary, so no named High-risk reason applies. The one build change adds `docs/help/<code>/` to the directories `verifyEnglishText` accepts.
- **Dependencies:** `HELP-001` (merged, #293) for the format and the lists; `QUALITY-029` (#295, open) for `guide capture`, used from its branch.
- **Integration group:** `PR-HELP-CONTENT`
- **Authority:** [Release roadmap](../release-roadmap.md) row `HELP-004`; [help product page](../../product/help.md) for the lists; [`docs/help/README.md`](../../help/README.md) for the format; [localization](../../development/localization.md) for product copy; [`PRIVACY.md`](../../../PRIVACY.md) and [limits and platforms](../../product/limits-and-platforms.md) for what a text may claim.
- **Record:** [`../executions/help-004-help-content.md`](../executions/help-004-help-content.md)

## Outcome

`docs/help/` holds every FAQ entry, guide, and platform-only topic of the help product page, and `whats-new/1.9.md`, in English and in each language of `PosatoLocales.SHIPPED`, in the `HELP-001` format, so `HELP-002` and `HELP-003` build from them without another text.

## Boundaries

- English first; each translation has the same paths, identifiers, links, markers, and platform notes, and names controls with its own catalog's words.
- Each step names a control the application shows on that platform. Each screen's `reach` and `markers` use element ids or synthetic data, or carry a `gap` that says what is missing.
- FAQ answers are one or two sentences with a guide link where one exists. "What's new" has two or three entries, the daily limit first.
- The daily-limit guide gains its Android, Linux, and Windows blocks, and the `QUALITY-029` findings: a wait after opening a set before a swipe, the Mac row menu by `textContains: example.com, role: button`, and the `window-open` screen marked as one that spends the day's allowance.
- Non-goals: no site page, application screen, or screenshot tooling (`HELP-002`, `HELP-003`, `QUALITY-029`); no change to a list the maintainer accepted; screenshot images stay outside the repository until `HELP-002` decides where the site takes them.

## Acceptance

- `AC-01`: every FAQ entry, guide, platform file, and platform-only topic of the help product page exists in English and in `pl`, `de`, `fr`, `es`, and `pt`, with matching identifiers and references.
- `AC-02`: no text claims more than `PRIVACY.md` and the limits page state, and every named control exists with that label on that platform.
- `AC-03`: `guide capture` takes the guide screens on the test iPhone and the `posato-android` emulator in English and Polish, or each screen that fails is fixed or listed as a gap.
- `AC-04`: the German, French, Spanish, and Portuguese copy passes an independent review with a back-translation of key entries, as the localization page requires.

## Verification

<!-- Unattended by default (AGENTS.md): macOS in a Tart VM with --vm, never on the host Mac; iOS on the test iPhone. -->

- `verifyEnglishText`, `verifyWikiLog`, and a parse of every front matter.
- `guide capture` from the `QUALITY-029` branch on the test iPhone and the `posato-android` emulator, `en,pl`, images kept outside the checkout. Mac, Linux, and Windows screens rest on the code and the feature maps unless disk allows a clone.

## Decisions or blockers

- None yet. Polish copy waits for the maintainer's review, as the localization page says.
