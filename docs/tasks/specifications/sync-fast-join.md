# A new device joins a long iCloud history much faster

- **Review tier:** `high-risk`
- **Tier reason:** it changes how the consume path pages the CloudKit change
  history and when the operation cursor is committed on both Apple
  platforms, the companion page frame, and the replica writer's commit path.
  A cursor committed past an unapplied change loses operations for good.
- **Dependencies:** none; follows the join measurement of 2026-12-07.
- **Integration group:** one pull request
- **Authority:** maintainer decision of 2026-12-07 (`user-confirmed`): join
  times are unacceptable; this is step 1, the quick wins without a format or
  schema change. ADR 0006 (atomic apply, staging caps), ADR 0007 and its
  2026-12-06 amendment (one change per applying page), `SYNC-007`.
- **Record:** [../executions/sync-fast-join.md](../executions/sync-fast-join.md)

## Outcome

A fresh test iPhone joins a workspace with about 2,000 operations at least
five times faster than on `main`. The local cost of applying one operation
grows about a hundred times more slowly with the history already applied.

## Boundaries

- The fetch that applies bundles reads up to 100 changes per page on iOS
  and the Mac companion. When a page does not fit the existing companion
  response frame, the Mac fetches once more from the same token with the
  largest prefix that fits, at least one change.
- A page is applied all or nothing in one replica transaction, together with
  its change token. Any failure inside a page commits nothing, so the next
  fetch rereads the page from the same state. The 32 per author and 128
  total staging caps and their at-cap outcome are unchanged.
- The writer classifies a page in author-sequence order (stable), against an
  in-memory index, and
  materializes the replica a fixed number of times per page instead of per
  operation.
- Non-goals: snapshots or compaction (step 2, a format change); the folder
  transport's page size; the enumeration traversals; CloudKit schema.

## Acceptance

- `AC-01` - the token is never committed past a change that was not durably
  applied or staged, including at the staging cap and after a crash inside
  a page (isolated tests, written first).
- `AC-02` - the full replica reads per page are bounded by a constant, not
  by the page size (isolated test, written first).
- `AC-03` - on the test iPhone, a fresh join of about 670 and about 2,000
  operations, `main` against the branch, with the remaining growth per
  1,000 operations; the target is at least 5x at about 2,000.
- `AC-04` - a Mac clone joins the same history on the branch and converges.

## Verification

- Common, JVM, iOS, and both Swift suites; `./gradlew --no-daemon quality`.
- Test iPhone joins (`-t device --udid` of the test iPhone, test Apple
  Account) at both history sizes, `vm sync-fixture stats` before and after,
  one branch run with the system log; one Mac join in a Tart clone.

## Decisions or blockers

- The maintainer accepted the ADR 0007 amendment for the applying page size
  (`user-confirmed`, 2026-12-07).
