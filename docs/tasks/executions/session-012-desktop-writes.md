# Execution: `SESSION-012`

- **Brief:** [session-012-desktop-writes.md](../specifications/session-012-desktop-writes.md)
- **Status:** `active`
- **Review tier:** `standard`
- **Implementer:** agent
- **Reviewer:** pending
- **Branch:** `session-012-desktop-writes`
- **Updated:** 2026-12-05

## Plan

1. Failing tests first (`AC-01`), committed before the fix: two reads in
   `ReadContentionTest`, an early end against a held write lock, a received
   pause whose time reconcile halts once, the order of the two ends behind
   **End early**, and `END_FAILED` after a later status.
2. Make the intents and expiry marker reads pure reads; let a session store
   transaction that SQLite refuses try once more; let a retryable halt that
   the next reconcile clears release its notice and converge; run the
   scheduled end after the manual end; keep `END_FAILED` while the same
   session runs.
3. `AC-03` and `AC-04` through a folder workspace between Posato's Android
   emulator and each desktop guest in turn, then `./gradlew quality` and one
   independent review.
