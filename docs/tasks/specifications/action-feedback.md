# Action feedback: progress, single press, and failure for every action

- **Review tier:** standard
- **Tier reason:** UI feedback and result handling across features and
  platform bridges; no trust boundary, cryptography, or migration changes.
- **Dependencies:** none
- **Integration group:** one pull request
- **Authority:** explicit maintainer authorization on 2026-12-06 to fix every
  finding of the action feedback audit in one pull request, without a report
  pull request or a roadmap backlog row first (`user-confirmed`).
- **Record:** [../executions/action-feedback.md](../executions/action-feedback.md)

## Outcome

Every user action traced by the
[action feedback audit](../../wiki/topics/action-feedback-audit.md) shows that
it is running, blocks a second press while it runs, and reports a failure in
text with a next step; no flow discards the result of its work.

## Boundaries

- The design system gains a busy state for buttons and an enabled state for
  alert and swipe actions; features draw their existing busy flags.
- Fixes cover every PARTIAL and MISSING finding of the audit, on every
  platform where the action exists.
- Non-goals: new features, new sync transport behavior, redesign of screens,
  changes to what an action does when it succeeds.
- New copy follows `DESIGN.md` voice and ships in every shipped language.

## Acceptance

- `AC-01` — Sync now, scheduled End early, Take a break, End break, Remove
  workspace, and Remove from this Mac show progress until their work ends
  and then a result or a failure with a next step.
- `AC-02` — Every audited action that runs slow work disables or rejects a
  repeat press while it runs.
- `AC-03` — No audited flow discards a failure result or reports a failure
  as a cancel.
- `AC-04` — Android picker and prompt requests survive activity recreation
  and never wait forever.

## Verification

- Real-application runs through `posato-control` on a macOS Tart VM, the
  test iPhone, the Android emulator, and the Linux and Windows clones for the
  actions each target has, capturing the in-progress and result states.
- Isolated failing-first tests only where E2E cannot induce the failure.

## Decisions or blockers

- None.
