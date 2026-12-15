# `QUALITY-029`: Guide screenshots from one `posato-control` command

- **Review tier:** `standard`
- **Tier reason:** Driver work on every target that changes no product code, no synchronized model, and no helper; a wrong marker or a wrong language costs a rerun, not a release, so no named High-risk reason applies.
- **Dependencies:** `HELP-001` sets the guide source (draft PR #293, `docs/help/README.md`). This row reads that format and edits none of its files.
- **Integration group:** `PR-GUIDE-SCREENSHOTS`
- **Authority:** [Release roadmap](../release-roadmap.md) row `QUALITY-029`; the `HELP-001` brief, "Screens and tap markers"; [localization](../../development/localization.md); [`AGENTS.md`](../../../AGENTS.md), "Application verification".
- **Record:** [`../executions/quality-029-guide-screenshots.md`](../executions/quality-029-guide-screenshots.md)

## Outcome

`posato-control guide capture -t <target> --guide <dir>` reads a guide's source, drives Posato to each screen listed for that target's platform in every shipped language, draws a numbered marker on each element the source names, and writes one PNG per screen and language to a directory the caller chooses.

## Boundaries

- **Guide source.** The command reads the `HELP-001` format: the YAML front matter of `<guide>/<platform>.md`, a list of screens, each with `setup` commands, `reach` scenario steps, an optional `gap`, and numbered `markers` with a query and a `tap` or `swipeLeft` shape. When this row started `HELP-001` had no format yet, and this row read an interim JSON list; it moved to the format once #293 defined it.
- **Setup between screens (this row's reading of the format).** The format says each screen's `setup` starts from an empty Posato, but rebuilding that state before every screen would mean onboarding again. The command runs only the setup commands no earlier screen ran, and `flow set` for a set that exists adds the websites it lacks and applies its other options, so a later screen can repeat the set with a `--budget`. A `reach` that changes the data, such as opening a website, cannot be repeated in the next language; such a screen is taken one language per run.
- **Targets.** macOS in a Tart clone (`--vm`), the test iPhone, the `posato-android` emulator, and the Linux and Windows clones. One run of the command covers one target and every language it is given. Creating, onboarding, and destroying clones stay with the existing commands, so the one-clone-at-a-time rule holds.
- **Languages.** The list of languages comes from `PosatoLocales` at build time. The app's language is set the way each verification recipe already does it (Mac preferences domain, iOS launch arguments, Android per-app locale), and on Linux and Windows by the JVM locale at launch, while the guest stays English.
- **Output.** Under `--out`, or the run directory by default: `<language>/<guide>/<platform>/<screen>.png`, the layout `HELP-001` gives `docs/help/screenshots/`. Committing them there is `HELP-002`'s or `HELP-004`'s work.
- **Non-goals.** No video (`QUALITY-020`), no site page, no guide text. The marker style is the one `DESIGN.md` sets under "Help and what's new" (`mandate-accepted`, mandate 2026-12-15). The OneDrive reminder in the Windows golden image belongs to `QUALITY-030`.

## Acceptance

- `AC-01` — One command per target captures every screen of a guide in each requested language and reports each file with the frame of each marker.
- `AC-02` — A marker that matches no element, or more than one, fails the command with `ELEMENT_NOT_FOUND` or `ELEMENT_AMBIGUOUS` and names the screen, so no image ships without its marker.
- `AC-03` — The daily-limit guide is captured on all five targets in English and one more shipped language, with synthetic websites only, and the images are kept outside the repository.
- `AC-04` — The `posato-control` README and the `verify-posato` skill and feature map document the command and how it reads the guide source.

## Verification

<!-- Unattended by default (AGENTS.md): macOS in a Tart VM with --vm, never on the host Mac; iOS on the test iPhone. -->

- `guide capture` with the daily-limit guide on the Mac clone, the test iPhone, the `posato-android` emulator, and the Linux and Windows clones, in English and Polish; each image checked by eye for the screen, the language, and the marker position.
- `./gradlew :posato-control:check`.

## Decisions or blockers

- The setup reading above, and the closed gap of the Mac row menu, are notes for `HELP-001`: the row menu button is reached by the synthetic domain in its label (`textContains: example.com, role: button`), with no product change.
