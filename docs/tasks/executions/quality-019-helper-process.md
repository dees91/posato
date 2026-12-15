# Execution: `QUALITY-019`

- **Brief:** [`../specifications/quality-019-helper-process.md`](../specifications/quality-019-helper-process.md)
- **Status:** `done`
- **Review tier:** `standard`
- **Implementer:** agent
- **Reviewer:** separate agent (completed change)
- **Branch:** `quality-019`
- **Updated:** 2026-12-15

## Plan

1. Build a notarized Developer ID candidate from `main` (candidate channel,
   loopback feed, throwaway key), install it in a fresh `primary` clone, and
   reproduce the refusal of `--process PosatoMacOSHelper` at the picker.
2. Write the failing test of the selection rule, then let a name shared by
   several processes resolve to the one that owns a visible window.
3. Drive the picker by name on the same candidate in a fresh clone.
4. Update the driver README and the `verify-posato` skill, then the
   completed-change review.

## Result

- The candidate: a notarized Developer ID package of `main` (1.8.0, build
  9919) on the candidate channel, with a loopback feed and a throwaway
  public key, signed without a prompt. Gatekeeper reported "Notarized
  Developer ID" at install.
- After onboarding, one `PosatoMacOSHelper` runs: the session helper, while
  the helper is enabled. **Choose apps** starts a second one for the panel,
  so before the change every command addressed by name refused with
  `PROCESS_NOT_ALLOWED` (exit 3): "'PosatoMacOSHelper' matches 2 processes".
- `ProcessTargetingTest` first failed on the new case, a name shared by two
  processes of which one owns a window, and passes after the change. That
  rule and its refusals are tested in isolation because an end-to-end run
  cannot make two helpers own a window at once.
- `11150b76`: a name that several processes share resolves to the one that
  owns a visible window, and only when exactly one does; otherwise the
  refusal stays and names the pids. The driver README, the `verify-posato`
  skill, and its application-mappings page say so. No product code changed.
- The first clone was refused for disk space (`DISK_SPACE_LOW`, exit 3) for
  about an hour, until room was made on the host.

## Completed-change review

- **Verdict:** `approved` by a separate agent.
- **Critical or Required findings:** none.
- **Advisory findings:** the skill sentence on a shared name and a long
  README line, both taken. Declined: a `--for absent` wait still counts the
  refusal "several own a window" as absent; the session helper owns no
  window, so the case does not occur today.

## Verification

One fresh `primary` clone with the candidate installed (`vm install`
`20261215-135127-33fc`), onboarded with the helper (`vm onboard`
`-135314-7630`) and update consent allowed (`-135515-d559`).

| Check run | Result | Evidence |
| --- | --- | --- |
| `./gradlew :posato-control:test` | pass | the new case failed before the change |
| Before: **Choose apps**, then `wait --process PosatoMacOSHelper --for exists`, `press`, and `screenshot` by name | refused, exit 3, both pids named | `20261215-135605-2683`, `-135638-bdc2`, `-135640-dcc3` |
| After `installDist` and `vm sync` on the same clone: `wait --for exists` by name, panel screenshot, Command-Shift-G, `type /Applications/Safari.app --submit`, Return, all by name | pass, two helpers running | `-135728-86e9`, `-135732-de99`, `-135734-ff23`, `-135741-0860`, `-135745-ad4f` |
| `wait --process PosatoMacOSHelper --for absent` | pass; the session helper still runs | `-135749-0a7e`, `-135751-8d93` |
| Safari in the list, one row in `localApplicationMapping` | pass | `-135752-885f`, `-135754-2593`, `-135755-46b5` |

No `vm click` and no process id were used after the change. The clone was
destroyed after the run (`-135809-2b7d`).

## Final

- **Status:** `done`
- **Outcome:** met. `AC-01` and `AC-02` on the release candidate; `AC-03`
  by `ProcessTargetingTest`.
