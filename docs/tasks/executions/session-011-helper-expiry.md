# Execution: `SESSION-011`

- **Brief:** [session-011-helper-expiry.md](../specifications/session-011-helper-expiry.md)
- **Status:** `done`
- **Review tier:** `standard`
- **Implementer:** agent
- **Reviewer:** independent agent, no Critical or Required findings
- **Branch:** `session-011-helper-expiry`
- **Updated:** 2026-12-05

## Plan

1. Failing tests first (`AC-01`) in `shared` common tests: an ended row
   with a helper that reports its expiry, at launch and when the helper's
   end lands just before Posato's clear.
2. In the clear path of an ended row, once the clear is confirmed, peek the
   helper's expiry for that session and acknowledge it.
3. `AC-03` on a Linux and a Windows Tart clone, then `./gradlew quality`
   and one independent review.

## Result

- `AC-01`: `EndedSessionExpiryTest` failed on `main` (nothing acknowledged
  in both cases; its guard case for another session's expiry passed) and
  passes with the change.
- `AC-02`: the session tests pass; the restart case of "a banked expiry
  when the acknowledge fails" now expects the leftover expiry acknowledged.
- The fix sits in `clearAfterEnd`, which acknowledges only after a
  confirmed clear of the ended row it was asked to clear; the bank path,
  which acknowledged before, says so and is unchanged. `statusAndHeld`
  moved out of the class to stay under Detekt's `LargeClass` limit.
- `AC-03` (2026-12-05, dev packages of the fix before the rebase onto
  `SESSION-012`, same patch): a 5-minute pause with `example.org`, Posato
  ended, the end passed in real time. Windows: the helper answered
  `ok - <session>` with Posato closed and `ok - -` after `launch`; the
  website was allowed again. Linux: the same answers, and `/etc/hosts`
  equal to the copy taken before the pause.

## Review

Independent Standard review (2026-12-05): no Critical or Required findings.
Kept as known limits (Optional):

- An acknowledgement that fails, in the bank path or the new one, is not
  retried until the next clear or launch; the helper keeps reporting that
  expiry until then, which affects no enforcement.
