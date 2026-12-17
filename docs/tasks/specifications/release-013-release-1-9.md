# `RELEASE-013`: Verify and publish Posato 1.9.0

- **Review tier:** `high-risk`
- **Tier reason:** Signed artifacts, two stable update feeds, an App Store
  submission, a Google Play update, unsigned MSI upgrades, and a CloudKit
  Production schema change cannot be taken back once installations read
  them; 1.9.0 is also the first release that writes synchronization
  checkpoints, changes the synchronized model (daily limits), and moves
  website blocking on Linux and Windows to a local resolver.
- **Dependencies:** every delivery row of release 1.9 is merged (`SYNC-030`,
  `SYNC-028`, `PLATFORM-006`, `MACOS-025`, `TARGETS-014`, `PLATFORM-007`,
  `TARGETS-015`, `QUALITY-025`, `QUALITY-019`, `HELP-001` to `HELP-004`,
  `QUALITY-029` to `QUALITY-031`, `DESIGN-007`, `DESIGN-008`); `DOCS-010`
  (#307) stays open until step 6.1. Release 1.9, wave R1.9/W7.
- **Integration group:** `PR-RELEASE-1-9`, milestone `1.9.0`.
- **Authority:** [release roadmap](../release-roadmap.md), row
  `RELEASE-013`; [`releasing.md`](../../development/releasing.md); the
  [`RELEASE-012` record](../executions/release-012-release-1-8.md);
  [Google Play publishing](../../development/google-play.md);
  ADR 0004 to ADR 0007 and ADR 0010 with their 1.9 amendments.
- **Record:** [execution record](../executions/release-013-release-1-9.md)

## Outcome

Follow `releasing.md`. Differences for 1.9.0:

- **Mandate** (`user-confirmed`, 2026-12-17): the agent gives the go of
  step 6 after the checks and the completed-change review; iOS release type
  `after-approval`; the full matrix of step 4 without reductions; milestone
  `1.9.0` has no open issues; a product defect found here is fixed
  test-first in its own pull request through `babysit-pr`, followed by new
  candidates and a rerun of the affected lines; the closeout starts at once
  after publication. Every other question is decided by the agent and
  recorded as `agent-delegated`.
- **Packaging merges at publication:** `DOCS-010` is held as a draft until
  step 6.1, where it gets the publication date in all six privacy policies
  and in the six 1.9 blog posts (`date:`), and merges before the release
  pull request. R therefore adds `docs/releases/1.9.0-appcast-notes.txt`
  itself, byte for byte from the `DOCS-010` head, and `store prepare` reads
  that head.
- **Versions:** `MARKETING_VERSION = 1.9.0` and Android `versionName`
  1.9.0; macOS build 36 (both published feeds hold 35); iOS build 12
  (`nextBuildNumber` on 2026-12-17); Android digit 1, `versionCode`
  1090001. Nothing else changes in R; `CheckpointWritingGate` is untouched.
- **CloudKit Production schema (`SYNC-028`):** Production holds
  `PosatoWorkspaceV1` and `PosatoEncryptedBundleV1`; Development adds
  `PosatoPauseStartedV1` and `PosatoPauseEndedV1` (field `n`, `BYTES`) with
  just-in-time indexes. As in `SYNC-017` (D2), the indexes are removed from
  Development by an index-free import before the iCloud line proves the
  notice on that schema; then the maintainer deploys it in the CloudKit
  Console (the one step no API offers) before `store submit`. Signal writes
  are best effort, so a missing type never fails a pass.
- **iOS archive:** the exported IPA carries `aps-environment` `production`
  beside the Production CloudKit container. **App Privacy:** the public
  label reads "Data Not Collected"; the maintainer reads the answers in
  App Store Connect against the push token (which only Apple receives)
  before `store submit`.
- **Rows proved on the candidates:**
  - `SYNC-030`: a 1.9.0 Mac writes a checkpoint by version alone and a
    1.8.0 iPhone joins from it; a 1.9.0 iPhone writes one and a 1.8.0 Mac
    joins from it (Development builds of R and of `v1.8.0`).
  - `SYNC-028`: a pause started and ended early on the Mac shows the
    notice on the iPhone with Posato in the background.
  - `TARGETS-014`, `PLATFORM-007`: a paused website blocks a subdomain on
    the Mac, Android, Linux, and Windows; on Linux and Windows the resolver
    routing is present during a pause and absent after, with the upgrade
    from 1.8.0 adding the Linux stop hook.
  - `TARGETS-015`: a daily-limit window opens and closes on the Mac and
    the iPhone, and a window opened on one device applies on another.
  - `MACOS-025`: `proxy-gap --expect no-gap` on the Developer ID build.
  - `HELP-003`: What's new shows once after every upgrade from 1.8.0 and
    never after a fresh setup; the FAQ opens; a "?" opens the guide.
  - `DESIGN-007`, `DESIGN-008`: the row menu on the Mac and the iPhone,
    the rule sheet on the iPhone. `QUALITY-019`, `QUALITY-025`: the driver
    commands the lines use, on release builds.
  - `HELP-002`, `QUALITY-031`: the help pages and the 1.9 blog post with
    their images are live after publication.
- **Linux and Windows:** step 4's `/etc/hosts` and address-filter checks
  stay, and the resolver checks join them (`linux check routing`,
  `windows check routing`, and a killed helper failing open).
- **Release assets:** ten, as in 1.8: step 7's eight plus
  `Posato-1.9.0-arm64.msi` (built in the Windows guest from a clean clone
  of R) and `Posato-1.9.0-x64.msi` (the `Windows package` workflow on R),
  both unsigned; one `SHA256SUMS` covers the other nine.
- **Google Play:** the AAB and its R8 map to the internal track with the
  `DOCS-010` notes; after the go `play listing` and `play promote --version-code
  1090001 --from internal --to production`, before the GitHub Release.

## Rollback per channel

- **Mac:** `gh release edit v1.8.0 --latest`, hold iOS, and revert the
  packaging commit; a fix build takes 37 or higher. 1.9.0 moves the
  database from version 23 to 25, which 1.8.0 cannot open (`source-claim`,
  ADR 0006), so never reinstall 1.8.0 over opened data; the same holds for
  Linux. Once a daily limit is used in a workspace, its 1.8 devices stop
  syncing, so fixing forward is preferred over making 1.8.0 latest again.
- **Google Play:** fix forward with the next digit or version, or a halt in
  Play Console by the maintainer. **iOS:** `store withdraw` before approval.
- **Windows, Android APK, Linux:** fix forward only. **CloudKit:** a
  deployed type and the checkpoint records written in Production are
  permanent; unused types cost nothing.

## Boundaries

- No new features; a defect gets its own fix pull request.
- Public copy is `DOCS-010`'s. Authenticode signing, staged Play rollouts,
  and verification of a release-signed iPhone (TestFlight) are out of scope.

## Acceptance

- `AC-01`: every asset, the IPA, and the AAB come from R, with hashes,
  build numbers, and the Android digit in the record; the host checks of
  step 3 pass; the IPA carries `aps-environment` `production`.
- `AC-02`: the full matrix and the row checks pass; after publication 1.8.0
  updates in the app to 1.9.0 and shows What's new once.
- `AC-03`: tag `v1.9.0` and its latest release exist; the assets match;
  both public feeds verify; the help pages and the 1.9 blog post answer.
- `AC-04`: Play production holds 1090001 in six languages; iOS 1.9.0 is
  `WAITING_FOR_REVIEW` with automatic release; the CloudKit Production
  schema holds both signal types; Projects says Done; milestone closed.

## Verification

<!-- Unattended by default (AGENTS.md): macOS in a Tart VM with --vm, never on the host Mac; iOS on the test iPhone. -->

- The matrix in the record's plan, on the release builds, the Intel
  verification candidate, and Development builds of R and of `v1.8.0`.

## Decisions or blockers

- Decided 2026-12-17 (`user-confirmed`): the mandate above.
- The CloudKit Console deploy needs the maintainer.
