# `SESSION-011`: Clear the expired session a helper keeps after Posato was closed

- **Review tier:** Standard
- **Tier reason:** It changes when the shared session code acknowledges a
  helper's expiry, a state step on every target with such a helper; it
  touches no authorization, data, or decision about what a pause blocks.
- **Dependencies:** None. Release 1.7, wave 1.
- **Integration group:** PR-HELPER-EXPIRY
- **Authority:** [Release roadmap](../release-roadmap.md) revision 43, row
  `SESSION-011`; idea 58 in the
  [open questions](../../wiki/topics/mvp-open-questions.md); the maintainer
  approved the delivery on 2026-12-05.

## Outcome

When a pause ends while Posato is closed, the next launch acknowledges the
expiry the Linux or Windows helper recorded, so the helper no longer reports
that expired session.

## Boundaries

- `observed` 2026-10-27 (`PLATFORM-002`) and 2026-11-05 (`RELEASE-010`): the
  Linux and Windows helpers kept reporting the expired session after such a
  pause. Enforcement was unaffected.
- `observed` in code: `SessionTransitionOwner` peeks and acknowledges a
  helper's expiry only in `reconcile`, which runs for an active row; a row
  that the app already reads as ended goes to the clear path, which never
  peeks.
- One shared fix in `shared/`; the helpers, their protocol, and the Mac,
  which reports no expiry, stay as they are.
- Non-goals: the "Sync needs attention" notice seen once in `RELEASE-010`
  (cause `open`), an expiry the helper reports for a session that is no
  longer the local row, and iOS and Android device runs, which
  `RELEASE-011` makes.

## Acceptance

- `AC-01`: Failing-first common tests: a pause that ended while Posato was
  closed, and a helper that records the end just before Posato's clear, both
  leave the helper's expiry acknowledged. Both fail on `main` and pass with
  the change.
- `AC-02`: The existing session tests pass; the one that expected the
  leftover expiry to wait for a later pause now expects it acknowledged.
- `AC-03`: On a Linux and a Windows Tart clone, a pause that ends while
  Posato is closed leaves the helper reporting the expired session; after
  the next launch the helper reports none.

## Verification

<!-- Unattended by default (AGENTS.md): desktops in Tart clones, never on the host Mac. -->

- `./gradlew quality` for `AC-01` and `AC-02`.
- `AC-03`: one run per target with the change: `flow session`, Posato
  terminated, the guest clock moved past the end, the helper's `status`
  answer read before and after `launch`.

## Decisions or blockers

- The acknowledgement follows the clear, so an end the helper records just
  before it is seen too: `agent-delegated` 2026-12-05.
