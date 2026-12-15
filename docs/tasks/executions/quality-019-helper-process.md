# Execution: `QUALITY-019`

- **Brief:** [`../specifications/quality-019-helper-process.md`](../specifications/quality-019-helper-process.md)
- **Status:** `active`
- **Review tier:** `standard`
- **Implementer:** agent
- **Reviewer:** pending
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
