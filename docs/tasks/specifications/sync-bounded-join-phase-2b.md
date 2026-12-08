# Bounded join, phase 2b: devices write checkpoints

- **Review tier:** `high-risk`
- **Tier reason:** devices sign and publish a checkpoint that every joiner
  trusts as its whole state, retire authors, prune facts, and delete
  records by name. A wrong prune, retirement, or token loses or revives
  restrictions on every device that joins; a writer enabled one release too
  early stops every device of the previous release.
- **Dependencies:** phase 2a (#261, reader) merged first; decisions D1-D6
  (`user-confirmed` 2026-12-07); the 2a handoff.
- **Integration group:** one pull request; release N+1 of the design
  (writer), shipped switched off until release N+1 by the release gate.
- **Authority:** overnight mandate of 2026-12-07 (`user-confirmed`,
  decisions delegated to the coordinator); design sections 4.2 to 4.4 of
  [sync-bounded-join-design.md](sync-bounded-join-design.md); ADR 0006
  "Bounded-join checkpoint amendment" (**Writing**, **Retirement**,
  **Evaluation**); ADR 0007 checkpoint amendments; threat model `T-02`,
  `T-03`, `T-06`, `T-14`.
- **Record:** [../executions/sync-bounded-join-phase-2b.md](../executions/sync-bounded-join-phase-2b.md)

## Outcome

iOS and Mac devices write checkpoints from their ordinary exchange as ADR
0006 **Writing** says, from the release after the reader; and a fresh Mac
joins from a checkpoint in a few seconds, like the iPhone.

## Boundaries

- Writing: after a pass that ended completed with nothing pending; signed
  by this process's incarnation, whose registration the checkpoint covers;
  at most once per UTC day; only when at least 100 operations arrived since
  the newest known checkpoint or it is older than 7 days. The loser of a
  day deletes its own chunks. Own earlier incarnations whose operations the
  checkpoint covers are retired; facts no evaluation at or after `H - 24 h`
  reads are pruned.
- Release gate (D1): writing is on only from the release after the one that
  first ships the reader; verification builds may switch it on.
- Mac join: the companion stops spending a page read per checkpoint chunk.
- Non-goals: local compaction (phase 3), the folder transport, the removal
  walk, writing from Android, Linux, or Windows.

## Acceptance

- `AC-01` - the writing rules hold (daily, 100 operations or 7 days,
  completed pass, nothing pending, own incarnation, gate, loser cleanup);
  tests written first with a fake mailbox.
- `AC-02` - for random histories, a joiner from a pruned checkpoint
  evaluates sessions, schedule occurrences, breaks, and windows at every
  instant `t >= H - 24 h` exactly like a joiner from the unpruned state,
  also after late operations (tests written first).
- `AC-03` - retirement lists only this device's earlier incarnations whose
  every operation the checkpoint covers, never the signer, and carries
  merged retirements forward; a joiner stages a retired author's later
  operations (tests written first).
- `AC-04` - the gate: a build below the first writing release never writes
  or looks up for writing, unless it is a verification build switched on;
  a quality check fails when the reader release and the first writing
  release are not consecutive or the reader release shipped without the
  reader.
- `AC-05` - on the test iPhone and a fresh Mac clone at about 3,000
  records: the iPhone writes and a fresh Mac joins, the Mac writes and a
  fresh iPhone joins, both by the real path; the Mac joins in about 8 s or
  less, against #261; a build that is not switched on does not write.

## Verification

- Common, JVM, iOS, and both Swift suites; `./gradlew --no-daemon quality`.
- Test iPhone (`-t device --udid` of the test iPhone) and Mac clones
  `--line primary`, `vm sync-fixture stats` before and after, the device
  system log once, full cleanup.

## Decisions or blockers

- ADR and threat-model text is written as `user-confirmed` (2026-12-08,
  accepted by the coordinator under the maintainer's overnight mandate;
  confirmed by the maintainer on 2026-12-08) and listed in the pull request.
