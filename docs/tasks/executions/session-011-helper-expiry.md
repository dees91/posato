# Execution: `SESSION-011`

- **Brief:** [session-011-helper-expiry.md](../specifications/session-011-helper-expiry.md)
- **Status:** `active`
- **Review tier:** `standard`
- **Implementer:** agent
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
