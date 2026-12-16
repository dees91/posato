# `QUALITY-030`: Close the guide screenshot gaps

- **Review tier:** `standard`
- **Tier reason:** Element ids on existing controls and driver commands; no change to the synchronized model, a helper, privacy, or what a person sees. A wrong id or reach costs a rerun of the capture, not a release.
- **Dependencies:** `QUALITY-029` (#295), `HELP-004` (#298), `DESIGN-007` (#297), all merged.
- **Integration group:** `PR-GUIDE-GAPS`
- **Authority:** [Release roadmap](../release-roadmap.md) row `QUALITY-030`; the `HELP-004` record, "Result"; [`docs/help/README.md`](../../help/README.md); [`AGENTS.md`](../../../AGENTS.md), "Testing policy".
- **Record:** [`../executions/quality-030-guide-gaps.md`](../executions/quality-030-guide-gaps.md)

## Outcome

`posato-control guide capture` reaches every screen the guides declare, on every platform the guide covers, and no `gap` remains in `docs/help/en/guides/` unless the record names why it cannot close.

## Boundaries

- Element ids on the controls the gaps name: Session's sync row, the This Mac row and its password switch, the **Pause notifications** switch, the menu beside **New set**, and a set's own menu. Ids change no label, layout, or spoken text.
- Driver commands for the states no command reaches: a scheduled pause running at capture time, a linked folder where the setup could not link one, and the screens that need a failed apply or an update feed on the Mac.
- The three driver faults `HELP-004` found, each shown failing before its fix: `flow set --make-default` on the iPhone, `flow onboard` on the emulator after `launch --fresh`, and `flow schedule` on an iPhone with a 12-hour clock.
- The Windows clone's OneDrive reminder, which covers marked controls, is closed by the driver in the clone; the golden image stays as it is (mandate 2026-12-15).
- Only the English guide sources change, since the screens live in their front matter. No guide text, translation, or screenshot is committed; `HELP-002` publishes the images.
- Non-goals: no new tap markers that would need new step text, no video, no change to `DESIGN.md`.

## Acceptance

- `AC-01` — Every screen that `HELP-004` marked with a `gap` is captured on its platform in English and one more shipped language, or the record names the cause that keeps it a gap.
- `AC-02` — Each of the three driver faults fails on its target before the fix and passes after it.
- `AC-03` — A Windows capture shows no OneDrive reminder over Posato's window.
- `AC-04` — The flows that used the sync row's or the export menu's English label still pass on the targets they cover.

## Verification

<!-- Unattended by default (AGENTS.md): macOS in a Tart VM with --vm, never on the host Mac; iOS on the test iPhone. -->

- `guide capture` of each changed guide on the `posato-android` emulator, the test iPhone, a Mac clone, and the Linux and Windows clones, in English and Polish.
- `flow folder link`, `flow icloud`, and `flow export` where a gap's fix touched their row or menu.
- `./gradlew :posato-control:check` and the shared module's checks.

## Decisions or blockers

- The test iPhone is shared with other sessions; its runs wait for `machine-ledger wait`.
