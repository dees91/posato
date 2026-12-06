# One press links or removes a workspace with a long iCloud history

- **Review tier:** `high-risk`
- **Tier reason:** it changes how long one press keeps traversing the CloudKit
  zone history on both Apple platforms, adds a persisted resume checkpoint
  (schema migration) that a later press or launch trusts, and changes the
  CloudKit fetch that removal and the link's leftover sweep use.
- **Dependencies:** none; reuses the `SYNC-021` progress-bounded removal.
  Covers backlog row `IOS-008` (iPhone removal cap) and the link part of the
  same cap on both platforms.
- **Integration group:** one pull request
- **Authority:** maintainer decision of 2026-12-06 (`user-confirmed`): fix it
  now in its own pull request without a roadmap row, as a resume patch with a
  narrow speed-up and without a zone per workspace;
  [ADR 0007](../../decisions/0007-apple-workspace-bootstrap-and-native-sync-boundary.md)
  and its record-based removal amendment; ADR 0006 and `SYNC-007` staging
  caps; [`DESIGN.md`](../../../DESIGN.md) sync copy.
- **Record:** [../executions/sync-long-history-link.md](../executions/sync-long-history-link.md)

## Outcome

On the test Apple Account's long-history zone, one **Sync with iCloud** press
on the iPhone links, one **Remove workspace** press on the iPhone removes, and
one **Sync with iCloud** press on a Mac links. A relaunch in the middle
continues from where the history traversal stopped.

## Boundaries

- Reuse the `SYNC-021` approach: `RemovalBudget.WhileProgressing` and the pass
  governor. A pass with a new checkpoint is progress; 3 passes without
  progress or the 20-minute ceiling end the press as retryable. The link's
  leftover sweep gets the same budget as removal.
- What the sweep and removal enumerate, gate on the anchor, delete, and
  verify does not change, nor the resume-token formats and phases.
- The resume checkpoint is stored in the sync database next to the bootstrap
  state, one per operation, bound to the account binding. A checkpoint of
  another binding, or one the provider rejects (invalid or malformed token, a
  token repeated within one pass), is dropped and the next press starts from the
  beginning of the history; the existing single restart after an expired
  token inside one pass stays. Committing or clearing the established
  workspace clears all checkpoints in the same transaction.
- Speed-up only on the paths that enumerate and delete without applying
  bundles (removal's traversal and absence check, the leftover sweep): a
  separate enumerate-only fetch with up to 100 results per page and no record
  fields. The consume path that applies bundles and advances the operation
  cursor keeps one result per page (ADR 0006, `SYNC-007` staging caps).
- A link that stops says to choose **Sync with iCloud** again, in English,
  pl, fr, es, de, and pt.
- Non-goals: a zone per workspace or zone deletion; the first exchange after a
  long-history join (`SYNC-022`); measuring a join after years of history
  (separate task); the folder transport (it has no history traversal).

## Acceptance

- `AC-01` - on `main`, one iPhone **Sync with iCloud** press on the fixture
  ends "didn't finish"; on the branch one press links.
- `AC-02` - a relaunch during a link continues from the saved checkpoint
  rather than the first page, when the link is still slow enough to
  interrupt.
- `AC-03` - one iPhone **Remove workspace** press removes the workspace.
- `AC-04` - one Mac **Sync with iCloud** press links in a Tart VM.
- `AC-05` - every run ends with no workspace linked; the fixture zone is
  never deleted or reset.

## Verification

- Isolated tests written first, failing, only where E2E cannot show the
  failure: the checkpoint survives a new adapter (relaunch) and a reopened
  database; another binding or a rejected checkpoint restarts; a retryable
  end or a cancellation keeps it.
- E2E on the test iPhone (`-t device`) and the `primary` Tart VM with
  `posato-control`, press counts and durations before and after;
  `./gradlew --no-daemon quality` on the tip.

## Decisions or blockers

- Open, blocks merge: maintainer acceptance of the ADR 0007 amendment and the
  `T-14` clause for the persisted checkpoint, which land in this pull request
  as `agent-delegated` text.
