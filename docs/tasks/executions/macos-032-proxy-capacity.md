# Execution: `MACOS-032`

- **Brief:** [macos-032-proxy-capacity.md](../specifications/macos-032-proxy-capacity.md)
- **Status:** `active`
- **Review tier:** `standard`
- **Implementer:** agent
- **Reviewer:** pending
- **Branch:** `macos-032-proxy-capacity`
- **Updated:** 2026-12-04

## Plan

1. Failing tests first (`AC-01`) in `macosHelper`: 100 tunnels through the
   proxy, then one more; and tunnels up to the relay limit, then a request
   that must be answered `503`.
2. Separate the limits: a relay limit (512 relays, each a client and an
   upstream) checked in `forward` and `forwardToLoopback`, which answers
   `503` when reached, and a client limit in `accept` (the relay limit plus
   64 clients still sending their request), past which a connection is
   still closed without reading it.
3. Raise the helper's soft open-file limit to 4096, bounded by the hard
   limit, at startup.
4. `AC-03` in the primary Tart VM, then `./gradlew quality` and one
   independent review.
