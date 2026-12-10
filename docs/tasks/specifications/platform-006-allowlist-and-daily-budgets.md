# `PLATFORM-006`: Decide allowlist pauses and daily budgets on every platform

- **Review tier:** `standard`
- **Tier reason:** A discovery row that ends in documents only. Its
  experiments ran in disposable Tart guests and wrote no product code, so
  one independent review of the findings is enough. The delivery rows it
  proposes take their own tiers.
- **Dependencies:** none. It builds on `TARGETS-013` (a website that opens
  briefly every N minutes) and the ADR 0010 helpers.
- **Integration group:** one documentation pull request
- **Authority:** maintainer request of 2026-12-10 (`user-confirmed`);
  backlog row `PLATFORM-006` and idea 78, started outside a release for 1.9
- **Record:** [`../executions/platform-006-allowlist-and-daily-budgets.md`](../executions/platform-006-allowlist-and-daily-budgets.md)

## Outcome

A recorded decision proposal and delivery plan for two features on macOS,
iOS, Android, Linux, and Windows: a pause that blocks every website and
application except chosen ones (an allowlist pause), and a daily limit per
website or application. The proposal rests on measurements in the Linux
and Windows guests, because those platforms block websites today by
`/etc/hosts` and by address filters, which cannot express "everything
except".

## Boundaries

- Measure in Tart guests: a local resolver run by the privileged helper
  (H1 Linux, H2 Windows), the browsers' secure DNS bypass and the managed
  policies that close it (H3), managed browser URL policies for path rules
  and allowlists (H4), and foreground-application time (H5).
- The Mac and iOS parts are desk research only.
- Check fit with ADR 0010 privacy (the helper never reads traffic and
  never logs hosts) and the ADR 0005 exact-domain rule.
- Non-goals: product code, ADR amendments, `PRIVACY.md` changes. Spike
  code stays outside the repository.

## Acceptance

- `AC-01` — Each hypothesis H1 to H5 has a result with provenance and the
  run directory of its evidence.
- `AC-02` — A recommended delivery shape for allowlist pauses and daily
  budgets on all five platforms, with the decisions left to the
  maintainer.
- `AC-03` — Proposed delivery rows for the backlog, not yet started.

## Verification

- Experiments in a Windows 11 clone (`windows create`) and a Linux clone
  (`linux create`), with the raw output kept in the run directory.
- An independent review of the findings before publication.

## Decisions or blockers

- The maintainer decides the open questions listed in the wiki topic
  before any delivery row starts.
