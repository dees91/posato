# Execution: `QUALITY-019`

- **Brief:** [`../specifications/quality-019-helper-process.md`](../specifications/quality-019-helper-process.md)
- **Status:** `blocked`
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

- The candidate is built: a notarized Developer ID package of `main` on the
  candidate channel, with a loopback feed and a throwaway public key, signed
  without a prompt.
- `ProcessTargetingTest` first failed on the new case, a name shared by two
  processes of which one owns a window, and passes after the change. That
  rule and its refusals are tested in isolation because an end-to-end run
  cannot make two helpers own a window at once.
- Commit `11150b76`: a name that several processes share resolves to the
  one that owns a visible window, and only when exactly one does. The
  driver README, the `verify-posato` skill, and its application-mappings
  page say so.
- Not yet run: the reproduction and the picker by name on the candidate.

## Completed-change review

- **Verdict:** `approved` by a separate agent, before the VM runs.
- **Critical or Required findings:** none.
- **Advisory findings:** the skill sentence on a shared name and a long
  README line, both taken. Declined: a `--for absent` wait still counts the
  refusal "several own a window" as absent; the session helper owns no
  window, so the case does not occur today.

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| `./gradlew :posato-control:test` | pass | the new case failed before the change |
| Reproduction and picker by name on the candidate | blocked | see below |

## Blockers and accepted risks

- `posato-control vm create --line primary` refused with `DISK_SPACE_LOW`
  (exit 3): first the machine ledger's reserve for the clone, then the
  driver's 20 GB minimum, after an hour of waiting while other work on the
  host kept using space. Clears when the host has room for a clone; the
  runs then follow the plan, and the record is closed out after them.
