# Execution: `MACOS-032`

- **Brief:** [macos-032-proxy-capacity.md](../specifications/macos-032-proxy-capacity.md)
- **Status:** `done`
- **Review tier:** `standard`
- **Implementer:** agent
- **Reviewer:** independent agent, no Critical or Required findings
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

## Result

- `AC-01`: `BoundedHTTPProxyCapacityTests` failed on `e42cbffb` (the 101st
  tunnel was reset; a full proxy closed the next tunnel with no answer) and
  pass with the change.
- `AC-02`: every `BoundedHTTPProxy` test passes unchanged, including the
  32 loopback relays of `MACOS-024`.
- `AC-03` (2026-12-04, primary Tart VM, dev-signed package of `bf73d373`,
  pause set with `example.com`): 600 `CONNECT` tunnels to a public host
  gave 512 established, 64 answered `503`, and 24 reset at the client limit;
  the helper held 1024 sockets; a new request while full got `503`, and
  after half the tunnels closed it loaded (`200`). 130 tunnels, the
  reporter's case, were all established and a new allowed request loaded,
  while `example.com` still showed the pause page.
  Rerun on the final tip after the review fixes (the open-file limit now
  raised where the proxy starts), with the same pause: 511 established
  (one relay slot held by another guest app), 64 answered `503`, 1024
  sockets, `503` while full and `200` after half closed, and the pause page
  for `example.com`.

## Review

Independent Standard review (2026-12-04): no Critical or Required findings.
Applied: the brief now says the client limit still closes a connection
unread, the open-file limit is labelled `observed`, and the 100-tunnel test
checks each tunnel. Kept as known limits:

- Upstream connects block a GCD worker each (`getaddrinfo`, then up to 10 s
  of `poll`); with 512 relays, a burst of unreachable upstreams can delay
  other connects until those threads return. The 64-relay limit hid this.
- If `setrlimit` fails, or the hard limit is lower, the helper keeps the
  smaller limit and the proxy meets `EMFILE` before its own limits. The
  hard limit was unlimited in the VM.
- The loopback relay limit of `MACOS-024` still closes the next loopback
  connection without an answer; changing it is outside this row.
