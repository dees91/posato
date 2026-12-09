# `RELEASE-012`: Verify and publish Posato 1.8.0

- **Review tier:** `high-risk`
- **Tier reason:** Signed artifacts, two stable update feeds, an App Store
  submission, a Google Play update, and unsigned MSI upgrades cannot be
  taken back once installations read them; 1.8.0 is also the first release
  that reads synchronization checkpoints and compacts the local replica.
- **Dependencies:** `SYNC-029`, `SYNC-027`, `IOS-008`, `SYNC-022`, and
  `DESIGN-006` are merged (PRs #253, #256, #258, #260, #261, #263, #264,
  #265); `DOCS-009` merges before R. Release 1.8, wave R1.8/W3.
- **Integration group:** `PR-RELEASE-1-8`, milestone `1.8.0`.
- **Authority:** [release roadmap](../release-roadmap.md), row
  `RELEASE-012`; [`releasing.md`](../../development/releasing.md); the
  [`RELEASE-011` record](../executions/release-011-release-1-7.md) (the last
  release); [Google Play publishing](../../development/google-play.md);
  [ADR 0006](../../decisions/0006-apple-mvp-encrypted-operation-and-convergence.md)
  (checkpoint and local compaction amendments);
  [ADR 0007](../../decisions/0007-apple-workspace-bootstrap-and-native-sync-boundary.md);
  [ADR 0008](../../decisions/0008-macos-update-delivery.md).
- **Record:** [execution record](../executions/release-012-release-1-8.md)

## Outcome

Follow `releasing.md`. Differences for 1.8.0:

- **Mandate** (`user-confirmed`, 2026-12-08): a product defect found during
  the release is fixed test-first in its own pull request through
  `babysit-pr`, followed by a new R, new candidates, and a rerun of the
  affected lines, and the release continues. The agent gives the go of
  step 6 once the checks and the completed-change review pass. The full
  matrix of step 4, iCloud included. iOS release type automatic after
  approval (`after-approval`). Issue replies are drafted and posted only
  after the maintainer's approval; milestone `1.8.0` has no issues. The
  closeout starts at once after publication. Every other question is
  decided by the agent and recorded as `agent-delegated`.
- **Packaging merges before R:** as in 1.5 to 1.7, `DOCS-009` merges
  through `babysit-pr` before R, so R contains
  `docs/releases/1.8.0-appcast-notes.txt`; step 6.1 only moves
  `PRIVACY.md`'s effective date when publication falls on another day than
  the one `DOCS-009` set. The window in which `posato.app` names 1.8 while
  the downloads are 1.7 is accepted, as in 1.6 and 1.7.
- **Versions:** `MARKETING_VERSION = 1.8.0` and Android `versionName`
  1.8.0; macOS build 35 for both architectures (both published feeds hold
  34); iOS build 11 (`store status`' `nextBuildNumber` on 2026-12-08);
  Android build digit 1, so the APK and the AAB of one Gradle run carry
  `versionCode` 1080001 (above Play's 1070001).
- **Checkpoints and compaction (`SYNC-029`):** R must not change
  `CheckpointWritingGate` (`READER_RELEASE` 1.8.0, `FIRST_WRITING_RELEASE`
  1.9.0). No 1.8.0 build writes a checkpoint: `verifyCheckpointReleaseGate`
  passes in `quality` on R; the release DMGs carry no verification seam;
  a development build of R without the verification switch writes none
  (the iPhone's `Posato sync checkpoint writing` line reads `GATED` or
  `NOT_AUTHORED`, the Mac's `sync_checkpoint_writing` holds no attempt).
  Local compaction is not switched off in release builds: it runs by the
  amendment's rule (200 droppable accepted rows older than 8 days after a
  completed pass), so on a fresh workspace it reports `NOT_DUE`; the
  verification switch is honored only in a debug iOS binary and a Mac seams
  package.
- **iCloud on development builds of R**, as in 1.7: release builds use the
  Production CloudKit environment and cannot pair with a development-signed
  iPhone, and a checkpoint can only be written by a verification build
  (a `--verification-seams` Mac package refuses Developer ID and
  Production). The pair is the test iPhone and one `primary` clone, never
  two Macs. The development builds come from R, or from a commit whose
  product tree differs from R only in the version lines, shown with
  `git diff --name-only`.
- **Row checks:**
  - `SYNC-029`: on a long-history workspace (about 2,000 accepted
    operations seeded with two `flow import` files of 1,000 domains), a
    seams clone writes a checkpoint (`vm sync-fixture checkpoint`), and a
    fresh Mac clone and a fresh iPhone join from it; join times against
    phase 2a's runs on `main`, the merged checkpoint, and `vm sync-fixture
    stats` before and after are recorded. Nothing writes a checkpoint
    without the switch (`GATED` after the seed), and local compaction
    reports `NOT_DUE` with no `sync_replica_base` row.
  - `SYNC-027`: with the test iPhone and the Mac clone both live, a change
    made on one is measured until it shows on the other, in both
    directions, several times each; the expected bound is about 10 s plus
    the sender's own pass.
  - `IOS-008` and `SYNC-022`: on the long-history zone, after a removal,
    one **Sync with iCloud** press links the iPhone and one links a fresh
    Mac clone; one **Remove workspace** press removes on the iPhone and one
    on the Mac. Presses are counted; a second Mac removal press is the
    known `open` residual, recorded, not a defect.
  - `DESIGN-006`: on each platform, the iPhone included, one
    representative action shows its progress, ignores a second press while
    it runs, and one failure shows its cause and next step (for example **Sync now** or a folder action with the
    network or folder taken away).
- **Full matrix:** `releasing.md` step 4 without reductions: `primary`
  with the fresh arm64 DMG and the replacement of the 1.7.0 DMG by
  `vm install --replace`; `ventura` with the Intel DMG and its
  verification candidate; the test iPhone upgraded from a development
  build of `v1.7.0` with state to R; iCloud as above; the Linux clone with
  the arm64 `.deb` (an upgrade from 1.7.0); Posato's Android emulator with
  the signed APK (an upgrade from the 1.7.0 APK); a Windows clone with the
  arm64 MSI (an upgrade from 1.7.0); folder sync between the release
  builds; and the in-app update from 1.7.0 on a kept `primary` clone after
  publication.
- **Release assets:** ten: the eight of `releasing.md` step 7 plus
  `Posato-1.8.0-arm64.msi` and `Posato-1.8.0-x64.msi`; one `SHA256SUMS`
  covers the other nine. The arm64 MSI is built in the Windows guest from a
  clean clone of R, the x64 MSI by the `Windows package` workflow on R,
  both unsigned.
- **Google Play:** the upload-signed AAB with its R8 mapping goes to the
  internal track with the `DOCS-009` release notes, then after the go
  `play listing` and `play promote --version-code 1080001 --from internal
  --to production`, one after the other, before the GitHub Release.
- **Store:** `store prepare` with the `DOCS-009` text for the six locales,
  `after-approval`.

## Rollback per channel

- **Mac:** `releasing.md` step 7: `gh release edit v1.7.0 --latest`, hold
  iOS, and revert the packaging commit on `main`. Installations already on
  1.8.0 stay there; a fix build takes 36 or higher. Do not reinstall
  1.7.0 over data that 1.8.0 has opened: 1.8.0 moves the database from
  version 18 to 23 (`observed` on the `primary` replacement), and ADR 0006
  states that an older release cannot open it (`source-claim`, not tried
  here); the same holds for a Linux `.deb` downgrade.
- **Google Play:** no halt or staged rollout in the tool; the internal
  track and the go are the brake; afterwards a fix forward with the next
  digit or version, or a halt in Play Console by the maintainer.
- **iOS:** `store withdraw` before App Review approves; afterwards a fix
  through a new build.
- **Windows, Android APK, Linux:** none downgrades in place; a fix needs a
  newer version (an APK `versionCode` above 1080001, an MSI above 1.8.0).
- The `v1.8.0` assets stay downloadable if `v1.7.0` becomes latest again.

## Boundaries

- No new features; a defect found here gets its own fix pull request.
- Public copy is `DOCS-009`'s; the GitHub release notes come from its
  record.
- Authenticode signing, the Microsoft Store, staged Play rollouts, and
  checkpoint writing in a release build are out of scope.

## Acceptance

- `AC-01`: both DMGs and feeds, the APK, the AAB, both `.deb` files, and
  both MSI packages come from R; the record lists their hashes, the
  consumed build numbers, and the Android digit; the host checks of
  `releasing.md` step 3 pass, including the absence of the verification
  seam in both DMGs.
- `AC-02`: the full matrix in the record passes, including the row checks,
  and after publication 1.7.0 updates in the app to 1.8.0.
- `AC-03`: tag `v1.8.0` and its GitHub Release exist and are latest; the
  downloaded assets match the verified outputs; both public feeds verify.
- `AC-04`: Google Play's production track holds 1080001 in six languages;
  iOS 1.8.0 is `WAITING_FOR_REVIEW` with automatic release; the site, the
  README, and the limits page show the release; Projects says Done and
  milestone `1.8.0` is closed.

## Verification

<!-- Unattended by default (AGENTS.md): macOS in a Tart VM with --vm, never on the host Mac; iOS on the test iPhone. -->

- The matrix in the record's plan, on the release builds, the Intel
  verification candidate, and development builds of R for iCloud.

## Decisions or blockers

- Decided 2026-12-08 (`user-confirmed`): the mandate above.
