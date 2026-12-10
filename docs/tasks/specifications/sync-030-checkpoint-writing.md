# `SYNC-030`: Checkpoint writing turns on in 1.9.0

- **Review tier:** `high-risk`
- **Tier reason:** from 1.9.0 every Apple device signs and publishes a
  checkpoint that each joiner trusts as its whole state. A writer that a
  1.8.0 device cannot read, or that a compacted replica seals wrongly,
  loses or revives restrictions on every device that joins, in Production.
- **Dependencies:** `SYNC-029` phases 2a, 2b, and 3 (#261, #263, #265),
  shipped in 1.8.0 with writing gated off.
- **Integration group:** one pull request; joins release 1.9 at its
  planning checkpoint (1.9 is not composed yet).
- **Authority:** roadmap revision 56 (`user-confirmed`, 2026-12-10);
  [bounded-join design](sync-bounded-join-design.md) D1 and 4.3; ADR 0006
  and ADR 0007 checkpoint amendments.
- **Record:** [../executions/sync-030-checkpoint-writing.md](../executions/sync-030-checkpoint-writing.md)

## Outcome

Evidence on real devices that 1.9.0 can write checkpoints: the test iPhone
joins from a checkpoint a Mac wrote, a fresh Mac joins from one the iPhone
wrote, a build of tag `v1.8.0` receives past and joins from a checkpoint
the current code wrote, and a compacted replica writes one that joiners
read; with every defect found fixed, and a decision on what 1.9.0 needs
beyond its version.

## Boundaries

- The gate stays as it is: writing follows `MARKETING_VERSION`. The
  version is not bumped here; a 1.9.0 build exists only uncommitted, for
  evidence.
- The published 1.8.0 builds use CloudKit Production and cannot reach the
  Development zone of verification builds; the 1.8.0 leg uses a build of
  tag `v1.8.0`, whose gate code is identical to the release.
- Non-goals: folder checkpoints, `SYNC-028` push, a new writing policy,
  devices on 1.7.x or earlier (design 4.3: they stop receiving).

## Acceptance

- `AC-01` - a fresh test iPhone (current code) joins from a checkpoint a
  Mac clone wrote: its log reads `merged=true`.
- `AC-02` - a switched-on test iPhone writes a checkpoint (`WRITTEN`) and a
  fresh Mac clone joins from it: a merged checkpoint row and the iPhone's
  edit.
- `AC-03` - a `v1.8.0` build that was linked before the checkpoint keeps
  receiving after it, and a fresh `v1.8.0` install joins from it.
- `AC-04` - a replica compacted before the pass that writes seals a
  checkpoint that joiners merge with every set intact.
- `AC-05` - a decision, with evidence, on what 1.9.0 needs beyond the
  version (the gate opens on a 1.9.0 Mac package and iOS build without the
  switch; `verifyCheckpointReleaseGate` passes at 1.9.0).

## Verification

- Test iPhone (`-t device --udid` of the test iPhone) and `--line primary`
  clones of `--verification-seams` packages, CloudKit Development, `vm
  sync-fixture stats` before and after each workspace, full cleanup.
- A bug fix starts with a failing regression; `./gradlew --no-daemon
  quality` on the final tip.

## Decisions or blockers

- The iPhone's XCTest passcode prompt is a maintainer-only step; it blocks
  the iPhone legs if it appears.
