# `QUALITY-019`: Address the macOS helper by name on a release build

- **Review tier:** `standard`
- **Tier reason:** A change to the verification driver's process targeting, which decides where key events land; it changes no product code, signing, helper, or privacy boundary, so no named High-risk reason applies.
- **Dependencies:** None.
- **Integration group:** `PR-HELPER-PROCESS`
- **Authority:** [Release roadmap](../release-roadmap.md) row `QUALITY-019`, revisions 63 and 64; [idea 66](../../wiki/topics/mvp-open-questions.md) (`user-confirmed` 2026-12-06).
- **Record:** [`../executions/quality-019-helper-process.md`](../executions/quality-019-helper-process.md)

## Outcome

On a release-signed Posato in a Tart Mac clone, the application picker is
driven with `--process PosatoMacOSHelper` from **Choose apps** to the chosen
application in the list, with no `vm click` and no process id looked up by
hand.

## Boundaries

- First reproduce the refusal on a notarized Developer ID candidate in a
  fresh clone, and record the command and its error code.
- When the name matches several processes inside the bundle, the driver
  picks the one that owns a visible window, and only when exactly one does.
  Otherwise it still refuses with `PROCESS_NOT_ALLOWED` and names the pids,
  so an event never lands in a process that was guessed.
- A pid, a name with one match, and the refusal of anything outside the
  bundle behave as before.
- No product code changes. `run --scenario` keeps no selector.
- `tools/posato-control/README.md`, the `verify-posato` skill, and its
  application-mappings feature page say what the name resolves to.

## Acceptance

- `AC-01`: on the release candidate, with the session helper running,
  `wait --process PosatoMacOSHelper --for exists` after **Choose apps**
  succeeds, and `press`, `type`, and `screenshot` with the same name reach
  the picker; Safari then shows in the application list.
- `AC-02`: `wait --process PosatoMacOSHelper --for absent` succeeds once the
  panel closes, while the session helper keeps running.
- `AC-03`: two helpers with no window, or two with a window each, are
  still refused with exit 3 and both pids.

## Verification

- Release candidate in a fresh `primary` clone: the refusal before the fix,
  the full picker recipe by name after it, on the same build.
- `./gradlew :posato-control:test` and the `quality` checks that cover the
  driver.

## Decisions or blockers

- None.
