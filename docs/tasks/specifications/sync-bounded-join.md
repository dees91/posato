# A new device joins in seconds however long the workspace was used

- **Review tier:** `high-risk`
- **Tier reason:** it changes the convergence core (ADR 0006 reduction and
  writer checkpoint), adds an encrypted, signed format element, and changes
  where the CloudKit change token comes from. A wrong merge or token loses or
  revives restrictions on every device.
- **Dependencies:** PR #258 (`sync-fast-join`), on which phase 1 builds.
- **Integration group:** one pull request per phase; this step is design only.
- **Authority:** maintainer decision of 2026-12-07 (`user-confirmed`, "start"):
  join in a few seconds on a good connection and at most a few tens of seconds
  on a poor one at any workspace age, and everyday sync that does not slow
  with age. ADR 0006, ADR 0007 and its amendments, threat model `T-02`,
  `T-03`, `T-06`, `T-14`.
- **Design:** [sync-bounded-join-design.md](sync-bounded-join-design.md);
  proposed authority text:
  [sync-bounded-join-proposed-adr.md](sync-bounded-join-proposed-adr.md).
- **Record:** [../executions/sync-bounded-join.md](../executions/sync-bounded-join.md)

## Outcome

A device joining a workspace with years of history reaches its current state
after reading one checkpoint and the changes since it, and a local edit or an
incoming page costs the same in a five-year workspace as in a new one.

## Boundaries

- Step 2 (this step): design, spike, and plan review only; no product code.
- Phase 1 changes no wire bytes or schema. Phase 2 adds checkpoints stored in
  the existing bundle record type, so the Production schema does not change.
- Non-goals: deleting operations from the zone, zone rotation, the folder
  transport, bounding the removal walk.

## Acceptance

- `AC-01` - a reviewed design with the chosen and rejected options, proposed
  ADR and threat-model text, and phases (this step).
- `AC-02` - phase 1: a local edit and one incoming page cost the same at 200
  and at 10,000 accepted operations within a constant factor (isolated test
  written first); writer-open time measured at both sizes on the test iPhone.
- `AC-03` - phase 1: the mergeable state equals the full reduction for random
  operation sets in random delivery orders (property tests written first).
- `AC-04` - phase 2: a fresh test iPhone joins about 6,000 operations in under
  10 s from the press to the last page, and a Mac clone joins from an
  iPhone-written checkpoint.

## Verification

- Common, JVM, iOS, and Swift suites; `./gradlew --no-daemon quality`.
- Test iPhone joins (`-t device --udid` of the test iPhone, test Apple Account)
  with `vm sync-fixture stats` before and after; a Mac join in a Tart clone.

## Decisions or blockers

- D1-D6 `user-confirmed` (2026-12-07), option A each; see the record.
- Spike S1 (change-token portability between devices) gates phase 2a and runs
  in parallel with phase 1. Mac-to-Mac joins are never verified (no `peer`
  golden, by decision): the second iCloud device is always the test iPhone
  with a Mac VM clone.
