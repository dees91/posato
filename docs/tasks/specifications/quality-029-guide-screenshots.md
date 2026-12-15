# `QUALITY-029`: Guide screenshots from one `posato-control` command

- **Review tier:** `standard`
- **Tier reason:** Driver work on every target that changes no product code, no synchronized model, and no helper; a wrong marker or a wrong language costs a rerun, not a release, so no named High-risk reason applies.
- **Dependencies:** `HELP-001` sets the guide source (draft PR #293). This row reads its screen and marker fields and edits none of its files.
- **Integration group:** `PR-GUIDE-SCREENSHOTS`
- **Authority:** [Release roadmap](../release-roadmap.md) row `QUALITY-029`; the `HELP-001` brief, "Screens and tap markers"; [localization](../../development/localization.md); [`AGENTS.md`](../../../AGENTS.md), "Application verification".
- **Record:** [`../executions/quality-029-guide-screenshots.md`](../executions/quality-029-guide-screenshots.md)

## Outcome

`posato-control guide capture -t <target>` reads a guide's screen list, drives Posato to each screen listed for that target's platform in every shipped language, draws a numbered marker on each element the list names, and writes one PNG per screen and language to a directory the caller chooses.

## Boundaries

- **Screen list (assumption until `HELP-001` is accepted).** When this row started, `HELP-001` named the fields but not yet a file format. The command reads a small JSON list per guide: for each platform (`iphone`, `mac`, `android`, `linux`, `windows`), the `posato-control` commands that prepare the state in English, then each screen with the scenario steps that reach it and the element queries to mark. Steps and markers address elements by control id or by synthetic data such as `example.com`, never by translated text, so one list serves every language. `HELP-004` can generate this list from the `HELP-001` source or adopt it.
- **Targets.** macOS in a Tart clone (`--vm`), the test iPhone, the `posato-android` emulator, and the Linux and Windows clones. One run of the command covers one target and every language it is given. Creating, onboarding, and destroying clones stay with the existing commands, so the one-clone-at-a-time rule holds.
- **Languages.** The list of languages comes from `PosatoLocales` at build time. The app's language is set the way each verification recipe already does it (Mac preferences domain, iOS launch arguments, Android per-app locale), and on Linux and Windows by the JVM locale at launch, while the guest stays English.
- **Output.** Under `--out`, or the run directory by default: `<guide>/<platform>/<language>/<screen>.png`. Where the site build reads them is `HELP-002`'s decision.
- **Non-goals.** No video (`QUALITY-020`), no site page, no guide text, no marker style beyond a placeholder until `DESIGN.md` accepts the `HELP-001` proposal.

## Acceptance

- `AC-01` — One command per target captures every screen of a guide in each requested language and reports each file with the frame of each marker.
- `AC-02` — A marker that matches no element, or more than one, fails the command with `ELEMENT_NOT_FOUND` or `ELEMENT_AMBIGUOUS` and names the screen, so no image ships without its marker.
- `AC-03` — The daily-limit guide is captured on all five targets in English and one more shipped language, with synthetic websites only, and the images are kept outside the repository.
- `AC-04` — The `posato-control` README and the `verify-posato` skill and feature map document the command and the list format.

## Verification

<!-- Unattended by default (AGENTS.md): macOS in a Tart VM with --vm, never on the host Mac; iOS on the test iPhone. -->

- `guide capture` with the daily-limit list on the Mac clone, the test iPhone, the `posato-android` emulator, and the Linux and Windows clones, in English and Polish; each image checked by eye for the screen, the language, and the marker position.
- `./gradlew :posato-control:check`.

## Decisions or blockers

- The screen list format is this row's assumption. Before the pull request is marked ready, it is checked again against `HELP-001` (#293) and changed to follow it where that row has fixed a field.
