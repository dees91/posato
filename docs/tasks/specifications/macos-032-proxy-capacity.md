# `MACOS-032`: Keep allowed websites loading however many connections the browsers hold

- **Review tier:** Standard
- **Tier reason:** It changes resource limits of the helper's proxy, the
  path every allowed website takes during a Mac pause; it touches no
  authorization, data, or decision about which host is paused.
- **Dependencies:** None. Release 1.7, wave 1.
- **Integration group:** PR-PROXY-CAPACITY
- **Authority:** [Release roadmap](../release-roadmap.md) revision 45, row
  `MACOS-032`; issue [#235](https://github.com/dees91/posato/issues/235);
  the maintainer named the row and asked for implementation on 2026-12-04.

## Outcome

During a Mac pause, a website that is not paused loads however many
connections the browsers and other apps keep open through the proxy, within
a limit no ordinary use reaches; a request that finds the relay limit
reached gets a clear `503 Service Unavailable` instead of an empty response.
Past a separate limit on open clients (the relay limit plus 64 still
sending their request), a connection is still closed unread.

## Boundaries

- `observed` 2026-12-04 in a Tart VM with the 1.6.0 helper code: with 130
  CONNECT tunnels held open through the proxy during a pause, 64 were
  established and the rest reset; the helper held 128 established sockets,
  and a new request to an allowed website got an empty reply (curl exit 52,
  the browser's `ERR_EMPTY_RESPONSE`). With 60 tunnels the same request
  loaded.
- `observed` in code: `maximumTrackedConnections = 128` bounds client and
  upstream connections together, so 64 relays fill it; `forward` and
  `accept` cancel the next connection without a response.
- `observed` 2026-12-04 in the Tart VM: launchd's soft limit of open files
  is 256 (`ulimit -n` in a guest session), and the helper inherits it from
  the app, so a higher relay limit also needs a higher open-file limit in
  the helper; with the change the helper held 1024 sockets.
- The idle timeout, the header timeout, the loopback relay limit of
  `MACOS-024`, and which hosts are paused stay as they are. The proxy stays
  bounded: the new limits are fixed numbers.
- Non-goals: evicting live relays to admit new ones, the Linux and Windows
  helpers, and the iPhone.

## Acceptance

- `AC-01`: Failing-first Swift tests: with more than 64 tunnels established
  through the proxy, a new tunnel to an allowed website is established; and
  with the relay limit reached, a new request is answered with `503`. Both
  fail on `main` and pass with the change.
- `AC-02`: The existing proxy tests pass unchanged, including the loopback
  relay limit.
- `AC-03`: In a Tart VM during a pause, with more than 64 tunnels held open
  through the helper's proxy, a new request to an allowed website loads;
  with tunnels past the relay limit, the extra ones are answered with
  `503`, and once some close, a new request loads again.

## Verification

<!-- Unattended by default (AGENTS.md): macOS in a Tart VM with --vm, never on the host Mac. -->

- `swift test` in `macosHelper` (through `./gradlew quality`) for `AC-01`
  and `AC-02`.
- `AC-03` with a dev-signed package in the primary Tart VM: a pause started
  through `posato-control`, and a guest script that holds CONNECT tunnels to
  a public host through the helper's proxy port and requests an allowed
  website with `curl`.

## Decisions or blockers

- Relay limit 512, open-file limit 4096, `503` at the limit:
  `agent-delegated` 2026-12-04 under the maintainer's request to fix the
  issue. 512 is eight times what the reporter's browsers held; each relay
  holds two sockets.
