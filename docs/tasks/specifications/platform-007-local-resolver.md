# `PLATFORM-007`: Block websites on Linux and Windows through a local resolver

- **Review tier:** `high-risk`
- **Tier reason:** the root and `LocalSystem` helpers start answering every
  name the computer looks up and change system name resolution while a pause
  runs: a privacy boundary (ADR 0010 promises), an exposed loopback
  listener, and a failure that can leave the computer without name
  resolution.
- **Dependencies:** `PLATFORM-006` findings; roadmap revision 60 (PR #283).
  Runs beside `TARGETS-014` (Mac and Android), which owns the shared rule's
  wording; this row brings the same rule to Linux and Windows.
- **Integration group:** its own pull request.
- **Authority:** release roadmap row `PLATFORM-007`; maintainer decisions of
  2026-12-11 (`user-confirmed`, wiki topic "Decisions for the resolver base").
- **Record:** [execution record](../executions/platform-007-local-resolver.md)

## Outcome

During a pause on Linux and Windows, a listed website is blocked under its
own name, its `www` name, and every subdomain by a resolver that the helper
runs on `127.0.0.153`, while every pause flow works at least as well as with
`/etc/hosts` and address filters alone.

## Boundaries

- Routing only while a pause with websites is held: a runtime
  `systemd-resolved` drop-in on Linux, applied again at start-up; a volatile
  NRPT rule for `.` on Windows. Removed at the end, at start-up without a
  pause, on stop, and on uninstall.
- The existing layers stay: the `/etc/hosts` block on Linux (`observed`
  2026-12-11: it still blocks under Chrome's and Firefox's own DNS over
  HTTPS, the resolver alone does not) and the address filters on Windows.
- Names not blocked go to the servers the system used before: on Linux the
  servers of the links that carry the default route and the global ones; on
  Windows the servers of every adapter that is up. Split-DNS names keep
  their own route. No Posato DNS provider, no change to a network setting, no
  browser policy.
- The resolver compares each name with the list in memory, forwards only
  names it does not block, and keeps and logs nothing.
- When the routing cannot run safely (no resolver socket, no upstream,
  `systemd-resolved` absent, encrypted system DNS), it is not installed and
  the pause blocks as today.
- Not changed: the app, the helper wire protocol, the stored data, Android,
  the Mac, iOS.

## Acceptance

- `AC-01` — In the Linux and Windows guests, during a pause the listed host,
  its `www` name, and a subdomain are blocked; a suffix sibling and an
  unlisted site resolve through the previous servers.
- `AC-02` — Manual, scheduled, early-ended, edited, rebooted or
  helper-restarted, and uninstalled pauses behave as today, and routing is
  present exactly while a pause is held.
- `AC-03` — Windows: Chrome, Edge, and Firefox with their own DNS over HTTPS
  still cannot open a listed host; Linux: the same browsers are compared
  with today's `/etc/hosts` baseline and reported.
- `AC-04` — Isolated tests, failing first, pin DNS message handling, the
  cover rule, upstream parsing, and that a blocked name never leaves the
  computer.
- `AC-05` — ADR 0010 amendment, `PRIVACY.md`, threat model, limits, wiki,
  and the verification feature map describe the resolver.

## Verification

- Helper tests; `./gradlew quality`.
- `posato-control` flows in the Linux and Windows clones, with a new
  routing check per target.

## Decisions or blockers

- Unifying the cover rule in shared code is a later follow-up.
