# `QUALITY-025`: The iCloud and database evidence commands work where a release needs them

- **Review tier:** `standard`
- **Tier reason:** it changes only `posato-control` and its documentation.
  No product code, synchronized format, or helper changes, and the zone
  deletion keeps every guard it has.
- **Dependencies:** none; release 1.9, wave 1. `RELEASE-013` needs it.
- **Integration group:** `PR-EVIDENCE-COMMANDS`.
- **Authority:** [release roadmap](../release-roadmap.md) row `QUALITY-025`
  (revision 63), from idea 74, which `RELEASE-012` met.
- **Record:** [execution record](../executions/quality-025-evidence-commands.md)

## Outcome

A release agent reads a Mac's checkpoints with `db query`, learns from
`vm sync-fixture delete-zone` what it needs before it runs, links and removes
the test iPhone with `flow icloud` after any relaunch, and keeps the iPhone's
system log across relaunches.

## Boundaries

- `db query` returns rows of `sync_replica_checkpoint`, whose columns are
  BLOBs, instead of failing with `MalformedInputException`.
- `vm sync-fixture delete-zone` without a running clone of its line names
  that it needs one, created with `vm create` and signed in to the test
  Apple Account; its other guards do not change.
- `flow icloud link|remove` runs on the test iPhone (`-t device`) and
  expands Session's iCloud row first, as it does on a Mac clone.
- A `launch -t device` without `--system-log` keeps the reader that an
  earlier `--system-log` launch started; a new `--system-log` replaces it.
- Not part of it: `QUALITY-019` (the helper process on a release build), a
  readable iPhone database, and any change to the application.

## Acceptance

- `AC-01`: each defect is first reproduced with its command on `main`, and
  the same command passes on the branch.
- `AC-02`: `db query` on a Mac clone holding a checkpoint returns its rows.
- `AC-03`: on the test iPhone, after a relaunch, `flow icloud link` joins a
  workspace a Mac clone established and `flow icloud remove` removes it; the
  system log started before the relaunch keeps lines written after it.
- `AC-04`: the driver README and `verify-posato` describe the changed
  commands.

## Verification

- One `primary` clone with a `--verification-seams` package establishes the
  workspace and writes a checkpoint; the test iPhone joins and leaves it; the
  clone removes it, `delete-zone` deletes the zone, and the clone goes.
- `./gradlew quality` before the pull request is marked ready.

## Decisions or blockers

- None.
