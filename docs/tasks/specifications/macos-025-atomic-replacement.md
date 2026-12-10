# `MACOS-025`: The macOS helper takes a new configuration without a clear first

- **Review tier:** `high-risk`
- **Tier reason:** changes the helper's pipe protocol and an accepted ADR 0004
  security rule (configure refused while an Apply is owned); an exposed trust
  boundary between the application and the session helper.
- **Dependencies:** none (`SCHEDULE-004` measured the gap; `TARGETS-013` window plans)
- **Integration group:** its own pull request
- **Authority:** roadmap revision 59 (`user-confirmed`, 2026-12-10)
- **Record:** [execution](../executions/macos-025-atomic-replacement.md)

## Outcome

When a running pause on the Mac changes (a set edit, a schedule's part
starting or ending, a manual session joining or leaving an occurrence), the
system proxy keeps pointing at the helper's listener throughout, and no
browser request reaches a website that both the old and the new
configuration block.

## Boundaries

- The helper replaces the website policy of its live listener in place
  (same port) while it owns an applied mutation; the root daemon, its
  operations, the ownership record, the lease, and the system proxy do not
  change.
- Failure keeps the earlier policy in force; the application then falls back
  to today's clear and apply, so outcomes on failure do not change.
- Application blocking keeps its existing in-place configure.
- Not in scope: the update gap while Posato is down, Firefox, iOS, Linux,
  Windows.
- The ADR 0004 amendment is drafted `agent-delegated` and needs the
  maintainer's confirmation before merge.

## Acceptance

- `AC-01` — The `SCHEDULE-004` gap probe, run during a running pause while
  a website is added to its set, shows the proxy turning off before the
  change and never after it, on the primary line.
- `AC-02` — After the change, the added website shows the pause page, a
  website removed from the set loads, and the listener port stays the same.
- `AC-03` — The same holds on the ventura line (macOS 13, x86-64 build under
  Rosetta).
- `AC-04` — An invalid or refused replacement leaves the earlier websites
  blocked and the application reports the same outcome as before the change.

## Verification

- `posato-control proxy-gap` (new) during a pause in a Tart VM, before and
  after the fix, `--vm primary`; after the fix also `--vm ventura`.
- Test-first isolated tests for failures E2E cannot reach reliably: a
  relay to a newly blocked website is ended at replacement; a refused
  replacement keeps the earlier policy; the application falls back to clear
  and apply on refusal.
- `./gradlew quality` on the final tip.

## Decisions or blockers

- The ADR 0004 amendment (`agent-delegated`) awaits the maintainer.
