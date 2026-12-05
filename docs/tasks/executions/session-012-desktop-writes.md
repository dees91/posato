# Execution: `SESSION-012`

- **Brief:** [session-012-desktop-writes.md](../specifications/session-012-desktop-writes.md)
- **Status:** `done`
- **Review tier:** `standard`
- **Implementer:** agent
- **Reviewer:** independent agent, no Critical or Required findings after two corrections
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

## Result

- `AC-01`: on `cfb3a953`, five tests failed: the intents and expiry marker
  reads under a held write lock (refused at once), the early end under a
  write lock held for 150 ms, the received pause whose reconcile halts once
  (still asking for **Retry**), and `END_FAILED` after a later status. The
  order test failed as `[manual started, scheduled, manual written]`. All
  pass with the change, as do the tests the review added: a halt that keeps
  failing keeps its notice, and a stale saved state never hides a real
  failure.
- `AC-02`: the shared JVM suite (1282 tests) passes with no existing test
  changed.
- Root causes: the session intents and expiry marker reads swept
  retention, which writes, so SQLite refused them at once while the
  exchange or the expiry clock committed (a transaction that already holds
  a read lock gets no busy wait). The owner turned that refusal into a
  lasting **Restrictions need attention** that only **Retry** cleared.
  **End early** on a scheduled pause launched the manual and the scheduled
  end side by side; the manual end lost the same race, and its
  `END_FAILED` was replaced by the next status, so a manual pause stayed
  with nothing said.
- `AC-03` and `AC-04` (2026-12-05, product tree of `41a6151f`, Posato's
  Android emulator creating the folder workspace and sending every pause
  and schedule through `relay`, pause set with `example.org`):

  | Target | Received pauses enforced, no notice, cleared | Early ends with no pause left |
  | --- | --- | --- |
  | Linux clone | 5 of 5 (enforced in 15-25 s) | 1 of 1 |
  | Windows clone | 5 of 5 (enforced in 5-20 s) | 3 of 3 |
  | Mac, `--vm primary` | 5 of 5 (enforced in 20-40 s) | 1 of 1 |

  Enforcement was read from `/etc/hosts` on Linux, `windows check connect`
  on Windows, and `observe` on the Mac; the absence of the notice and the
  running pause from the accessibility tree.

## Review

Independent Standard review. Two Required findings, both fixed: a halt on
an already enforced pause hid its notice for good when it kept failing
(`4248ea22`), and a state saved for an earlier halt could hide a later real
failure (`41a6151f`). The final pass found no Critical or Required findings.
Kept as known limits:

- **Retry** forgets a pending halt without a test of its own; it avoids a
  second convergence beside **Retry**.
- The one retry catches any failure of the transaction, so a deterministic
  error holds the session lock 500 ms longer before it is reported, as in
  the import writer.
- The scheduled end runs in the screen's scope and is cancelled if Session
  leaves composition during the manual end.
- `EarlyEndContentionTest` depends on timing; a slow machine makes it pass
  without contention, never fail falsely.
- A real apply failure on a pause that was not yet enforced, followed by a
  halt that then passes, clears itself on the next reconcile.
