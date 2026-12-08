# Review Rules

These rules apply to every reviewer of a change in this repository: the
independent completed-change review, a plan review, and a hosted review such
as `@codex review`. Implementing agents do not need them in context; they
follow the process in [`AGENTS.md`](../../AGENTS.md#code-review) and the
[task workflow](../tasks/README.md).

- Report only actionable defects introduced by the reviewed diff. Map P0 to
  `Critical` and P1 to `Required`; do not turn advisory preferences or
  pre-existing out-of-scope work into blocking findings.
- Apply the testing policy in `AGENTS.md` and the
  [engineering quality contract](engineering-quality-contract.md#tests-and-runtime-checks).
  Prefer E2E proof and request isolated tests only for a named important
  failure that existing stronger coverage misses. Do not request tests for
  static UI rendering, copy, theme mapping, or framework wiring.
- Hold device verification to the contract's proportionate rule: one
  representative real-time run per affected target. A finding that asks for
  more rows, finer sampling, or another oracle is `Recommended`, unless it
  names a concrete product defect the recorded evidence would pass.
- Flag credentials, personal paths, wholesale PoC reuse, and violations of the
  accepted product, architecture, security, privacy, or process boundaries.
  `.research/blocker` must remain read-only evidence and an optional checkout.
- Decline findings that need an actor with write access to the app-private
  database file or schema or a compromised operating system (accepted limit
  `R-02`), defensive checks that duplicate schema constraints, memory zeroing
  beyond owned key material and plaintext buffers whose clearing removes the
  last in-memory copy (`R-05`), and per-type `toString()` redaction reports
  for a family already covered by the enumerated redaction test. Reply with
  the rule reference.
- Application changes need the verification line from the
  [verify-posato Evidence steps](../../.agents/skills/verify-posato/SKILL.md#evidence)
  at the reviewed head, or a named blocker. Documentation-only changes need
  none. Run `posato-control pr-evidence --pr <number>` in the author's
  worktree, or ask for its output; the author runs it before `gh pr ready`
  and before `babysit-pr adopt`. A `Verified <sha>` line holds only when the
  product tree of `<sha>` equals the head's:
  `git diff <sha> <head> -- . ':!docs/' ':!*.md' ':!.agents/' ':!.claude/'`
  is empty, or, after a rebase, each differing path's own change in the pull
  request is the same patch. The check also fails when a cited run has no
  directory.
- A change to an application screen (its layout, labels, accessibility
  names, or flow) updates the `posato-control` flows, the
  `tools/posato-control/fixtures/scenarios/` files, and the
  `.agents/skills/verify-posato/` pages that drive that screen, or the pull
  request states that none drive it. Flag a stale recipe as `Required`: the
  next verification run otherwise fails on a screen it no longer matches.
- A decision labelled `agent-delegated` may stand in a task record or pull
  request, but block its promotion into an ADR, `DESIGN.md`, or a product or
  security document until it is `user-confirmed`; "accepted without
  objection" is not a confirmation.
- A decision labelled `mandate-accepted` with its mandate date may already
  stand in those documents; do not block it for lacking `user-confirmed`.
  `verifyMandateProvenance` rejects mandate wording under `user-confirmed`
  without a dated maintainer confirmation.

## What to read

`AGENTS.md` is already in context, and `CLAUDE.md` only imports it. Read as
far as the diff needs, in this order:

1. the diff and this file;
2. for a recorded task, its brief under `docs/tasks/specifications/` and the
   execution record with the same file name under `docs/tasks/executions/`;
3. the sections of the
   [engineering quality contract](engineering-quality-contract.md) that the
   diff touches;
4. `DESIGN.md` only for interface or public-copy changes, the wiki only for
   a changed wiki page or a reusable conclusion, and a
   [verify-posato feature page](../../.agents/skills/verify-posato/features/README.md)
   only for the behavior under review.
