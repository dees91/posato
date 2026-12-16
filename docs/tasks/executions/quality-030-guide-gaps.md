# Execution: `QUALITY-030`

- **Brief:** [`../specifications/quality-030-guide-gaps.md`](../specifications/quality-030-guide-gaps.md)
- **Status:** `active`
- **Review tier:** `standard`
- **Implementer:** implementation agent
- **Reviewer:** pending
- **Branch:** `quality-030`
- **Updated:** 2026-12-16

## Plan

1. Add the missing element ids in the shared user interface.
2. Show each driver fault failing with the driver from `main`, then fix it: a regression test where only one device setting shows the fault, an E2E run where the emulator or the iPhone does.
3. Add `flow schedule --start-in`, use the new ids in the flows that pressed English labels, and close the Windows OneDrive reminder in the clone.
4. Rewrite each gap screen's `setup` and `reach`, then capture the changed guides on the emulator, the Linux, Windows, and Mac clones, and the test iPhone, in English and Polish.
5. Independent completed-change review, then the closeout.
