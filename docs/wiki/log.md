# Wiki Log

## [2026-08-24] ingest | Seed MVP knowledge from feasibility work

- Created the embedded wiki and mandatory repository routing.
- Synthesized product, architecture, synchronization, enforcement, privacy,
  reuse, and open-decision knowledge from the recorded research revision.
- Kept experiment code, execution artifacts, and machine-local configuration
  with the feasibility work instead of treating them as an MVP baseline.
- Preserved every feasibility result as bounded evidence rather than a
  production or MVP claim.

## [2026-08-24] correction | Focus the repository narrative on product evidence

- Reframed the repository around a fresh MVP implementation informed by the
  completed synchronization PoC and enforcement spike.
- Retained experiment provenance, production limits, and the optional read-only
  feasibility reference without making research history part of the product
  introduction.

## [2026-08-24] decision | Set the route to the first MVP code pull request

- Defined the next milestone as the first pull request containing production
  application code rather than another PoC or architecture spike.
- Accepted seven preceding gates: MVP scope, product identity, product and
  design baseline, architecture baseline, quality contract, vertical PR
  decomposition, and manual Apple resource setup.
- Fixed PR #1 to a fresh KMP application skeleton with accepted identifiers, a
  minimal shared Compose screen on macOS and iOS, semantic platform contracts
  with fakes, baseline tests, and CI.
- Excluded blocking and synchronization implementation from PR #1 and routed
  current work to MVP scope and minimum product identity.

## [2026-08-25] decision | Accept the first MVP scope

- Included website and application blocking, bounded manual sessions, Apple
  synchronization, and first- and second-device onboarding on macOS and iOS.
- Required exact domain synchronization and semantic application-policy
  synchronization with device-local platform selections.
- Allowed intentional early session termination while deferring stronger UX
  friction, schedules, and total-key-loss recovery.
- Accepted a current-plus-previous-major OS support policy and a physical Mac
  and iPhone end-to-end product-flow measure.
- Excluded product accounts and relays, behavioral tracking, Android and Linux
  implementation, cloud-delivery guarantees, and administrator-resistant
  claims.

## [2026-08-25] decision | Separate synchronization trust by workspace mode

- Accepted CloudKit Private Database transport, synchronizable-Keychain
  workspace-key delivery, and Apple Account/iCloud Keychain membership for the
  Apple MVP.
- Replaced Blocker QR and cross-device approval in Apple onboarding with one
  **Sync with iCloud** action per installation and a required missing-key
  waiting state.
- Retained one common application-encrypted, authenticated, and signed
  operation format for CloudKit and portable-folder transports.
- Retained explicit device identity, membership, QR approval, per-device
  wrapping, key epochs, revocation, and optional recovery for later portable
  mode.
- Required a new portable workspace and key epoch for migration, with no live
  bridge, dual-write, or parallel CloudKit-folder authority.
- Recorded the production decision in ADR 0002 while preserving feasibility
  ADR 0001 and PoC results as historical evidence.

## [2026-08-25] research | Screen product identity naming candidates

- Compared five naming directions against the accepted self-directed,
  privacy-preserving friction model and English/Polish usability.
- Performed preliminary Apple storefront, GitHub repository-name, RDAP domain,
  and general-web collision checks without treating them as trademark or
  purchase clearance.
- Recorded **Kind Friction** as the strongest current recommendation and
  **Manual Mode** as the clearest alternative, both still awaiting maintainer
  acceptance.
- Retained **Blocker** only as a historical working name because direct product
  and open-source collisions make it unsuitable as the recommended public
  identity.

## [2026-08-25] correction | Narrow product name finalists

- Recorded the maintainer's shortlist of **Kind Friction** and **Rallent**;
  the other screened names are no longer finalists.
- Compared both names in the same active-session context with equal visual
  weight: warm, human, and values-led for **Kind Friction**; cool, rhythmic,
  and more ownable for **Rallent**.
- Kept the visual concepts as decision aids rather than accepted Gate 3 design
  direction or final logo work.

## [2026-08-25] research | Add pronunciation and domain criteria

- Added Polish pronunciation ease and domain availability as maintainer-set
  criteria for choosing between **Kind Friction** and **Rallent**.
- Rechecked `.com`, `.app`, `.org`, `.dev`, `.io`, and `.pl`: both `.com`
  domains are registered, while the remaining checked names returned no
  registration record at the time of the check.
- Recorded **Rallent** as the current recommendation because its Polish
  pronunciation and spoken spelling are substantially easier; retained the
  final choice as open and the domain result as a point-in-time screen.

## [2026-08-25] research | Explore Rallent-derived names and domain hacks

- Explored **Ralento**, **Rallento**, **Ralent**, **Ralenti**, and **Ralendo**
  for Polish pronunciation, semantic fit, preliminary collisions, and current
  registration state.
- Found no registration object for `ralen.to` or `rallen.to`; recorded
  `ralen.to` as the strongest coherent hack, but only as a possible redirect
  rather than a canonical-domain recommendation.
- Identified **Ralento** as the strongest phonetic refinement but recorded its
  active safe-driving `.com` collision and nonstandard Italian spelling.
- Kept **Kind Friction** and **Rallent** as the only maintainer-confirmed
  finalists; no derivative was promoted by the research alone.

## [2026-08-25] research | Explore names adjacent to the Rallent idea

- Expanded the search from the **Rallent** spelling family to measured pace,
  calm reflection, voluntary resistance, and gradual slowing.
- Screened direct musical terms and rejected names with active adjacent
  products or crowded namespaces, including **Cadento**, **Retempo**, and
  **Calando**.
- Identified **Posato** as the strongest new spoken and emotional candidate and
  **Misurato** as the strongest measured-limits concept; found no registration
  object for their `.app` domains or for `misura.to` at the time of checking.
- Preserved the existing maintainer-confirmed shortlist and recorded both new
  names as advisor recommendations awaiting selection, not accepted identity.

## [2026-08-25] correction | Retain Posato from the adjacent-name pass

- Retained **Posato** as the only name from the conceptually adjacent
  exploration for continued comparison.
- Left **Misurato**, **Pacato**, **Volento**, and **Calando** as research
  history rather than live candidates.
- Recommended a three-direction comparison of **Kind Friction**, **Rallent**,
  and **Posato**, with no fourth name added merely for symmetry.
- Clarified that `ralen.to` spells **Ralento** and therefore belongs to a
  nested variant experiment rather than serving as a matching **Rallent**
  domain.

## [2026-08-25] correction | Set the four-name final comparison

- Confirmed **Kind Friction**, **Rallent**, **Ralento**, and **Posato** as four
  separate proposals for the final comparison.
- Reclassified **Ralento** from a nested spelling experiment to an independent
  proposal and associated `ralen.to` with that proposal.
- Rechecked a common domain set and recorded the active `ralento.com` consumer
  collision, the `posato.io` registration, and the no-object result for
  `ralen.to`.
- Recorded the weighted advisor assessment and recommendation allocation:
  **Posato** 38%, **Rallent** 30%, **Kind Friction** 22%, and **Ralento** 10%,
  with the final product-name decision still open.

## [2026-08-25] research | Recommend canonical domains for the finalists

- Rechecked `kindfriction.app`, `rallent.app`, `ralento.app`, and `posato.app`;
  registry RDAP returned no registration object for all four at the time of
  checking.
- Recommended the matching `.app` domain as the canonical address for each
  proposal to preserve exact public spelling and one consistent product-domain
  pattern.
- Retained `ralen.to` only as a possible **Ralento** redirect and kept registrar
  purchase, pricing, premium-name, reservation, and legal checks open.

## [2026-08-25] decision | Select Posato product identity

- Accepted **Posato** as the product name, display name, and unchanged short
  fallback; retired **Blocker** to historical working-name provenance.
- Selected `posato.app` as the canonical public domain without claiming that
  registrar purchase or maintainer control has completed.
- Promoted the accepted public identity, dated collision evidence, and the
  branding-versus-durable-identifier boundary to
  `docs/product/product-identity.md`.
- Updated current repository and wiki handoffs to **Posato** while preserving
  **Blocker** where it identifies the repository path, research history, or
  dated decision provenance.
- Left Gate 2 open for domain-control confirmation and acceptance of the stable
  reverse-DNS namespace and component naming pattern.

## [2026-08-25] correction | Align repository path references with Posato

- Removed stale statements that the repository still used the historical
  `blocker-mvp` directory name.
- Retained **Blocker** only where it identifies research history or dated
  decision provenance.

## [2026-08-25] decision | Complete the minimum product identity

- Recorded the maintainer's confirmation that `posato.app` was purchased and
  is under maintainer control without storing registrar, account, payment, or
  renewal details.
- Accepted `app.posato` as the stable reverse-DNS root, with
  `app.posato.<platform>` for applications and
  `app.posato.<platform>.<role>` for helpers and extensions.
- Kept exact target roles in Gate 4 and exact Apple resource registration in
  Gate 7 rather than inferring either from the naming decision.
- Marked Gate 2 complete and advanced the active handoff to the minimum product
  and design baseline.

## [2026-08-25] proposal | Define the Gate 3 brand and design candidate

- Proposed a brand foundation centered on calm self-directed agency, truthful
  state, privacy by omission, and a quiet interval between impulse and action.
- Proposed a restrained warm-neutral, Moss, and Clay palette; system
  typography; and an open-interval placeholder icon direction without
  promoting any of them into an accepted product contract.
- Added platform-fit and accessibility constraints derived from current Apple
  Human Interface Guidelines and recorded the reviewed primary sources.
- Added low-fidelity flows for onboarding, paused-item management, manual
  sessions, active blocking, synchronization, and action-required recovery.
- Kept Gate 3 open pending explicit maintainer acceptance or correction.

## [2026-08-25] decision | Accept the minimum brand and product design

- Recorded the maintainer's acceptance of the rendered Gate 3 direction and
  promoted it into the tool-neutral root `DESIGN.md` contract.
- Accepted the positioning, audience, promise, language, palette, system
  typography, open-interval placeholder mark, interface hierarchy, platform
  constraints, accessibility baseline, six low-fidelity flows, and exact PR #1
  shell content.
- Preserved unknown spacing, radius, shadow, navigation, responsive, final-logo,
  and implemented-accessibility details instead of deriving false precision
  from one brand-board rendering.
- Added product and wiki routing, marked Gate 3 complete, and advanced the
  active handoff to the MVP architecture baseline.

## [2026-08-25] correction | Make design authority routing explicit

- Added a direct `AGENTS.md` requirement to read the root `DESIGN.md` before
  brand, product-design, UI, or application-shell work.
- Clarified that the related wiki topic retains synthesis and provenance rather
  than competing with the accepted design contract.
- Replaced the stale Gate 3 `candidate` label in the wiki index with the
  accepted-baseline status.

## [2026-08-25] proposal | Add Gate 4 scaffolding and Metro inputs

- Recorded the maintainer's intent to bootstrap the production skeleton with
  Compose Multiplatform Wizard and use the `android-compose-engineering` skill
  for agent-authored Compose Multiplatform code when available.
- Recorded the maintainer's Metro selection as the only dependency-injection
  framework for the greenfield graph.
- Audited wizard revision `e639d668a45f04c2ec11b382c1ccb745b185271f`,
  including its module topology, displayed versions, generated identifiers,
  sample content, and safe-import boundary.
- Added a proposed minimal module, source-set, Metro, Apple target, deployment,
  dependency, and toolchain baseline without marking Gate 4 complete.

## [2026-08-25] decision | Accept the MVP architecture baseline

- Accepted the initial `:shared`, `:desktopApp`, and `iosApp` graph with one
  common Metro contract and compile-time platform graphs in `iosMain` and
  `jvmMain`.
- Accepted `app.posato.ios`, `app.posato.macos`, the deferred
  `app.posato.ios.activitymonitor` extension, and the deferred
  `app.posato.macos.helper` native process over authenticated, versioned IPC.
- Accepted iOS 18.0 and arm64-only macOS 15.0 deployment baselines, with a
  release-time support recheck and PR #1 responsibility for compatible stable
  toolchain pins.
- Accepted the isolated Compose Multiplatform Wizard import and sanitation
  boundary while keeping the generator and local coding skill subordinate to
  repository authority.
- Promoted the decision to ADR 0003, completed Gate 4, and advanced the active
  preparation handoff to the Gate 5 engineering quality contract.

## [2026-08-25] decision | Accept the engineering quality and task workflow

- Accepted ktlint for formatting, Detekt for static analysis, Compose Rules
  through Detekt, warning-free owned source, and a reproducible aggregate local
  quality gate whose exact implementation is selected in PR #1 task planning.
- Accepted applicable test layers, independent plan and implementation review,
  bounded correction loops, task-local acceptance and Definition of Done
  evidence, and proportional dependency, security, privacy, and PoC-reuse
  review.
- Made repository Markdown the durable task source of truth, with outcome-only
  task specifications separated from technical plans and execution records.
- Added reusable specification and execution templates plus the accepted
  bootstrap governance task and its actual review record.
- Recorded the maintainer-accepted one-time GOVERNANCE-001 transition
  exception: its
  initial documentation drafts preceded corrected-plan approval, the chronology
  remains explicit, and no later task inherits the exception.
- Accepted epics, phases, dependency waves, worktree-isolated parallel work,
  and an initial limit of three concurrent implementation tasks.
- Deferred CI configuration from Gate 5 into a separate Gate 6 task while
  retaining it as a PR #1 outcome due before PR #1 merges or the first parallel
  implementation wave begins, whichever happens first.
- Completed Gate 5 and advanced the active preparation handoff to Gate 6 MVP
  decomposition.

## [2026-08-25] experiment | Group macOS prototype tasks in large windows

- Recorded fullscreen prototype evidence that a flexible mobile-style spacer
  detached sparse macOS task content from its primary action and allowed
  supporting elements to stretch across the window.
- Added a macOS-only layout hypothesis that groups task content and actions,
  constrains notices and lists, and preserves the iPhone action placement.
- Kept exact geometry open pending maintainer review and did not promote the
  prototype values into the accepted `DESIGN.md` contract.

## [2026-08-25] experiment | Separate Free play from strict product flows

- Recorded the maintainer's confirmation that Free play should allow every
  action in any order and return attention to the Current product surface.
- Added deterministic prerequisite preparation only to Free play while keeping
  Product surface actions and Guided walkthroughs on the strict reducer.
- Verified all 30 Free play actions individually from reset and retained the
  intentional blocked start attempt in the Action required walkthrough.
- Kept the workbench convenience outside the accepted product interaction
  contract and left `DESIGN.md` unchanged.

## [2026-08-25] experiment | Exercise configurable paused items

- Recorded the maintainer's correction that the prototype must not imply a
  hardcoded website-and-application limit.
- Added custom website entry, local validation and normalization, editing,
  removal, and a synthetic multi-application picker.
- Exposed independent Mac and iPhone application mappings while keeping exact
  website domains shared across devices.
- Verified invalid and duplicate input, previous-value preservation, keyboard
  submission, responsive overflow, all 33 Free play actions, and automated
  browser accessibility checks.
- Kept synthetic application names, exact domain rules, and native picker
  behavior outside the accepted production contract; `DESIGN.md` is unchanged.

## [2026-08-25] proposal | Prepare the Gate 6 MVP roadmap

- Recorded the disposable interaction prototype as pinned UX evidence without
  promoting its workbench, fixtures, geometry, or web implementation into the
  accepted product or design contract.
- Prepared a draft 36-item Apple MVP roadmap with explicit epics, dependencies,
  serialized decision gates, concurrency-candidate waves, conflict classes,
  PR groups, physical evidence, and a separate release-readiness track.
- Added one outcome-only draft specification per work item with acceptance
  criteria, evidence categories, review applicability, and decision gates.
- Kept Gate 6 incomplete and production implementation blocked pending
  maintainer acceptance of the roadmap and linked specifications.

## [2026-08-25] decision | Accept the Gate 6 MVP roadmap

- Recorded the maintainer's acceptance of roadmap revision 1 and all 36 linked
  outcome-only task specifications.
- Completed Gate 6 and made `APPLE-001` the first incomplete Gate 7 task.
- Preserved task-local plan, independent review, dependency, evidence, and
  readiness-checkpoint requirements; acceptance does not authorize production
  scaffolding.

## [2026-08-25] correction | Streamline the engineering workflow

- Replaced universal plan review and exhaustive evidence matrices with
  Trivial, Standard, and High-risk review tiers and five Definition of Done
  principles.
- Reduced inactive Gate 6 work to 36 roadmap stubs and made task briefs
  just-in-time; the three PR #1 milestones now share one execution and review
  cycle.
- Reframed APPLE-001 as a manual Apple Developer and Xcode checklist without
  scripts, parsers, wizards, or local configuration layers.

## [2026-08-26] correction | Correct the APPLE-001 pre-scaffold boundary

- Recorded the maintainer's acceptance that Gate 7 registers four explicit App
  IDs, one App Group, and one CloudKit container while retaining
  `app.posato.sync` as a public entitlement suffix rather than a portal
  resource.
- Limited pre-scaffold Xcode verification to intended-team visibility and
  routed resource, capability, and container checks to Apple Developer and
  CloudKit Console.
- Moved target entitlement, signing, and development-profile verification to
  the tasks that configure the owning targets and capabilities, preserving a
  credential-free PR #1 skeleton.

## [2026-08-26] correction | Route Keychain Sharing to application packaging

- Recorded the maintainer's current portal observation and acceptance that
  APPLE-001 requires no Keychain action in Certificates, Identifiers &
  Profiles.
- Retained `app.posato.sync` as the public suffix and assigned iOS target
  configuration to `SYNC-005` and the macOS external-build entitlement,
  provisioning, signing, and verification path to `SYNC-006`.
- Completed the Gate 7 resource and non-Keychain portal-capability evidence
  while preserving the separate Ready to open PR #1 checkpoint.

## [2026-08-26] event | Import the Foundation application skeleton

- Recorded the supplied Wizard archive digest and selectively retained the
  Apple host and wrapper structure while excluding Android, Web, sample,
  optional dependency, icon, and local configuration surfaces.
- Added the fresh accepted `:shared`, `:desktopApp`, and `iosApp` topology with
  Metro platform graphs and the exact four-line shared shell.
- Selected Compose Multiplatform 1.10.3 after controlled inspection found that
  the 1.11.1 and 1.12.0 Skiko ICU objects exceeded the accepted iOS 18.0
  deployment target.
- Passed shared tests, platform graph compilation, credential-free Xcode 26.6
  Simulator build and launch, and macOS application-image build and launch.

## [2026-08-26] correction | Pin the Gradle daemon to Temurin 21

- Supplemented the runtime JDK guard with a checked-in daemon JVM criterion
  that takes precedence over Android Studio's JBR 25 launcher.
- Added the Gradle-owned Foojay resolver convention plugin 1.0.0 to generate
  portable Eclipse Temurin 21 provisioning URLs.
- Retained Compose Desktop's JDK vendor safeguard after it rejected Homebrew's
  JDK distribution, then passed the Foundation build from a JBR 25 launcher
  with a Temurin 21 daemon.

## [2026-08-26] decision | Accept the temporary Detekt prerelease exception

- Added `./gradlew quality` as the aggregate local formatting, analysis,
  warning, test, build, packaging, and report boundary for PR #1.
- Pinned ktlint Gradle plugin 14.2.0, ktlint 1.8.0, Detekt 2.0.0-alpha.6, and
  Compose Rules 0.6.4 after compatibility and license review.
- Accepted Detekt's prerelease only as build-time quality tooling because no
  stable Detekt release supports Kotlin 2.4.10 metadata; the first compatible
  stable Detekt 2 release is the removal trigger.
- Confirmed Compose Rules enforcement with a controlled `ModifierMissing`
  failure and retained no lint baseline or failure-tolerant mode.

## [2026-08-26] event | Configure credential-free CI

- Added one GitHub Actions job that runs `./gradlew quality` and a separate
  signing-disabled iOS Simulator host build on the arm64 `macos-15` runner.
- Selected Temurin 21 and Xcode 26.3 explicitly, pinned GitHub-maintained
  actions by immutable release commit, disabled checkout credential
  persistence, and limited repository permissions to read access.
- Recorded that no PoC workflow existed to reuse and kept `CI-001` open until
  the first hosted workflow run can be observed from a connected GitHub
  repository.

## [2026-08-26] decision | Limit automated tests to important logic

- Removed static application-shell and platform-theme UI tests that protected
  framework wiring and fixed copy rather than important product behavior.
- Limited pre-stabilization automated coverage to business, state, policy,
  validation, parsing, and boundary logic with regression value.
- Deferred golden UI testing, with Paparazzi named as a possible approach, to a
  separate post-MVP decision; platform builds and proportionate manual
  inspection remain the current UI verification boundary.

## [2026-08-26] correction | Align the shell with platform appearance

- Replaced fixed Material typography and black, white, and opacity styling
  with a narrow platform theme boundary using semantic system backgrounds,
  labels, and text sizes.
- Corrected UIKit dynamic-color conversion after manual Simulator inspection
  exposed a launch crash for an extended monochrome color space.
- Confirmed the corrected iOS launch and both desktop appearance branches; one
  opaque label color now preserves contrast while type and spacing carry the
  four-line hierarchy.

## [2026-08-26] decision | Adopt a human-owned pull request review loop

- Recorded the first successful hosted PR #1 quality run and closed `CI-001`
  without adding signing material or application credentials.
- Kept human inline comments as the primary feedback channel and added a
  manually requested `@codex review` as an independent, read-only pass.
- Assigned corrections and verification to the local implementation agent,
  thread resolution to the reviewer, and the final merge decision to the
  maintainer; automatic AI reviews remain disabled pending useful evidence.
- Observed the first manual hosted Codex review complete without a major issue
  or inline finding while the reviewed commit's hosted `Quality` job passed.

## [2026-08-26] correction | Stop hosted review loops for documentation

- Reserved hosted `@codex review` for the latest substantive code or
  configuration change.
- Excluded documentation-only status, evidence, wiki-log, and review
  bookkeeping from hosted review without weakening proportional local or human
  review for meaningful documentation.
- Made documentation-only closeout non-invalidating so recording a review
  result cannot recursively trigger another review request.

## [2026-08-26] decision | Accept the Apple MVP threat model

- Accepted ten asset and data classes, eight trust boundaries, and fifteen
  threat-to-control mappings with existing roadmap owners.
- Accepted the Apple membership, administrator and equivalent-process,
  metadata and availability, remote-wipe and total-key-loss, and memory-erasure
  residual boundaries for the MVP.
- Kept cryptographic design, diagnostics, retention and deletion, helper and
  browser contracts, iOS distribution details, and release readiness with
  their named downstream tasks.
- Retained the synchronization PoC and enforcement spike as bounded abuse-case
  and verification evidence without importing their implementation or
  production status.

## [2026-08-26] decision | Accept MVP diagnostics and support-data policy

- Accepted four bounded support questions, a closed field allowlist, explicit
  prohibited data, and allowlist-first redaction for every future producer.
- Accepted local capture as off by default, unavailable for diagnostic use
  after at most 24 hours, and bounded to 500 records and 512 KiB in protected
  no-backup storage with lifecycle-truthful physical cleanup.
- Required previewed user-controlled export and retained no automatic
  telemetry, analytics, crash upload, support store, processor, or system-
  console diagnostic surface.
- Used final PoC and enforcement-spike privacy evidence only for synthetic
  canary, categorical result, redaction, and cleanup test ideas without
  importing implementation or production status; no diagnostic producer was
  implemented by this decision.

## [2026-08-26] decision | Accept macOS helper ownership and lifecycle

- Selected a short-lived normal-user Swift session helper and a minimal Swift
  root launch daemon while retaining Kotlin ownership of product policy and
  session meaning.
- Accepted Service Management lifecycle, fixed signed IPC peers, the one-use
  `app.posato.macos.proxy.apply` right, atomic HTTP and HTTPS proxy ownership,
  and durable repeatable recovery without a custom watchdog or shell surface.
- Limited automatic restoration claims to paths where the exact daemon can run
  and routed browser and proxy coexistence, concrete IPC and packaging,
  application identity, and distribution to their existing downstream tasks.

## [2026-08-26] decision | Accept macOS browser enforcement and coexistence

- Accepted Safari and Chrome Stable as the only positive macOS browser claims,
  with exact release-version evidence required for network denial and fixed
  same-tab presentation in regular and private contexts.
- Bounded exact-domain enforcement to HTTP port 80 and HTTPS port 443, required
  a complete no-fallback proxy chain, and rejected conflicting proxy automation
  or detected routing overlays without modifying them.
- Accepted the two necessary volatile data boundaries, the Apple Events
  presentation race, content-erasure limit, restoration on network transitions,
  and downstream MACOS-004 physical and privacy-canary evidence gate.

## [2026-08-27] implementation | Persist policy with standard SQLDelight lifecycle

- Classified exact-domain rows as active app-private configuration with no TTL;
  an empty replacement removes every domain row atomically.
- Selected SQLDelight's standard schema initialization, versioning, migrations,
  and platform drivers without a custom database-management layer.
- Bound the standard platform driver, generated database, and ready store
  directly in each app-scoped Metro graph, with suspending store work on the
  platform database dispatcher and replacement in one SQLDelight transaction.
- Reduced v1 to revision metadata and canonical domains, committed the generated
  schema baseline, linked system SQLite in the iOS host, and retained focused
  cross-runtime policy, rollback, restart, invalid-file, redaction, bounds,
  malformed A-label, and dispatcher coverage.

## [2026-08-27] correction | Align Kotlin formatting across IDE and quality gates

- Set one 150-character Kotlin limit in ktlint, Detekt, and Android Studio.
- Kept expression bodies, call assignments, and `when` expressions on their
  declaration or assignment line when they fit the limit.
- Retained blank lines before terminal returns and aligned multiline chains as
  authored style without adding a custom lint plugin solely for those choices.

## [2026-08-27] correction | Require integer revision storage

- Required the v1 policy revision to use SQLite's physical integer storage
  class instead of relying on column affinity and numeric comparison alone.
- Added one real-SQLite cross-runtime contract proving that a non-integer write
  is rejected and leaves the committed policy unchanged.

## [2026-08-27] correction | Preserve policy storage types and read snapshots

- Required canonical domains to use SQLite's physical text storage class so a
  BLOB cannot be coerced through the generated String accessor.
- Read revision metadata and canonical domains in one standard SQLDelight
  transaction so callers receive one committed logical state.

## [2026-08-27] correction | Bound canonical-domain storage bytes

- Applied the existing 253-character ASCII domain budget to the complete stored
  byte sequence so an embedded NUL cannot hide an oversized suffix.
- Added one real-SQLite cross-runtime contract for rejection and preservation of
  the previously committed policy without runtime or file-level validation.

## [2026-08-27] correction | Preserve corruption during policy replacement

- Validated the previous logical state inside the replacement transaction after
  the revision compare-and-set and before deleting domain rows.
- Kept a corrupt replica intact and returned typed corruption instead of
  silently replacing it, without adding schema attestation or recovery logic.

## [2026-08-27] correction | Bound hosted review and macOS CI repetition

- Limited hosted `@codex review` to one final manual pass per pull request by
  default; another pass now requires an explicit maintainer request.
- Kept hosted P2 and lower findings advisory and moved routine post-review
  bookkeeping to the pull-request conversation instead of another commit.
- Made draft pull requests allocate no runner and added whole-pull-request
  classification so review-ready Markdown-only changes skip macOS while
  substantive changes, `main` pushes, and classification failures retain the
  full quality gate.

## [2026-08-27] implementation | Add exact-domain management

- Added bounded Unicode-to-ASCII exact-domain canonicalization with strict DNS
  and A-label restoration checks and redacted domain value rendering.
- Added one shared screen whose aggregate immutable state combines private
  flows and starts policy reads only while the UI state is consumed.
- Kept persistence directly on the existing atomic policy store without a new
  use case, navigation layer, custom scope, or availability check.

## [2026-08-27] correction | Establish the Material 3 UI foundation

- Kept mutable text input in one composable-owned `rememberTextFieldState`
  instead of duplicating it in aggregate immutable UI state or a ViewModel
  flow.
- Assigned the first reviewed screen to establish one root `PosatoTheme` with
  platform semantic adaptation and Material 3 components only.
- Required Compose Rules through Detekt to reject Material 2 source use while
  leaving shared components and geometry tokens evidence-driven.
- Narrowed the redacted-default-string rule to repository-owned carriers and
  diagnostics because final framework `TextFieldState` exposes live text;
  prohibited logging, diagnosing, persisting, or forwarding that state to the
  ViewModel.

## [2026-08-27] correction | Include SQL in the desktop runtime image

- Reproduced the packaged macOS launch failure at `java/sql/DriverManager`
  despite passing JVM and distribution-build checks.
- Added only the JDK `java.sql` module required by SQLDelight's desktop JDBC
  driver, then verified the corrected runtime image, packaged launch, and
  maintainer interaction flow.
- Confirmed that the preserved PoC carried the same package requirement without
  importing its broader signing or synchronization machinery.

## [2026-08-27] correction | Enforce assignment-line formatting

- Added one repository-owned ktlint rule after repeated authored drift showed a
  real consumer for the accepted right-hand-side layout.
- Required declarations, assignments, named arguments, default values, and
  expression bodies to start their value after `=` when the first line fits.
- Kept comments, over-limit values, and standard-formatted multiline raw
  strings valid and omitted autocorrect or a general formatting framework.

## [2026-08-27] decision | Add tooling-only shared Compose previews

- `user-confirmed`: common Compose previews use a narrow Android KMP library
  target because the Compose preview tooling requires one.
- The target has no Android application, host, identifier, distribution
  artifact, or MVP platform claim; Android product work remains deferred.
- Product screens use deterministic named `PreviewParameterProvider` cases via
  their state-and-callback render surface, with review rather than a brittle
  naming-based static rule enforcing the convention.

## [2026-08-27] correction | Align screen preview ownership

- Kept exactly two preview functions in the product screen file and moved the
  deterministic synthetic state provider into a separate adjacent file.
- Required phone and desktop previews to consume the same complete provider
  sequence rather than maintaining a reduced desktop-only case.

## [2026-08-28] correction | Enforce when-entry arrow placement

- Added a repository-owned ktlint rule for the maintainer-confirmed layout that
  keeps a fitting `when` entry arrow on its final condition line.
- Kept comments and over-limit condition lines valid, omitted autocorrect, and
  disabled the conflicting standard declaration-site trailing-comma rule.

## [2026-08-28] decision | Adopt feature-first shared packages

- `user-confirmed`: organize product code under
  `app.posato.feature.<feature>` and add layers only inside a feature when the
  responsibilities exist.
- Assigned TARGETS domain, data, and UI to `app.posato.feature.targets` and
  assigned shared database and design-system ownership to named
  `app.posato.core` capabilities.
- Retained one `:shared` module and direct ViewModel-to-store injection; package
  organization does not create pass-through use cases or speculative modules.

## [2026-08-28] correction | Reject ambiguous numeric hosts

- Applied WHATWG's number-ending rule to the final canonical domain label so
  alternate IPv4 spellings cannot enter exact-domain policy.
- Reconciled conflict reloads with active edits, clearing an editor whose target
  disappeared while preserving one whose target remains in persisted policy.

## [2026-08-28] decision | Pause automatic hosted CI

- `user-confirmed`: pause automatic GitHub Actions triggers through 2026-09-05
  after the account exhausted its included runner minutes.
- Retained manual workflow dispatch and made a fresh local aggregate quality
  pass the temporary merge gate without weakening review requirements.

## [2026-08-28] decision | Accept Apple MVP synchronization contract

- `user-confirmed`: accepted ADR 0006's bounded format-1 encrypted operation,
  automatic Apple author-registration, validation, and deterministic
  convergence contract.
- Selected platform system providers without importing the PoC format,
  experimental cryptography dependency, portable membership, schedules, or
  batching into the Apple MVP.
- Kept production implementation and cross-target vectors with `SYNC-002` and
  deterministic CloudKit and Keychain bootstrap with `SYNC-003`.

## [2026-08-28] correction | Harden encrypted operation contract

- Encrypted author identity, public key, and sequence; replaced author/sequence
  nonce derivation with a context-bound single-use bundle key; defined
  fail-closed author lifecycle recovery; and capped the format-1 synchronized
  domain projection at 2,048 with deterministic rejection.

## [2026-08-28] correction | Make capacity and expiry order-safe

- Made capacity outcomes recomputable from the complete applicable operation
  set, quarantined conflicting starts deterministically, and made observed
  expiry a terminal local fact bound to the encrypted session identifier,
  preventing delivery order or clock rollback from reviving invalid state.

## [2026-08-28] correction | Make local authoring rollback-safe

- Replaced the persistent Apple signing identity and secure sequence high-water
  with a process-memory authoring incarnation scoped to one local writer open.
- Required exact reconciliation of ambiguous local commits, serialized
  local/remote committed-footprint checks, and atomic HLC exhaustion without
  rejecting later valid remote input.
- Kept invalid wall-clock recovery distinct from terminal format-1 exhaustion
  and added no hardware anchor, online preflight, wire operation, or dependency.

## [2026-08-28] correction | Define local HLC allocation

- Defined one bounded HLC successor, one wall-clock sample per local batch, and
  the exact wall-ahead reset and equal-or-regressed advancement rules.
- Kept remote advancement wall-independent and retained the existing atomic
  batch reservation, terminal exhaustion, wire format, and operation model.

## [2026-08-28] decision | Separate work records from review depth

- `user-confirmed`: choose the lightweight or recorded-task path separately
  from Trivial, Standard, or High-risk review.
- Let changed sources, focused checks, affected authorities, and one concise
  wiki-log entry close lightweight work without a brief or execution record.
- Retained PREVIEW-001 and CI-002 records as history; equivalent future work
  uses the lightweight path while dependency, build-target, and CI risk may
  still require independent completed-change review.

## [2026-08-28] tooling | Add Android Studio Apple run configurations

- Added shared Android Studio configurations for the existing `iosApp` Xcode
  application and `:desktopApp:run` macOS application task. The iOS entry uses
  Android Studio's bundled Shell Script runner and needs no KMP IDE plugin.
- Kept simulator and device selection machine-local and recorded no signing,
  account, device, or personal-path value.

## [2026-08-28] decision | Define one-workspace Apple bootstrap

- `user-confirmed`: accepted one create-only CloudKit anchor, one exact
  synchronizable-Keychain item contract, and automatic convergence for
  concurrent first runs without replacement keys or parallel workspaces.
- Added the dedicated `app.posato.macos.sync` companion so CloudKit, Keychain,
  and the workspace key stay outside the macOS enforcement helper.
- `user-confirmed`: the new App ID, iCloud/CloudKit capability, and association
  with the existing `iCloud.app.posato.sync` container passed manual inspection.
- Kept implementation, entitlements, schema deployment, retry policy, and
  physical Mac-and-iPhone evidence with `SYNC-004` through `SYNC-009`.

## [2026-08-28] correction | Bind Apple bootstrap to its account

- Added one local-only opaque account binding to each candidate and established
  workspace binding, and required it before and after every bootstrap provider
  access.
- Made account mismatch fail closed without treating another private database
  as empty or changing the existing CloudKit and Keychain formats.

## [2026-08-28] correction | Bind ongoing mailbox access to its account

- Reused the established local account binding around every private-CloudKit
  mailbox operation instead of adding another token or provider field.
- Required account mismatch to preserve pending work and the last accepted
  cursor and engine state without accepting fetched or sent results, invalidate
  the affected sync-engine instance, and recreate it only under the original
  binding.

## [2026-08-28] correction | Establish the exact CloudKit zone before bootstrap

- Required a binding-checked fetch, save-if-absent, and read confirmation of the
  fixed `PosatoSyncV1` zone before treating the workspace anchor as absent.
- Reused the existing provider outcomes and account binding without adding a
  zone manager or local zone token; established-workspace zone loss remains
  action-required and preserves local and pending work.

## [2026-08-28] correction | Bind the workspace-key lifecycle to its account

- Reused the candidate or established account binding around every
  synchronizable workspace-key read and deletion, including destructive
  removal, without changing item selectors, bytes, or device-local Keychain.
- Failed account checks expose no key bytes or cleanup success, preserve the
  established state for exact reconciliation under the original account, and
  the wiki index now routes future work through ADR 0007.

## [2026-08-28] implementation | Add semantic application groups

- Added one validated, revisioned application-group name to the local target
  aggregate and migrated the SQLDelight schema from v1 to v2 without shared
  platform application identifiers.
- Extended the shared paused-items screen with truthful device-local selection
  status while retaining app pickers and opaque mappings for TARGETS-003 and
  TARGETS-004.

## [2026-08-29] experiment | Verify authenticated macOS helper IPC

- Fixed the nested helper, daemon, Mach service, launchd policy, protocol bounds,
  durable-state path, and exact mutual signed-peer requirements for MACOS-003.
- A signed physical lifecycle passed authenticated Apply, lease renewal, exact
  restore, controlled helper-loss recovery, Disable, right removal, daemon
  unregistration, and clean idle verification.
- Replaced the infeasible zero-second cross-process authorization timeout with
  a non-shared 30-second transfer bound and immediate one-use destruction.
- Required protocol capabilities, monotonic sequences and elapsed deadlines;
  bound unknown reconciliation to canonical input; and made failed cleanup keep
  ownership and registration fail-closed.
- Bound renewal to the durable owner, kept unavailable-daemon cleanup
  action-required, and made the packaging gate assert the exact helper and
  launchd plist contracts.
- Preflighted durable Apply ownership before authorization so a rejected request
  cannot inherit another operation's cleanup responsibility.
- Made daemon connection ownership require the explicit preflight result so a
  malformed Apply cannot inherit a foreign global phase.

## [2026-08-29] tooling | Add SwiftLint to the macOS quality gate

- Pinned SwiftLint 0.65.1 through its Swift package command plugin, enabled
  strict linting alongside `swift format`, and connected it to the Gradle
  `check` and root `quality` lifecycle.
- Split oversized native files by existing model, transport, coordination, and
  request-processing responsibilities; no lint rules were disabled.

## [2026-08-29] correction | Retain macOS cleanup ownership until Idle

- Kept transient startup, invalidation, and expired-lease cleanup failures on
  the existing daemon timer until durable ownership reaches Idle.
- Retained verified Apply ownership after a post-effect error and made an
  unavailable daemon report recovery required instead of synthetic Idle.

## [2026-08-29] correction | Surface background macOS lease loss

- Required every background renewal to receive an explicit Success and Applied
  acknowledgement from the daemon.
- Made every rejected, malformed, timed-out, or exhausted renewal invalidate
  XPC and terminate the helper nonzero so inherited desktop pipes cannot retain
  stale enforcement state.

## [2026-08-29] correction | Preserve exact macOS Apply ownership

- Kept exact duplicate Apply and exact Apply reconciliation in Applied state by
  validating the existing record through maintenance instead of startup
  restoration.
- Made every unverified non-Idle Apply response conflict before either the
  daemon connection or helper can claim another session's cleanup ownership.

## [2026-08-29] correction | Retire macOS renewal before cleanup

- Made successful Idle Enable and Repair clear helper and daemon-connection
  cleanup ownership alongside Restore, Disable, and Remove.
- Synchronously retired renewal before every direct or reconciled cleanup so an
  in-flight timer cannot run afterward; failed cleanup no longer extends the
  lease while the daemon retries restoration.

## [2026-08-30] correction | Restore on sleep and replace the macOS daemon

- Added native sleep/wake restoration without a watchdog or silent reapply.
- Made Repair restore ownership, await daemon unregistration, and reconcile the
  same request through a fresh helper when immediate same-process registration
  is rejected by Service Management.
- Signed physical checks passed exact sleep/wake restoration, explicit later
  Apply, and a Ready and Idle Repair with a replaced daemon process.

## [2026-08-30] correction | Preserve authorization repair across helper handoff

- Made same-request Repair reconciliation restore the exact Authorization
  Services rule, while Enable reconciliation continues to verify it only.
- A signed physical run replaced a deliberately mismatched rule through a fresh
  helper and daemon, then Remove deleted the right and service.

## [2026-08-30] correction | Stop unsafe Repair and proxy replacement

- Prevented Repair from unregistering its recovery daemon when restoration is
  not explicitly confirmed Idle.
- Made Apply reject existing HTTP, HTTPS, SOCKS, PAC, and autodiscovery proxy
  state before durable ownership or SystemConfiguration mutation.

## [2026-08-30] decision | Converge macOS Repair without daemon churn

- Accepted Ready, authenticated, compatible, Idle, exact-rule state as a
  completed Repair without mandatory daemon replacement.
- Kept registration for absent services and made direct and reconciled Repair
  share one effect-free exact-state path.

## [2026-08-30] correction | Reconcile cleanup after daemon unregistration

- Made same-request Disable and Remove reconciliation temporarily restore
  authenticated daemon access instead of treating an absent service as proof
  of cleanup.

## [2026-08-31] correction | Rotate the macOS renewal connection

- Moved periodic lease renewal to a separate non-owning authenticated XPC
  connection and rotated it before its bounded operation sequence is exhausted.
- Kept the original Apply connection as cleanup owner and preserved fail-closed
  termination for actual renewal failures.

## [2026-08-31] decision | Consolidate the design system in SESSION-001

- Made `SESSION-001` the first explicit checkpoint for comparing repeated
  production UI patterns with `DESIGN.md` and the disposable prototype.
- Kept reusable components, exact tokens, and responsive rules evidence-driven
  within the session slice instead of adding a speculative design-system task.
- Accepted roadmap revision 3 without changing its task count, dependencies,
  waves, or integration groups.

## [2026-08-31] decision | Require approval for quality suppressions

- Made root-cause correction the default and required explicit prior maintainer
  approval for every narrowly justified quality-tool exception.
- Added an aggregate quality check that rejects Kotlin suppression annotations
  outside the exact allowlist of approved pre-existing exceptions.

## [2026-08-31] experiment | Add device-local macOS application mappings

- Added strict signed-bundle selection in the normal-user helper and an
  owner-only local mapping database outside synchronization and diagnostics.
- Kept picker capability and its human-interaction deadline off daemon XPC;
  lifecycle transport remains unchanged.

## [2026-08-31] correction | Retire the AppKit picker helper after selection

- Made the dedicated application-picker helper client one-shot after physical
  testing found that returning to a blocking pipe read left AppKit unresponsive.
- Added bounded shutdown cleanup that cancels an active AppKit panel before its
  helper exits, preventing an orphaned system picker when Posato quits.
- Kept enforcement helper lifecycle and daemon ownership unchanged.

## [2026-08-31] decision | Add a development-packaging correction gate

- Added `MACOS-006` before macOS domain and application enforcement after the
  unchanged Gradle package failed to launch during a physical gate.
- Required strict nested-signature verification and launch without manual
  re-signing while retaining release signing and notarization in `RELEASE-001`.

## [2026-08-31] correction | Remove TARGETS-003 lint suppressions

- Removed every detekt suppression introduced by TARGETS-003 and split mapping
  UI, state conversion, and ViewModel operations along their existing concerns.
- Centralized the unchanged corrupt-mapping failure without weakening its
  validation or exception contract.

## [2026-08-31] correction | Preserve truthful mapping startup states

- Deferred packaged helper discovery until first use so the documented Gradle
  desktop shell starts outside an application bundle.
- Kept mapping load failures distinct from a confirmed empty snapshot and
  rendered only their retryable failure state.

## [2026-08-31] correction | Reject Posato-owned application bundles

- Extended application self-selection rejection to the complete macOS Posato
  identifier namespace, including the signed helper.
- Kept third-party signature validation and atomic batch rejection unchanged.

## [2026-08-31] correction | Align application mapping status and IPC evidence

- Hid device mapping status when neither an application group nor retained
  application choices exist.
- Corrected the TARGETS-003 record: capability negotiation ends at the
  parent/helper pipe, while daemon XPC rejects selection without a handshake.

## [2026-09-01] correction | Make development macOS packages launchable

- Signed and verified the complete arm64 JVM, SQLite, helper, and daemon package
  surface inside-out for credential-free and Apple Development artifacts.
- Kept development entitlements on the application launcher only and packaged
  the unchanged verified bundle without JPackage rewriting nested signatures.

## [2026-09-02] experiment | Verify and harden the encrypted operation core

- Implemented and verified the format-1 codec, deterministic reducer, serialized
  writer, durable SQLDelight replica state, and JCA and CryptoKit provider
  boundary without importing feasibility code wholesale; the JVM, iOS
  Simulator, and physical-iPhone quality matrix passed.
- Fixed writer lifecycle, cancellation, checkpoint-reconciliation, and reopen
  validation defects found by hosted review, and gave sensitive sync carriers
  fixed redacted string representations.
- Bounded native cryptographic output and persisted-state restore, cleared owned
  key and plaintext buffers, made a retired transport key unusable, and kept
  the active writer's key when a rejected open passes the same instance.

## [2026-09-02] correction | Remove dead synchronization code

- Removed four unused SQLDelight queries and moved the projection digest into
  test sources without changing schema, format, or runtime behavior.

## [2026-09-02] tooling | Add the agent verification driver

- Added `posato-control`, a Kotlin CLI with a Swift accessibility bridge and
  an XCUITest driver, so agents can build, launch, drive, inspect, screenshot,
  and reset the macOS and iOS applications on the Simulator and the supported
  iPhone with JSON evidence kept under the ignored build directory.
- Recorded that Compose Desktop exposes controls through macOS accessibility
  without `testTag`, while iOS maps `testTag` to the accessibility identifier.

## [2026-09-02] implementation | Add device-local iOS application mappings

- Added a fresh Family Controls picker boundary, live authorization state,
  bounded app-private token persistence, an aggregate shared mapping count, and
  simulator-safe unavailable behavior without copying feasibility code.
- Verified save, cancel, clear, restart, authorization revocation and recovery,
  and reinstall lifecycle behavior on a development-signed physical iPhone;
  kept the Device Activity App Group migration explicit for its named task.
- Recorded that losing Screen Time access while the picker is open is an access
  change, not a failure: the selection is retained and the action becomes
  `Allow and review applications`. The Screen Time consent alert and the picker
  list stay outside the driver's accessibility tree, so granting access,
  selecting applications, and revoking access remain maintainer steps.

## [2026-09-03] tooling | Add the verify-posato skill

- Added the project-local `verify-posato` skill under `.agents/skills/` with a
  feature map (websites, application group, macOS application mappings) that
  tells an agent how to launch, check, drive, prove, and clean up Posato through
  `posato-control` on the desktop, the Simulator, and the iPhone.
- The websites and application-group recipes were executed end to end on the
  Simulator; the macOS application picker is documented as a manual step
  because its panel belongs to the helper process.
- Added a root `CLAUDE.md` that imports `AGENTS.md`, so Claude Code loads the
  shared agent instructions automatically instead of relying on a manual read.
- The proof runs corrected the iOS driver: `near` now weighs vertical distance
  so a row's own button wins, a `near` target clipped at the screen edge is
  scrolled into view, and clearing a field sends a few extra deletes because
  the first keystrokes can be lost while the keyboard appears.

## [2026-09-03] planning | Retain the iOS mapping hardening follow-up

- Added the `TARGETS-005` roadmap stub after the independent review of
  `TARGETS-004` accepted its blocking findings and deferred four advisory
  items, so the follow-up survives without pre-expanding a brief.
- Recorded the deferred items on the iOS enforcement page: a stale
  authorization request driving a later picker, a refused presentation
  stranding the selection and holding the adapter mutex, a corrupted store
  that no in-app action can clear, and unavailability stated in build terms.

## [2026-09-03] implementation | SYNC-004 one-workspace bootstrap

- Implemented the ADR 0007 ten-step bootstrap protocol with
  deterministic fake ports, a `3.sqm` singleton table, and a
  37-test coordinator contract matrix covering the full evidence
  list.
- Independent completed-change review required two corrections,
  both applied: the established path re-reads its anchor, and
  AC-02 is demonstrated by two coordinators over one shared fake
  provider. `./gradlew quality` passes on JVM and iOS Simulator;
  a verify-posato simulator pass confirmed the app still launches
  and website add/remove works with the new migration.

## [2026-09-03] experiment | Recover iOS mapping stale, refused, and corrupted states

- Closed the four deferred TARGETS-004 hardening items: a per-request choose
  generation, fail-closed picker presentation, in-app clear of a corrupted
  selection store, and product-terms unavailability copy.
- Recorded the maintainer-accepted sentence "Choosing apps is not available in
  this version of Posato" and that corrupted-store clear has no confirmation.

## [2026-09-04] implementation | Close SYNC-005 iOS synchronizable-Keychain adapter

- Implemented the Swift provider with binding preflight and postflight plus an
  account-change observation window, the Kotlin `iosMain` adapter over the
  frozen bootstrap ports, and the iOS target entitlements with the team prefix
  read at runtime from `Info.plist`, so no team value is tracked.
- Proved the full create, exact-read, duplicate, conflict, and
  delete-and-verify-absent cycle on the physical iPhone with a random
  workspace id and teardown cleanup; Simulator, Kotlin, and quality checks
  pass, and the independent review closed with two fixes and one evidenced
  decline.

## [2026-09-04] implementation | SYNC-006 macOS Keychain companion

- Added the nested `app.posato.macos.sync` companion, one-shot pipe protocol,
  entitlement guard, and JVM `BootstrapAccountPort`/`BootstrapKeyPort` adapters.
- Ad-hoc packaging, Swift and JVM tests, and a posato-control desktop launch
  passed. Keychain Sharing is not an App ID capability; the untracked
  development profile is the packaging gate. The companion stamps
  `com.apple.application-identifier`. A synthetic-id create / identical /
  read / delete-and-verify-absent round trip passed and left no item.

## [2026-09-04] implementation | SESSION-001 one bounded manual session

- Shipped the session core on both shells: 5-minute to 24-hour setup with
  review of the resolved end time and effective local items, atomic start,
  confirmed early end, and terminal expiry with the marker committed before
  the session is exposed as ended; shared Paused-items patterns moved into
  `core/designsystem` with no behavior change.
- Independent completed-change review required two corrections, both
  applied with regression tests: start/end failures stay visible with retry
  in review instead of being wiped by the refresh, and `startSession()`
  re-checks the blocking review reasons instead of trusting the button
  state. `./gradlew quality` and 51 session tests pass; verify-posato
  start and early-end re-run green on the Simulator, and the desktop
  re-run gap is documented tooling flakiness in the execution record.

## [2026-09-04] tooling | Wave 3 closeout: verify-posato session shell, roadmap revision 8

- Aligned the `verify-posato` skill, feature map, and canonical fixtures with
  the session shell: launch readiness is the `Paused items` button, every
  Websites or Applications recipe switches destination first, and a new
  `features/sessions.md` documents setup, review, start, early end, expiry,
  and persistence. Documented what the driver does not prove (native
  Keychain, companion, CloudKit paths) and two desktop traps with their
  workarounds: rows below the window are reached through Tab focus
  traversal, and a `type` right after a `tap` on the same field fails.
- Fixtures re-proven on the Simulator and the desktop (add, remove, session
  start, early end) with database read-backs; the desktop database was
  restored afterwards.
- Removed the companion verifier test that depended on a staged package in
  `desktopApp/build`, and added `APPLE-002` (App Store Connect API
  provisioning) and `QUALITY-003` (real desktop `scrollTo`) to the roadmap
  as revision 8.

## [2026-09-04] tooling | QUALITY-004 unattended verification

- The macOS application picker is now driven end to end. `posato-control`
  element commands take `--process <name|pid>`, resolved only to a process
  whose executable lives inside the staged `Posato.app`; the panel is reached
  with `⌘⇧G`, a typed absolute path, and `Return`, and the mapping count went
  0 to 1 to 0 with no human step. Superseded the earlier conclusion that the
  picker cannot be scripted.
- `observed`: the helper presents its panel with `NSOpenPanel.runModal()` and
  never runs an `NSApplication` event loop, so it owns a real window while
  exposing no accessibility server. `snapshot` on it reports
  `PROCESS_NOT_INSPECTABLE` instead of an empty tree, and key events go to the
  session tap after the driver brings that process forward, refusing rather
  than typing blindly when it cannot.
- `doctor` became the provisioning gate: every one-time condition is a named
  check with a state of `ok`, `missing`, or `unknown` and one remedy. An
  unobservable condition (the helper's background approval, Screen Time
  authorization) is `unknown` and never blocks; `error` is reserved for a
  configuration packaging genuinely rejects, so an ad-hoc checkout stays
  `ok: true`. `observed`: `./gradlew quality` restages an ad-hoc package and
  silently removes the picker, which `desktop.staged` now names; the first such
  run after a development-signed stage also fails packaging verification on the
  mixed state and passes on a rerun.
- `observed` (iOS 26.5.2): a captured iOS selection store can be seeded back
  with `devicectl` and survives a reinstall as a count read-back, so the
  picker is not needed on a rerun; the Screen Time consent alert still is, and
  whether the restored tokens still enforce stays `open` for `IOS-001`.
- Task workflow revision 6, maintainer-requested: a new worktree must copy the
  whole ignored `local.properties` from the main checkout, which is the
  canonical copy of every `posato.` key, and run `:posato-control:installDist`
  before it is usable. `git worktree add` carries neither, and a partial copy
  fails deep inside a feature recipe instead of at setup.

## [2026-09-04] implementation | IOS-001 Posato-owned iOS restrictions

- Enforce exact domains and the opaque application selection through one
  named Managed Settings store (`app.posato.session`) with
  validate-before-write, verify, rollback to empty, and idempotent clear;
  the selection store migrates to `group.app.posato.ios.session` with
  copy-verify-delete semantics. Independent plan and completed-change
  reviews passed after brief and code corrections.
- `./gradlew quality` green, Kotlin enforcement tests 4/4, Simulator
  suite 50 passed with 1 expected device-only skip. The physical iPhone
  run cleared the gate the same day: signed build with the ephemeral
  team parameter, 54 device tests passed with 0 skips, and the
  `AC-01`/`AC-02`/`AC-04` manual steps (Safari block, app shield,
  unselected controls, clear restores, revoke-then-clear) all pass.

## [2026-09-05] implementation | SYNC-008 macOS CloudKit boundary

- Added macOS CloudKit operations 5-11 to the nested `app.posato.macos.sync`
  companion (zone, anchor, bundle, bounded change fetch) with binding
  preflight/postflight and JVM `BootstrapCloudPort`/mailbox adapters.
- AC-06 physical round trip passed on one Mac with the untracked development
  profile: zone save and confirm, anchor create plus conflict on identical
  re-create, bundle save plus identical re-save, one-bundle change fetch,
  different-bytes rejection, exact zone delete verified absent.
- Review follow-ons fixed: anchor-request slice copy, dropped zeroing
  theater, `PageCursor` buffer copy, direction-keyed fetch frame cap,
  `uuidTextBytes` constant. Proves the macOS leg only; cross-device exchange
  stays with SYNC-009.

## [2026-09-05] verification | MACOS-004 physical matrix and harness corrections

- The gated JVM harness now drives the installed development package through
  a parent process signed with the maintainer's development identity, and the
  physical matrix passed on macOS 26.5.2 with Safari 26.5.2 and Chrome 152:
  denial and same-tab presentation in Safari regular and Chrome regular and
  Incognito windows, controls reachable, conflict preflight, listener stall,
  helper kill, sleep/wake, reboot, and privacy canary; the Safari Private
  Browsing rows passed after the Screen Time passcode was lifted.
- The rows exposed and the closeout fixed three defects: Safari tabs have no
  AppleScript `id`, a failed post-Apply chain check answered Apply with the
  Restore response, and an Apply reconciled to `Idle` was reported as active.
  The effective-chain check now waits for configd propagation. IP literals
  stay relayed as unselected hosts and `AC-01` was amended to say so.

## [2026-09-05] tooling | Align verify-posato and doctor with the wave-4 merges

- Corrected the one recipe the merges made wrong: the iOS selection store now
  lives in the App Group container `group.app.posato.ios.session` at
  `ApplicationMappings/mappings-v1.json`, so capture and seeding use
  `--domain-type appGroupDataContainer`. The private container is only a
  migration source, adopted while the group file is absent or empty and
  deleted afterwards, so a capture taken from it after any migrated launch
  reads nothing.
- `doctor` observes the three nested components of the staged package
  separately (`desktop.helperBundle`, `desktop.proxyDaemon`,
  `desktop.syncCompanion`). Packaging verified them only at build time, so an
  incomplete stage previously reported `ok: true` and failed later inside a
  recipe; presence is now a named check with one remedy.
- The skill records what the driver must not fake: macOS browser-domain denial
  (`MACOS-004`) and iOS restrictions (`IOS-001`) have no user path until
  `SESSION-002`, their proof is the gated JVM harness and the device XCTest
  run, and `PosatoMacOSHelper` is no longer picker-only. `observed`: a harness
  or companion run leaves the root-owned proxy ownership record and the
  workspace key in the synchronizable Keychain, an iCloud item rather than a
  local one, which `reset -t desktop` does not clear and `doctor` does not
  report.

## [2026-09-05] implementation | APPLE-002 App Store Connect provisioning

- `posato-provisioning` obtains Apple development provisioning for the five
  Posato App IDs through the App Store Connect API, so the portal step that
  `SYNC-006` had to perform by hand no longer blocks an agent. It is JDK-only:
  the ES256 token is signed with `java.security` and requests go through
  `java.net.http`, adding no dependency.
- Three provisioning facts are worth keeping because each one fails silently.
  A Mac's Provisioning UDID is not its Platform UUID, and on Apple silicon the
  two differ in value and length; an iPhone's is `hardwareProperties.udid`,
  not devicectl's `identifier`. App Store Connect's `filter[identifier]` is a
  contains match, so `app.posato.ios` also selects the activity-monitor
  extension and App IDs must be matched exactly on the client. `ES256`
  requires a raw `r||s` signature while the JDK emits DER, and the padding
  difference only shows up in a fraction of signatures.
- A local signing identity is correlated to the account by exact certificate
  bytes before a profile is built around it, because a profile naming a
  certificate this Mac holds no private key for installs and reports success
  while signing nothing.
- Only `GET` is retried. A retried `POST` that had already been applied would
  create a duplicate certificate against Apple's per-team cap, a conflicting
  device, or a second profile claiming a name Apple keeps unique per team.
- "Connected iPhone" has to mean wired. `devicectl` reports a phone paired
  over the local network as connected as well, and its `tunnelState` changed
  between two consecutive listings on the same Mac, so selecting on that would
  register a different set of devices depending on when the command ran.
- The two `doctor` reports are deliberately separate: the verification driver
  asks whether this checkout can build, sign, and drive right now, while this
  one asks whether the Mac can obtain Apple resources and whether the account
  holds them. Their check identifiers do not overlap.

## [2026-09-06] experiment | Move the interaction study to native Compose hosts

- Refined the warm paper and moss visual direction and extracted a reusable
  Compose component library, desktop catalog, and deterministic previews.
- Replaced the maintained HTML target with an isolated mock iPhone and macOS
  prototype using the existing Compose component library. Preserved strict
  flows, configurable items, guided scenarios, independent Free play, and the
  manual clock; added hidden native inspection controls and common regression
  coverage. Recorded [native evidence and limits](sources/mvp-interaction-prototype.md#native-interaction-prototype)
  without changing production design, platform services, or architecture.
- A 50-website native probe exposed excessive scrolling. Following maintainer
  acceptance, added bounded session summaries, read-only details, separate
  website/app lists, and search. Recorded native keyboard, editing, filtering,
  and state-retention evidence without promoting prototype geometry to authority.
- Further maintainer feedback replaced bare custom-time input with hour/minute
  wheels and step arrows, and prioritized inline/batch website entry over search.
  Refined segmented categories, app-chooser priority, metadata spacing, and row
  menus. Following further acceptance, moved main navigation to an iPhone bottom
  bar and Mac sidebar with a readable minimum window width. Kept these
  interactions and their validation in the isolated mock prototype.
- At the maintainer's request, documented current Compose tokens, components,
  layouts, behavior, and controls. Review clarified the authority split: root
  `DESIGN.md` keeps accepted production requirements, while the full
  [prototype reference](../../prototypes/mvp-interaction-flow/DESIGN.md) records
  mock implementation evidence without adopting its geometry in production.
- Preserved the retired HTML and Node suite under the maintainer-approved
  non-release tag `archive/mvp-interaction-flow-html`, independently of a squash
  merge or work-branch deletion; confirmed recovery with a tag-only fetch.
- Integrated the Mac title area with the app background and added an explicit
  20 pt native frame mask, disabled in fullscreen. Kept system window controls
  and verified native resizing, dragging, appearance, and draft retention;
  the AppKit integration remains prototype-only and runtime-specific evidence.
- Follow-up review removed the blocking AWT-to-AppKit dispatch, retaining the
  window through queued configuration. Separated fast prototype verification
  from explicit host builds; native application resources and declared package
  inputs keep JVM model tests independent while tracking native-only changes.

## [2026-09-07] verification | MACOS-005 physical matrix and harness corrections

- The gated JVM harness drove the installed development package through all 8
  rows: launch-during and running-at-activation termination, the paused notice
  after a maintainer-allowed notification prompt, control survival, clear,
  forced helper termination, and parent exit; the privacy canary is absent
  from the evidence.
- The rows exposed and the closeout fixed three defects: `NSWorkspace`
  snapshots never refresh without a run loop (replaced with `libproc` pid
  enumeration plus per-pid hydration), held `NSRunningApplication` snapshots
  go stale so the notice never fired (each poll re-resolves tracked entries
  against a fresh listing, vanished pid counts as terminated), and the
  harness `pkill -f` matched its own launcher command line and SIGKILLed the
  run (the client now kills only the launcher's child via `ProcessHandle`).
  Physical packaging must use the Apple Development identity; the ad-hoc
  fallback fails the client team check.

## [2026-09-07] verification | IOS-002 suspended-expiry Simulator and device runs

- The Device Activity monitor extension, Swift scheduler seam, and Kotlin
  adapter are implemented and verified: 68 Xcode tests pass with no failures,
  8 Kotlin enforcement tests pass, `./gradlew quality` and the three
  credential-free CI builds pass, and plan, completed-change, device-test,
  and hosted P1/P2 reviews are recorded as approved with no open findings.
- The `APPLE-002` profile cleared the physical gate: the signed device build
  passes with portal updates allowed, and two device windows passed on a wired
  iPhone (force-quit clear, foreign store intact, cancel verified,
  session-matched reconciliation expired; clear observed within minutes after
  interval end, never promised). The review's fixes (session attribution,
  absolute one-shot schedule, synchronous extension clear) were proven live in
  the second run. Reboot-inside-interval stays an open observation.

## [2026-09-07] implementation | Adopt the native prototype design in the MVP

- Adopted the accepted native prototype's palette, complete reusable Compose
  components, iPhone bottom navigation, and native Mac sidebar/window into the
  real Session and Paused items screens, retaining existing ViewModels and
  service boundaries. The prototype remains frozen reference evidence.
- Added bounded batch entry, retained drafts, searchable lazy lists, compact
  selection details, duration wheels, and automatic application-group activation.
  DESIGN.md and the maintained verification driver/skill now describe these
  real user paths without implying connected synchronization or enforcement.
- Native keyboard verification corrected double IME subtraction in the root;
  the design topic records why the modal dialog does not share that correction.
  Physical picker and timer checks retain their platform and accessibility limits.

## [2026-09-07] implementation | Add focused design-system component previews

- Added colocated Compose previews for visual component families, using small
  synthetic examples without providers, ViewModels, or live services. Selected
  variants cover dark appearance, larger text, disabled/error states, and reflow.
- Theme, token definitions, and full application scaffolds remain outside the
  standalone preview set. Runtime implementations and prototype sources are unchanged.

## [2026-09-07] maintenance | Run native Swift tests in the local quality gate

- Added simulator-compatible Swift XCTest to the aggregate quality gate with
  a shared Xcode scheme, prebuilt Kotlin framework/resources, isolated temporary
  Simulator ownership, and retained test reports. Device-only cases remain
  separate physical checks rather than implied Simulator coverage.
- Preserved unsigned Debug device and Release Simulator host compilation in
  local quality, including Swift branches excluded from Simulator tests.
- The maintainer's latest decision disables GitHub CI and removes its workflow
  source and required status check, superseding the earlier manual-CI policy.
  Local quality and review remain mandatory; `main` retains PR and administrator
  enforcement without force pushes, deletion, or bypass allowances.
- Refreshed onboarding to describe the real MVP-in-progress applications and
  tests while retaining the unconnected synchronization/enforcement boundary.
- Isolated the macOS CI proxy timeouts to blocking native test orchestration
  starving queued work. Same-runner serialized controls passed without timeout
  changes. Replaced blocking test-task waits with an awaited dedicated-thread
  boundary, retaining assertions, deadlines, and parallel execution. Temporary
  diagnostics were removed, with no product behavior change.

## [2026-09-07] implementation | Exchange mailbox bundles through iOS private CloudKit

- Implemented `SYNC-007`: the six platform-neutral mailbox result types moved
  from `jvmMain` to `commonMain` (the `ByteBuffer` page parser stays in
  `jvmMain`); a Swift CloudKit provider behind the `iosMain` cloud and mailbox
  adapters mirrors the macOS companion error table, explicit record-zone-changes
  paging, and create-only reconciliation behind binding preflight/postflight and
  an account-change window, with cancellable calls and redacted carriers.
- An expired server change token maps to `unknown-outcome` with no recovery
  path on both platforms; that retry story stays an open `SYNC-010` question.
- Proof is 28/28 Swift unit tests, 16/16 JVM and 18/18 iOS contract tests, a
  clean aggregate quality gate, and one controlled physical-iPhone run covering
  zone save and confirm, anchor create with conflict, bundle save with
  identical re-save, change fetch, different-bytes rejection, and verified zone
  deletion, leaving the private database as found.

## [2026-09-07] implementation | SESSION-002 local session enforcement

- Wired session start, early end, and observed expiry to the accepted local
  enforcement on both platforms: commit, apply or clear, report, with a frozen
  effective set shown in the active surface and Retry or Resume on every failed
  or refused path. macOS applies browser denial first and restores it when the
  application configure fails; iOS reads live restriction state and consumes
  the suspended-expiry reconciliation once. `./gradlew quality` and the
  Simulator driver rows pass; the physical Mac and iPhone rows stay pending
  with the maintainer, as does the desktop driver accessibility-tree finding.

## [2026-09-08] implementation | Refuse system-critical applications in the macOS picker

- The picker now refuses the same system-critical set the enforcement helper guards (8 bundle identifiers plus `/System/Library/CoreServices/`), before signature inspection with whole-batch rejection; both sides share one source in the `PosatoMacOSHelper` target, and the stale picker-follow-up comment and wiki sentence are corrected.
- Outcome byte `7` flows into shared rejection `SYSTEM` with the copy "System components such as Finder cannot be added to this group."; existing `SELF`, `INVALID_OR_UNSIGNED`, and iOS-owned `UNSUPPORTED` paths are unchanged.
- Verified by focused Swift (155/155) and JVM suites, aggregate `./gradlew quality` (197 tasks), a driver run proving the Finder refusal row and the Safari control row with restart persistence, and two independent completed-change reviews with no findings.

## [2026-09-08] implementation | SESSION-003 frozen start set persists across relaunch

- The active session now persists its frozen start set (exact domains plus the
  application count, no opaque identifiers) with the session row and shows it
  in the summary and Selected items after a relaunch, while Resume and the
  silent re-converge keep applying the current Paused items; the active copy
  states both halves. Migration `5.sqm` preserves existing rows with a live
  fallback for pre-upgrade sessions. `./gradlew quality`, the session suites,
  and a desktop driver relaunch row pass with an independent review approval.

## [2026-09-08] implementation | SYNC-009 Apple bootstrap composition and consent control

- Both apps compose the accepted bootstrap behind the narrow `AppleBootstrap`
  facade (process-scoped single-flight, background dispatcher,
  established-context read); the desktop companion client resolves lazily and
  degrades to a truthful non-Ready outcome, and the iOS CloudKit backend defers
  container resolution past startup after eager construction trapped the Swift
  test host.
- The Session screen carries one explicit Sync with iCloud control that states
  what it does, runs one attempt per press, and reports only the coordinator
  outcome; `DESIGN.md` names the control and no longer claims synchronization is
  unconnected.
- Verified by `./gradlew quality`, real-graph composition tests on JVM and
  simulator, Swift tests, and the full physical matrix on the maintainer's
  account: Mac-first and iPhone-first joins from an empty account, and a
  simultaneous opt-in with the two presses 0.1 s apart in which the loser held
  `waiting-for-workspace-key`, kept a candidate without establishing anything,
  then adopted the winner's workspace on the next press while the winner kept
  its established status. The maintainer confirmed exactly one zone in the
  CloudKit Console.
- Three limits are recorded rather than claimed: a from-empty rerun needs the
  maintainer to delete the zone by hand until `SYNC-010` adds removal; the
  count of surviving synchronizable Keychain accounts is invisible to both the
  `security` command line and the driver; and no user path reads the workspace
  key at all in this task, since the linked status is a local-state read and a
  press on an established workspace stops at the anchor. The losing candidate's
  cleanup and the winner's key readability therefore stay covered by tests
  instead of physical observation.

## [2026-09-08] result | QUALITY-005 desktop accessibility diagnosis and unattended fixture proof

- The `SESSION-002` empty desktop accessibility tree does not reproduce on the current application in either staging mode; both runs expose a full tree from the first readiness wait.
- The driver reports a tree with no addressable window as named failure `DESKTOP_WINDOW_UNAVAILABLE` (exit 4) instead of an empty success; `waitFor` polling tolerates a transient empty tree and reports the named failure at the deadline.
- The unattended `session-start-action-required-desktop.json` fixture passes end to end; confirmed prompts land in the attended active-claim path instead (distinguished by `authd` evidence), and the fixture's nothing-restricted step matches by `textContains` against the accepted `SESSION-003` copy.

## [2026-09-08] implementation | Established Apple mailbox exchange

Recorded SYNC-010 process ownership, writer-owned publication confirmation,
transactional cursor progress, token-expiry restart, and anchor-gated removal.
Updated the current design and physical verification recipe, retained the
accepted pre-link and exact-refetch limits, and restored the missing SYNC-009
bootstrap observation. A physical iPhone probe exposed and fixed an empty-cursor
NSData conversion failure before native fetch; its adapter regression and
cross-device exchange pass. Signed physical tests also cover offline retry,
iPhone sign-out recovery, removal and foreign-anchor protection in both
directions, and concurrent consent with losing-device key adoption. The
maintainer accepted iPhone sign-out evidence and waived sign-out on the working
Mac; that coverage limit remains explicit in the brief and execution record.
Review corrections make local saves independent of the network flight through
an ordered, workspace-bound handoff and on-demand writer opening. Tests cover
cancellation, failed authoring, and exclusion of old workspace changes; signed
Mac/iPhone edit, relaunch, cleanup and repeated exchange also pass. The volatile
handoff before outbox authoring remains an explicit D1 limit.

## [2026-09-09] implementation | First-install flow and accepted onboarding UI

The six-step first-install flow uses a local completion row and migration seed
for existing product data. The maintainer accepted the reviewed UI: compact
progress, prototype-inspired welcome, icon-led privacy points, contextual
permission copy, responsive actions, and service-state-aware continuation.
DESIGN.md records the accepted presentation; service, persistence, and
cross-device promise boundaries remain unchanged. Native verification covers
Simulator full/skip paths, Mac setup, and the original physical iPhone consent
path. The Mac approval-required branch retains unit-only evidence on hardware
where the helper is already approved.
Review also identified the missing post-onboarding Mac helper-setup entry point;
the brand topic records it as open, and UI copy no longer promises that route.

## [2026-09-09] implementation | Session This Mac helper-setup route

The Session screen gains a macOS-only This Mac section below Sync with iCloud
that closes the deferred Mac setup route from the PR #44 review: Check Mac
setup reads the helper state only on an explicit press, then the section names
the real state with one action (Enable on this Mac, Open System Settings plus
Check again, or the enabled notice) and keeps a quiet Check again for every
known state. One helper readiness holder is shared by the first-install
permission step and Session, a never-registered service maps to a distinct
not-enabled readiness, and both enable and status reads verify the helper
signature before touching the client. A lost helper connection cannot be
rechecked in-process, so the unavailable notice says to quit and reopen
Posato. Nothing reads the helper at launch, foreground, or navigation; the
first-install pgrep evidence keeps holding. Secondary setup actions preserve
the main Session action. Collapsed iCloud and This Mac rows keep controls out
of the overview until requested, and the Mac host forwards progress and
repeated results to AppKit accessibility announcements.

## [2026-09-10] implementation | Bounded second-install workspace joining

Implemented ONBOARDING-002 with process-local, consent-bound manual and
foreground continuation, truthful waiting actions, and existing local setup
routes. Both physical device orders joined successfully and retained local
application selections; key waiting was not physically observed. ADR 0007 and
DESIGN.md record the accepted behavior; the execution record separates unit
coverage, physical results, and remaining evidence limits.

## [2026-09-10] task | SYNC-011 policy convergence (single PR entry, updated in place)

Shared write gate per the brief (`LocalTargetPolicyStore.withWriteGate`, one
`Mutex` in the SQL store, decorator saves and reconciler applies); latent
outcome receiver fixed (`SyncProjection`); three Detekt `TooManyFunctions`
findings resolved without suppressions. `D3` change signal: defaulted empty
on the interface, emitted only by reconciler applies, forwarded by the
decorator, silent re-reads in both view models. `D9` onboarding counts from
the real policy with receipt-keyed focus. Two-harness convergence fixed:
shared deterministic crypto minted colliding identifiers with divergent
contents, correctly reported as `REPLAY_CONFLICT`; fixtures now use
independent streams (`streamSeed`), no product change. `D4` base lag fixed
by re-reading the projection after the group-name republish. `./gradlew
quality` green (501 JVM tests, migration verification, `iosSwiftTest`);
five simulator fixtures green; verify-posato recipes assert convergence;
threat-model rows `A-04`/`T-03` extended. Details in the SYNC-011 execution
record.

## [2026-09-11] task | SYNC-014 removal hardening

Device-local tombstone of removed workspace identifiers refuses re-adoption
on the device that performed **Remove workspace**, at the fresh-attempt and
losing-candidate choke points, with join continuation as defense in depth.
Retryable uses the existing unlinked copy. ADR 0007 records the dated
amendment; the threat model adds `SYNC-014` to `A-04`, `T-04`, and `T-14`
and the fresh-install residual; the sync recipe states the settle rule and
ghost recovery. A fresh install without a tombstone can still join a ghost
during the provider purge window. Physical AC-04: the both-removed run
converged; the peer-still-linked run established a fresh identifier and then
lost it to the provider purge, a variant the tombstone does not cover,
recorded as an accepted limit with the settle rule and an open fix decision.
iOS `scrollTo` screen-swipes on compact Session and reports reached only
when the element's centre is on screen; the Simulator fixtures were rerun.

## [2026-09-11] task | MACOS-007 helper setup recovery

Diagnosed a registered, allowed daemon that launchd cannot resolve, plus a
post-timeout Check again that issued Status into a pending unknown request.
Setup retry now reconciles that original request until a conclusive answer
releases it; only an XPC endpoint that never accepted a Status or Enable
becomes RecoveryRequired, while a deadline that expires after dispatch stays
unknown. In-app copy does not tell
the person to unregister from Login Items without Idle cleanup. Onboarding
shows progress and keeps Not now usable on Mac. After leftover copies were
removed and Background Items reset, `SMAppService.notFound` no longer maps to
the unavailable Check-again-only dead end; Check offers Enable. Physical
Ready/Idle on the current development package survived relaunch; HTTP(S)
proxy stayed off. A registration attempt that fails and leaves the service
unregistered reports that setup could not be completed, each unresolved state
carries its own collapsed summary, a repeated unresolved result offers a Mac
restart, and a non-ready helper is named once above the session action.
Details in the MACOS-007 execution record and
[macOS enforcement](topics/macos-enforcement.md).

## [2026-09-11] task | SYNC-015 record-based removal without zone deletion

`user-confirmed` D1-D5 implemented on `feature/sync-015-record-removal`:
removal deletes bundle records before the anchor through the looped changes
traversal and keeps the zone, which the app never deletes; anchor-missing
peers clear only their own key and local state; foreign-context bundles skip
as progress; the fresh-attempt sweep re-reads the anchor and adopts on race.
Scripted proof green (`jvmTest` incl. `commonTest`, `iosTest` adapters, both
Swift suites, `./gradlew quality`); existing removal, different-anchor, and
tombstone cases unchanged. ADR 0007 amended, T-14 records the closed
purge-window and late-publish residuals, the recipe carries the AC-04 matrix.
Physical gate passed 2026-09-12 in both shapes and directions (S1/S2/R1/R2
with 11–14 minute settles; peer removals never deleted live records), so the
settle rule is retired. Brief: `docs/tasks/specifications/sync-015-record-removal.md`.

## [2026-09-13] correction | Session convergence and retained expiry handoff

Connected bounded session intent to local enforcement and host-owned time
reevaluation. PR #51 corrections retain terminal facts across replacement and
native late writes, and reconcile effects by current identity after waits.
Confirmed cleanup cannot hide a subsequently adopted active session.
The [session integration synthesis](topics/cross-device-synchronization.md#session-integration-and-recoverable-terminal-facts-sync-012)
and [execution record](../tasks/executions/sync-012-session-convergence.md)
separate deterministic tests from the passed attended browser enforcement
matrix, including background expiry and offline/reconnect, with revision and
platform limits explicit.

## [2026-09-13] proposal | Post-MVP usability and feature ideas

Recorded the maintainer's request to plan clearer `www` website coverage,
fewer repeated macOS session-start authorization prompts, continuous website
entry with an accurate count in onboarding, discoverable website and app
editing from the Session screen including its search field that reads as entry,
and better arranged macOS onboarding actions after the MVP in
[the decision queue](topics/mvp-open-questions.md#post-mvp-session-usability-proposals).
Solutions remain open; existing exact-host and one-use Apply authorization
contracts remain unchanged.
The [feature idea queue](topics/mvp-open-questions.md#post-mvp-feature-ideas-for-discovery)
also retains recurring schedules, family controls, ad blocking, a comparison
with other focus tools, YouTube distraction reduction, local session-start/end
notifications on iOS and macOS, a macOS menu bar presence that keeps sessions
working without the main window, Intel Mac support starting with a 2019
MacBook Air, and in-app macOS updates for later discovery, without committing
to scope, feasibility, or delivery.

## [2026-09-14] task | MVP-001 acceptance run and iOS removal resume

Ran the attended Mac-and-iPhone acceptance from empty. iPhone workspace
removal failed repeatably on a populated zone because the iOS adapter did not
resume the bounded native pass; correction `105ddda` adds the macOS-style
resume loop with red/green tests and passed physically. On that revision
first and second install, policy convergence with local selections, both
session directions with real blocking, relaunch, early end, background expiry,
a missed offline session and cleanup passed. The maintainer accepted the
unobserved key wait. Recipes now name the camel-case
`textContains` scenario key, the compact iPhone iCloud sequence, the helper
left by Enable, and the joining website step; `first-install.json` uses the
key its driver reads. See the
[execution record](../tasks/executions/mvp-001-end-to-end-acceptance.md) and
[synchronization topic](topics/cross-device-synchronization.md#mvp-acceptance-run-mvp-001).

## [2026-09-14] task | RELEASE-001 first-release readiness audit

Audited the repository for a public open-source release with Developer ID
macOS and App Store iOS builds. History, hosted content, licensing, a clean
checkout, and the residual-risk disclosures pass; the verdict is blocked on
distribution signing, Release iOS enforcement, production CloudKit, store
assets, privacy publication, the platform matrix, and history cleanup. Added
`LICENSE`, `NOTICE`, third-party notices, privacy, security, and contributing
documents, rewrote the README, and added roadmap revision 15 with owners for
every blocker. See the
[execution record](../tasks/executions/release-001-first-release-readiness.md)
and [first-release readiness topic](topics/first-release-readiness.md).

## [2026-09-14] task | DESIGN-002 application identity and information screens

The maintainer selected Forest and accepted the App Store listing and three
synthetic real-app screenshots. About Posato now shows the installed version
and opens the bundled license documents; third-party notices render Markdown
with a responsive table. Recorded the accepted entry points, sidebar alignment,
and flat button states in DESIGN. Icon exports are ready for the platform
wiring tasks; installed icon appearance remains their verification dependency.
See the [execution record](../tasks/executions/design-002-icons-store-assets.md)
and [brand and design topic](topics/brand-and-design-baseline.md).

## [2026-09-14] proposal | Pause page design and posato.app site rows

Roadmap revision 17 adds `DESIGN-003`, which styles the still unstyled macOS
pause page within the ADR 0005 fixed-presentation limits, and `WEB-001`, a
simple `posato.app` site with a product page, the privacy policy, and support
routes for the App Store listing. Hosting the privacy policy and its contact
moves from `PRIVACY-001` to `WEB-001`; `RELEASE-002` depends on both new rows.
See the [roadmap](../tasks/mvp-roadmap.md) and
[first-release readiness topic](topics/first-release-readiness.md).

## [2026-09-15] task | IOS-003 App Store release build on TestFlight

Release iOS builds now carry Family Controls and the Debug entitlement set,
read the shared `Version.xcconfig`, select the Forest icon, and declare exempt
encryption. Family Controls distribution was assigned account-wide but had to
be enabled per App ID; App Store Connect required the renewed Paid Apps
Agreement before the record. The maintainer kept iPad with all orientations.
Build 1.0.0 (1) passed validation and processing, and the TestFlight build
blocked a website and an application on one iPhone and cleared them after
early end and expiry. See the
[execution record](../tasks/executions/ios-003-app-store-release.md),
[iOS enforcement topic](topics/ios-enforcement.md#distribution-build-ios-003),
and [first-release readiness topic](topics/first-release-readiness.md).

## [2026-09-15] implementation | Developer ID macOS release and removal row

`MACOS-008` adds a manual release path for macOS. It stages, signs with
Developer ID and a secure timestamp, verifies, notarizes, and staples both the
application and the DMG, using the shared `Version.xcconfig` marketing version,
the Temurin 21 runtime, and the Forest icon.

Physical acceptance on notarized candidates covered a quarantined install,
helper setup, website and application blocking, and an update by quit, replace,
and open. It also found two onboarding defects, both fixed in the same pull
request: Check again did not install a missing Apply right after background
approval, and Open System Settings opened the browser. ADR 0004 now records the
manual-download update path.

Roadmap revision 18 adds `MACOS-009` for supported in-app removal, because
nothing in the application calls the helper's Disable or Remove operations.
See the [execution record](../tasks/executions/macos-008-developer-id-distribution.md),
[macOS enforcement topic](topics/macos-enforcement.md), and
[roadmap](../tasks/mvp-roadmap.md).

## [2026-09-15] design | Apply Posato identity to the local pause page

The macOS fixed pause page uses the application mark, light/dark semantic
palette, and reflowing system typography while keeping its target-free,
self-contained content boundary. The design topic records the local rendering
evidence and the completed attended Safari/Chrome HTTP/HTTPS gate, with the
maintainer accepting dark-only Safari verification; DESIGN.md records layout
and copy.

## [2026-09-16] implementation | In-app removal of the macOS background helper

`MACOS-009` adds Remove from this Mac to the expanded This Mac row. It confirms
destructively, is refused while a session is active, and maps every helper reply
to a truthful next action, so a failure that reached the daemon offers Remove
again rather than a Check again that would reinstall the right. Removal needs no
administrator prompt.

Attended acceptance on a notarized package verified the absent right, the
unregistered daemon, restored proxy settings, background item records before and
after, and a reinstall that enabled and blocked a website again. Those records
keep the `allowed` bit after unregistering and disappear only when the bundle is
deleted, so the acceptance criterion now reads no enabled item after removal and
no item at all after deletion. See the
[execution record](../tasks/executions/macos-009-in-app-removal.md) and
[macOS enforcement topic](topics/macos-enforcement.md).

## [2026-09-16] task | SYNC-017 CloudKit Production schema and release verification

The production CloudKit schema is deployed and verified. `cktool` exports
showed that the development container held exactly the two record types the
code writes, but with just-in-time `QUERYABLE SORTABLE` indexes on every field;
an index-free import without a reset removed them, and a development round
proved that the Mac's real writes do not add fields or indexes back; the iOS
writers use the same record types and fields, established by code reading. The
Console preview matched the exported schema byte for byte, and the deployed
production schema equals both it and the development export.

A Developer ID Mac package and a TestFlight iPhone then linked in production on
one Apple Account. Websites converged in both directions, a session started on
the iPhone ended early from the Mac, and the pair removed and re-linked. A
Mac-authored domain appearing on the iPhone proves the synchronizable Keychain
workspace key is readable across the two signing environments, which was a
source claim before.

Storage is negligible: about 350 bytes per edit or session record against the
65,536-byte cap, and about 2.3 MB for a year of heavy use. Deletions cost a
record like additions because format 1 has no compaction. A full iCloud account
reports a generic retryable status while local saves stay committed; the
maintainer accepted disclosure only. Removal duration at scale stays unmeasured
by hand and keeps its existing automated coverage.
See the [execution record](../tasks/executions/sync-017-cloudkit-production.md),
[synchronization topic](topics/cross-device-synchronization.md), and
[ADR 0007](../decisions/0007-apple-workspace-bootstrap-and-native-sync-boundary.md).

## [2026-09-16] implementation | Showcase README with reproducible demo media

The root README leads with the identity, a one-sentence mechanism statement,
a 24-second demo GIF, and a link to the 47-second walkthrough attachment, then
routes to build steps, illustrated user steps, a limits summary, privacy, and
documentation. Media come from the real apps with synthetic choices and are
rendered by a pinned Remotion project under `video/`, whose README records
provenance and size budgets. The full limits, availability table, and supported
platforms moved verbatim to `docs/product/limits-and-platforms.md`, which also
records that Intel Macs, Android, Linux desktop, and Windows desktop are
planned for later releases without dates; `mvp-scope.md` names the same
platforms. See the
[execution record](../tasks/executions/docs-001-showcase-readme.md).

## [2026-09-16] implementation | posato.app site with the in-effect privacy policy

The privacy policy is in effect from 2026-09-16 and published at
`https://posato.app/privacy/`, rendered from `PRIVACY.md` at build time. An
Astro site in `website/` also serves a product page with real captures in CSS
device frames, a limits page built from the Limits section of
`docs/product/limits-and-platforms.md`, a support page with `support@` and
`privacy@posato.app`, and a 404 page, with no scripts, cookies, analytics, or
third-party assets. Cloudflare Pages builds it from GitHub only when those
sources change; `www` redirects to the apex. Pages Git integration requires
the legacy Cloudflare Pages GitHub app, installed from the Cloudflare
dashboard. See the [execution record](../tasks/executions/web-001-posato-site.md).

## [2026-09-16] implementation | iOS privacy manifests and App Store label

`PRIVACY-001` adds privacy manifests to the iOS app and its `ActivityMonitor`
extension, with tracking off and no collected data. A scan of the Release
binaries found only Skiko's `stat` and `fstat` in the app, declared with
`0A2A.1` as the maintainer chose from JetBrains' guidance, and no listed API in
the extension. The macOS bundles get no manifest. The maintainer accepted the
"Data Not Collected" label and published it with the policy URL
`https://posato.app/privacy/`. TestFlight build 1.0.0 (2) with both manifests
processed with no errors or warnings. See the
[execution record](../tasks/executions/privacy-001-manifests-label.md) and
[first-release readiness topic](topics/first-release-readiness.md).

## [2026-09-16] implementation | Showcase media rebuilt with a cursor, device frames, and a site hero video

- `DOCS-002` (roadmap revision 19) replaces the DOCS-001 demo: a data-first
  Remotion storyboard with a tested no-dead-pause rule, a synthetic cursor and
  tap ring naming every action, Mac and iPhone bezels matching posato.app,
  composed side-by-side README stills, a 22-second seamless GIF at 12 fps
  under 10 MiB, and a 42-second walkthrough for the attachment hand-off.
- posato.app's hero plays the same demo as a silent looping MP4 (1.3 MB) in a
  plain outlined panel; phones skip the download through `<source media>`, and
  Lighthouse stays at 100 in every category before and after.
- Captures were driven through posato-control at `6850481`; the macOS
  application picker is keyboard-drivable on a development-signed stage, a
  driver tap does not keep the Posato window key (activate it before a
  screenshot), and a fresh iPhone install needs the first-install skip
  scenario plus the maintainer's Screen Time consent.
- Record: `docs/tasks/executions/docs-002-showcase-media.md`.

## [2026-09-17] release | Posato 1.0 release candidates and ready verdict

- `RELEASE-002` gives the ready verdict for `84d0c47`, Developer ID DMG 1.0.0
  (7), and TestFlight 1.0.0 (3); the maintainer skipped a repeated device
  matrix, so macOS 15 and iOS 18 stay unverified.
- Exposure cleanup: review-bot comments with task links deleted and reposted,
  three pull-request body revisions deleted by the maintainer, stale branches,
  the prototype archive tag, and Actions artifacts and runs removed, and a
  trailer-only history rewrite that moved `main` from `65443bd` to `84d0c47`.
  `git filter-repo` strips GitHub merge-commit signatures, so a plumbing rewrite
  kept earlier commits byte-identical; old commits stay reachable through
  pull-request refs.
- The README, availability page, security policy, and posato.app now point to
  GitHub Releases, with a download badge, a repository link, and GitHub support
  and security routes.
- Record: `docs/tasks/executions/release-002-release-candidate.md`; topic:
  `docs/wiki/topics/first-release-readiness.md`.

## [2026-09-18] plan | Release roadmap after 1.0.0

- `docs/tasks/release-roadmap.md` plans three releases from the wiki idea
  queue and the limits carried out of the release records: 1.1 everyday use
  and a macOS update path, 1.2 a menu bar presence with fewer authorization
  prompts and local notifications, 1.3 an Intel decision and a schedule
  decision. Sixteen backlog rows keep the remaining ideas and deferred
  questions without a release.
- The document sets the intake rule: an idea becomes a wiki bullet and a
  backlog row; only the maintainer assigns rows to a release at a planning
  checkpoint, and a release's composition freezes when its first row starts.
- `AGENTS.md`, the task workflow authority table, and the wiki index route to
  the new roadmap; the MVP roadmap stays as history. Accepted by the
  maintainer on 2026-09-18.

## [2026-09-18] process | Public GitHub Projects mirror of the release roadmap

- The maintainer chose a public GitHub project, "Posato roadmap", as an
  easily reachable mirror of `docs/tasks/release-roadmap.md`, with one draft
  item per row and fields that mirror the tables; issues stay reserved for
  reports from people who use Posato. The document remains the source of
  truth and now states the mirror rule; `AGENTS.md` tells agents to update
  the mirror in the same step as any row change.

## [2026-09-18] decision | www is a matching rule, one stored row

- `TARGETS-006` treats `www.<host>` and `<host>` as one paused website
  through the matching rule on both platforms. One stored exact-domain row
  is what the person typed. Broader subdomain coverage remains open.
- ADR 0005 is clarified in PR #72. Roadmap revision 2 restates the row.

## [2026-09-21] outcome | Session editing routes and a distinct list filter

- `SESSION-004` adds direct website and app editing routes from Session while keeping the two accepted destinations. The selected-items website field identifies itself as a list-only filter. An unfinished website edit remains recoverable when the add route opens the browser.
- The active summary reads the persisted start set independently of platform enforcement state; later policy edits appear after the session ends.

## [2026-09-22] decision | Sparkle update direction and delivery gates

- `MACOS-010` records the maintainer's selected Sparkle path in ADR 0008:
  opt-in daily checks, explicit installation after the session ends, signed
  feed and DMG assets on GitHub Releases, and local Keychain signing custody.
- The decision stages the native-boundary, lifecycle, privacy, and availability
  amendments. `MACOS-011` must first prove safe admission, cancellation, and
  crash/relaunch recovery; an aborted Sparkle cycle does not prove its installer
  has stopped. The current product retains the manual update path.

## [2026-09-22] outcome | iPad names itself and gains a landscape sidebar

- `IOS-004` derives device nouns from the platform idiom and places iPad
  navigation in the sidebar in landscape only; iPhone and Mac are unchanged.
  `DESIGN.md` records the rule, and `posato-control` gains `orient` for
  four-orientation checks without synthesized desktop input.
- Moving a focused Compose text field to another parent on rotation hid the
  iOS keyboard and left a stale inset; the scaffold keeps the content's parent
  stable.

## [2026-09-23] outcome | Continuous onboarding website entry

- `ONBOARDING-003` keeps the first-website field focused after each
  submission and states the saved total separately from the last
  submission's feedback. Expanded onboarding pages scroll content above their
  actions, which share one wrapping row in primary, secondary, quiet order.
- The desktop accessibility bridge does not report text-field focus; Mac
  focus evidence is visual, while the iOS snapshot reports it directly.

## [2026-09-23] outcome | macOS updater Stage 1 safety proof

- `MACOS-011` Stage 1 proved the ADR 0008 maintenance gate on notarized
  Sparkle candidates. Enforcement stayed closed through every replacement,
  cancel, crash, and second instance, and reopened only on exact installer,
  bundle, and service evidence. Consent, scheduling, and the release feed
  remain Stage 2.

## [2026-09-24] release | Posato 1.0.0 live on the App Store

- App Review approved 1.0.0 (3) after a Resolution Center reply to an automated
  Screen Time entitlement rejection; the maintainer released it through the
  App Store Connect API, and the App Store badge on posato.app and in the
  README now links to the listing.
- Record: `docs/tasks/executions/release-002-release-candidate.md`; topic:
  `docs/wiki/topics/first-release-readiness.md`.

## [2026-09-24] decision | Backlog refinement: verification, pause page, Polish, navigation, sharing

- Idea 10 and backlog row `QUALITY-010` record the maintainer's goal: an agent
  verifies every task without human help. The targets are Tart macOS VMs and
  a dedicated test iPhone, both on a dedicated test Apple Account, and the
  go/no-go measurements come first. `QUALITY-010` absorbs `QUALITY-006`.
- Idea 11 and discovery row `PAUSE-001` explore offering a useful local
  activity on the pause page instead of an empty page, within the privacy
  boundary and the iOS shield limits.
- Idea 12 and row `I18N-001` plan Polish as the first additional language.
  It follows the system language and covers both applications, the store
  listing, and the website. The agent drafts the copy under a narrow
  `AGENTS.md` exception, and the maintainer approves it.
- Idea 13 and row `NAV-001` move screen stacks to Navigation 3 with system
  back gestures, as the `IOS-004` decision required.
- Preliminary ideas 14 and 15, with discovery rows `TARGETS-007` and
  `TARGETS-008`, explore file export and import of the saved lists and quick
  sharing with a device on a different Apple Account.

## [2026-09-24] experiment | Unattended verification on Tart VMs and a test iPhone

- `QUALITY-010` measured and automated verification with nobody present:
  macOS in Tart VMs answered over Virtualization's VNC server, iOS on a test
  iPhone through XCUITest and SpringBoard, both on a test Apple Account.
- The core flow and observed blocking and release ran unattended on both
  targets; `AGENTS.md` now makes this the mandatory verification path and
  forbids running the desktop app on the maintainer's Mac.
- Updated [unattended verification](topics/unattended-verification.md) and
  [macOS enforcement](topics/macos-enforcement.md).

## [2026-09-25] decision | SYNC-020 backlog row for session publication

- Added `SYNC-020` (roadmap revision 5): reproduce, then publish a session
  start or early end reliably from the device that made it. Origin: the
  `QUALITY-010` observation recorded in
  [unattended verification](topics/unattended-verification.md).

## [2026-09-25] decision | Backlog ideas 16 and 17

- Added idea 16, a standalone macOS and iOS verification tool from the
  reusable core of `posato-control`, as backlog row `QUALITY-011`, and idea
  17, silencing notifications without blocking the application, as backlog
  row `FILTER-003` (roadmap revision 6). Both are preliminary discovery rows;
  see [open questions](topics/mvp-open-questions.md#post-mvp-feature-ideas-for-discovery).

## [2026-09-25] decision | Layered direction for the pause-page idea

- Idea 11 and `PAUSE-001` (roadmap revision 7) now record the direction:
  useful with no setup, cards as an optional layer from one open deck
  format, and several ways to supply them, from an in-app editor to a
  learning agent's watched folder. See
  [open questions](topics/mvp-open-questions.md#post-mvp-feature-ideas-for-discovery).

## [2026-09-25] experiment | MACOS-011 Stage 2: consent, request privacy, and the update matrix

- Delivered Sparkle consent and settings, fixed update request headers with no
  cookies, and a signed, validated release feed. Completed the ADR 0008 matrix
  on notarized candidates in Tart clones (Stage 1 ran on a physical Mac),
  including a real-GitHub measurement and a final A-to-B that preserved user
  state.
- Applied the ADR 0003 and ADR 0004 amendments and updated ADR 0008 and the
  threat model. Updated [macOS enforcement](topics/macos-enforcement.md).

## [2026-09-25] experiment | QUALITY-007: macOS 15 platform check

- Prepared a macOS 15.6.1 golden VM unattended and ran a pre-release 1.1
  build's core flow on it, including sync with a macOS 26 Mac; iOS 18 rests
  on the maintainer's check of 1.0.0. Updated
  [unattended verification](topics/unattended-verification.md) and the
  availability page.

## [2026-09-25] release | RELEASE-003: Posato 1.1.0 published

- Published tag `v1.1.0` with the notarized DMG (build 26), the signed stable
  `appcast.xml`, and checksums; the public feed and DMG match the verified
  candidates, and an installed 1.1.0 reports that it is up to date. The iPhone
  build 1.1.0 (4) is in App Review with automatic release.
- Found an iPhone relaunch defect present since 1.0 (`IOS-006`, release 1.2).
  Updated [iOS enforcement](topics/ios-enforcement.md),
  [macOS enforcement](topics/macos-enforcement.md), and ADR 0008.

## [2026-09-25] tooling | Retro fixes after RELEASE-003

- `posato-control`: `vm create` reports the guest's iCloud Keychain state and
  `vm icloud --resume` repairs a paused one; `vm destroy` refuses a guest still
  linked to an iCloud workspace; `vm text` and `vm wait-text` read dialogs
  without screenshots; fixtures for repeated iPhone relaunches (the `IOS-006`
  regression check) and for starting a session with saved items.
- `posato-provisioning store` drives the App Store release; the iOS archive and
  upload steps and the store screenshot recipe are documented.
- The release feed floors its build number at the published stable feed, and
  the website build collapses whitespace as HTML does, keeping the space
  before a link on its own source line.
  Updated [unattended verification](topics/unattended-verification.md).

## [2026-09-26] implementation | IOS-006: iPhone session kept across a relaunch

- `observed` on the test iPhone: restarting Device Activity monitoring inside a
  running window delivers an interval end within seconds, which the extension
  took as expiry. A relaunch now adopts a session whose expiry is still
  scheduled, and the extension ignores a callback clearly before the pending
  interval end (pending record version 2 with the end).
- Relaunches no longer apply Paused-items edits made during a session
  (`user-confirmed`). Updated [iOS enforcement](topics/ios-enforcement.md) and
  [cross-device synchronization](topics/cross-device-synchronization.md).

## [2026-09-26] decision | Menu bar presence for Posato for Mac (MACOS-012)

- The maintainer accepted [ADR 0009](../decisions/0009-macos-menu-bar-presence.md):
  - a resident Compose Desktop process with a native status item;
  - Quit during a session warns;
  - opt-in launch at login;
  - exchanges on menu open and every 30 minutes;
  - a Dock icon only while the window is open.

  Future schedules add constraints for `SCHEDULE-001` but change no choice.
- Measured in Tart clones, and found that Compose `Tray` fails accessibility.
  Updated [macOS enforcement](topics/macos-enforcement.md), idea 7, and the
  new idea 18 in [MVP open questions](topics/mvp-open-questions.md): a
  transient helper CPU spike, now backlog row `MACOS-021` (roadmap revision
  9).

## [2026-09-26] quality | Prefer E2E proof and prune redundant tests

- Adopted the maintainer's E2E-first testing policy, repeatable run artifacts,
  and failure-first isolated tests in AGENTS.md and the quality contract.
- Audited test bodies in parallel and removed 30 redundant or non-production
  assertions with their unused support. Retained independent failure-path
  contracts that current E2E cannot expose. Updated
  [unattended verification](topics/unattended-verification.md).

## [2026-09-26] implementation | Posato for Mac stays in the menu bar (MACOS-013)

- Delivered [ADR 0009](../decisions/0009-macos-menu-bar-presence.md):
  - a resident process with a native status item and menu;
  - window hiding and Cmd-W, with the Dock icon shown only while the window
    is open;
  - Quit confirmation and a first-close notice that claim blocking only when
    it is confirmed;
  - an opt-in launch at login;
  - an idle wait for the session loop;
  - a 30-minute exchange.

  ADR 0003, 0004, 0008, `DESIGN.md`, and the public wording are amended.
- `posato-control` gains `menu`, `close-window`, and `resources`. A
  loginwindow restart drives logout and login in a guest; sleep is not
  possible there. Updated [macOS enforcement](topics/macos-enforcement.md)
  and [unattended verification](topics/unattended-verification.md).

## [2026-09-26] implementation | Start Mac sessions without the password (MACOS-014)

- Accepted and delivered the ADR 0004 standing Apply grant amendment after an
  independent security review:
  - an opt-in switch in This Mac, bound to the peer's user, account, Mac, and
    console session;
  - revocation by the switch, Disable, and Remove;
  - JVM hardening against loading agent code.

  Updated the threat model, `DESIGN.md`, and `PRIVACY.md`.
- `posato-control` gains `vm exec` and `vm scroll`. Updated
  [macOS enforcement](topics/macos-enforcement.md).

## [2026-09-26] planning | Accept shared schedules and unified Mac setup for release 1.2

- Recorded the maintainer's accepted [product scope](../product/schedules-and-mac-setup.md)
  and UI in `DESIGN.md`. The latest follow-up replaces separate onboarding
  switches and schedule requirement cards with one guided setup for blocking,
  quiet login launch and consent to starts without repeated passwords.
  Advanced controls and revocation stay in This Mac; interruption resumes the
  missing step and completion requires verified state. Updated the
  [idea queue](topics/mvp-open-questions.md).
- Roadmap revision 10 retains `SCHEDULE-001` and `SCHEDULE-002` in release 1.2
  and schedule delivery as a release gate. Automatic scheduled Apply still
  requires the accepted, independently security-reviewed amendment owned by
  `SCHEDULE-001`. The product flow does not promise one system password prompt.
- PR #92 delivers the UI shells: Schedules navigation, empty/editor/setup
  screens, deterministic schedule-state previews, a shared inactive Mac setup
  action and an upgrade-offer preview. Existing helper controls remain usable
  under disclosure, with Finish setup when a quiet read names a state other
  than ready. Schedule saving and execution remain inactive; editor exploration
  is explicitly a preview.

## [2026-09-26] decision | Schedule rules and automatic Mac starts (SCHEDULE-001)

- Recorded the delegated [schedule rules](../product/schedules-decisions.md):
  - each device's local wall clock;
  - one pause at a time;
  - occurrences identified by schedule and local date, with grow-only skip
    and end facts;
  - at most 10 schedules;
  - iPhone execution through Device Activity and an on-device App Group copy.
- Proposed ADR 0006 kinds 8-11 and optional kinds 128-255, and ADR 0004 and
  0009 amendments for automatic scheduled Apply with unchanged daemon checks.
- `observed`: a 1.1 device stops syncing on an unknown operation kind, so
  every linked device must update to 1.2 once schedules exist.

## [2026-09-27] implementation | Pause notifications on iPhone and Mac (NOTIFY-001)

- Local notices only: **Pause over** is scheduled at the planned end and
  withdrawn on an early end. **Pause started** appears only for a pause from
  another device. Permission is asked once, after the first pause on the
  device. About Posato has a **Notifications** switch.
- `observed` (Tart, macOS 26): the app's permission request appears as a
  banner whose Allow sits in its **Options** menu, shown only under the
  pointer. `posato-control` gains `vm allow-notifications`.

## [2026-09-27] implementation | ONBOARDING-004 connects one guided Mac setup

- `observed` (Tart, macOS 26): **Set up Posato** takes a fresh Mac from
  onboarding to ready with the helper's Login Items toggle and two
  administrator dialogs; a later pause starts without a password and blocks.
- `observed`: on macOS 26 the helper's background approval also asks for the
  administrator password ("App Background Activity"), and a notification with
  the same question stays on screen; driver loops must match the password
  dialog, not the notification.
- `user-confirmed` (delegated night mandate, 2026-09-26): complete means
  blocking, login and the no-password permission are all verified; an older
  helper is never complete; existing installations see one dismissible offer.

## [2026-09-27] implementation | SCHEDULE-002 slice 2: the schedule occurrence engine

- `observed`: the JVM caches its default time zone at first use
  (`user.timezone`), so a long-running Mac process ignores a later system
  time-zone change; the schedule zone reads `/etc/localtime` on each call.
- `observed`: `java.time` shifts a skipped wall time forward by the gap length
  (02:30 becomes 03:30); the schedule rule starts at the change itself, so the
  port resolves gaps through the zone transition.

## [2026-09-27] implementation | SCHEDULE-002 slice 1: schedule operations in sync

- `observed`: on the JVM, `decodeToString(throwOnInvalidSequence = true)`
  throws `CharacterCodingException`, not `IllegalArgumentException`; the
  operation codec now rejects malformed UTF-8 in every string payload instead
  of throwing.
- Kinds 8-11 follow the proposed ADR 0006 amendment; removal is decided before
  capacity, so a later remove frees a slot in every delivery order (unlike the
  domain cap). Optional kinds 128-255 keep their raw tail and never change state.

## [2026-09-27] implementation | SCHEDULE-002 slice 3: schedules you can save and share

- Schedules live in the local database and sync through intents recorded in
  the same transaction, like paused items. A plan the shared cap of 10
  refuses stays visible as "Couldn't sync" and rejoins by itself when a slot
  frees, including after the workspace is removed.
- `observed` (Tart VM): the unified setup started from Schedules finished in
  27 s with the driver answering the Login Items toggle and one password
  dialog; Add schedule appears only after it, as `DESIGN.md` requires.
- `observed`: the iPhone Simulator reports Screen Time as allowed, so the
  "Allow Screen Time" card needs a real device or an isolated test.

## [2026-09-27] implementation | SCHEDULE-002 slice 6: consent to automatic starts on a Mac

- The consent is a local value of its own (`automaticStartConsentV1` in the
  app's user defaults), recorded only by an action that shows its wording
  and withdrawn by any actual answer that the grant is off, unknown or
  unsupported, by Remove, and by an unfinished setup run.
- `inferred` from code (slice 4 plan): the daemon reports the grant as absent
  while another account has the console, so a host must check the console
  before reading the grant or it would withdraw the consent.

## [2026-09-27] implementation | SCHEDULE-002 slice 4: schedules start on their own on a Mac

- `observed` (Tart VM): a scheduled start applied through the standing grant
  with the window closed and no dialog, caught up 2 s after a relaunch with
  its original start, and ended on time; End early stayed ended after a
  relaunch.
- Manual sessions and schedules share the helper through claims that
  remember whose request the helper holds, so a claim that only joined never
  touches it; a failed apply would otherwise clear the other's restrictions.
- `inferred` from code: the daemon reports the grant as absent while another
  account has the console, so the start gate checks the console first.

## [2026-09-27] implementation | SCHEDULE-002 slice 5: schedules start on their own on an iPhone

- Scheduled pauses use their own Managed Settings store; stores combine, so
  a schedule never lifts a manual session's shields and needs no claims.
- The app is the only writer of the App Group schedule table; the monitor
  extension writes one start record per occurrence, so the two never share a
  file. The table is Gregorian whatever calendar the phone uses.
- `observed` (test iPhone, 2026-09-27): with Posato force-quit, the monitor
  extension applied the app shield and the web filter at a scheduled start
  and cleared both at its end. Repeating activities across midnight and
  catch-up after a power-off are still `source-claim`.

## [2026-09-27] release | DOCS-003: public packaging for Posato 1.2 prepared

- Showcase captures now come from a Tart VM and the test iPhone without the
  maintainer; on the Mac the app picker is driven by screen text, because the
  resident helper and the picker are two processes with one name.
- `observed` (2026-09-27): the iOS Simulator cannot show a Schedules store
  screenshot from a stale install; reinstall the current build before capture.
  About shows the build's marketing version, so store captures need a build of
  the release version.
- `store prepare --description` uploads the App Store description; nothing is
  published before the `RELEASE-004` go.
- `observed` (2026-09-28, two linked Tart VMs): a Mac with its window closed
  received a pause from another Mac about 4.5 minutes later without **Sync
  now**, and a schedule saved on one Mac started on its own on both.

## [2026-09-28] release | RELEASE-004: Posato 1.2.0 published

- `observed`: the 1.1.0 updater found, installed, and relaunched 1.2.0 from
  the published stable feed without a password, keeping data, workspace, and
  helper; the one-time setup offer then asked for the password once.
- iOS 1.1.0 was withdrawn from review and its version record renamed to
  1.2.0 with the new `store withdraw` and `store prepare --rename-from`.
- Release builds show a modal "Check for updates automatically?" after
  setup, which blocks the window until it is answered.
- `observed` (2026-09-30, `store status`): App Review approved iOS 1.2.0
  (build 5); the version is `READY_FOR_DISTRIBUTION` and released after
  approval.

## [2026-09-28] maintenance | RELEASE-004 retrospective: driver and guardrail fixes

- ktlint rule `posato:native-safe-backtick-name` rejects test names in
  `shared/` that Kotlin/Native refuses (`observed`: a comma failed only in the
  full quality gate).
- `launch -t sim` installs the build over a stale or missing simulator
  install.
- Reviewer rules moved from `AGENTS.md` to
  `docs/development/review-rules.md`.
- `observed` (2026-09-28, Tart VM, notarized 1.2.0): `vm dialogs` tells an
  administrator prompt (SecurityAgent) from a Background Items notice by the
  window's owning process; `update-consent` answers the modal update-consent
  alert; the verify-posato map gains an updates recipe.

## [2026-09-28] planning | Blocklists and partial release 1.3 composition

- `user-confirmed`: `NAV-001` belongs to release 1.3. `SYNC-020`,
  `MACOS-020`, and `MACOS-021` remain tentative candidates. The roadmap
  records the partial selection; remaining scope, final waves, and activation
  stay open for the next planning checkpoint.
- `user-confirmed`: release 1.3 includes reusable named blocklists for
  manual sessions and schedules, with a default, migration of existing
  selections, and union of overlapping scheduled lists. The product scope
  records these decisions; `SCHEDULE-003` settles remaining behavior and
  compatibility before `SCHEDULE-004` delivery. Idea 20 and the GitHub
  project follow this accepted scope.
- `user-confirmed`: add unassigned `MACOS-022` and `SCHEDULE-005` for the
  reported missing HTTPS pause page and inconsistent activation after a
  naturally expired schedule is extended. Ideas 21 and 22 retain the
  evidence limits and distinguish inferred causes from a rule change.
- `observed`: Tart reproduces the missing HTTPS presentation while the local
  page works. A test-iPhone occurrence expires, then receives the Mac
  extension without resuming; the Mac blocks. Both remain unassigned backlog.
- `user-confirmed` (2026-09-29): Intel discovery targets macOS 13 Ventura
  because the maintainer chooses to retain it on the 2019 MacBook Air.
  This replaces the proposed macOS 14 target; compatibility remains open.

## [2026-09-28] correction | Restore macOS browser pause-page presentation

- `observed`: Apple Events grants on the responsible app and helper, correct
  LaunchServices attribution, and main-thread AppleScript restore the local
  pause page in Chrome and Safari, including private windows. Refused consent
  preserves enforcement; unrelated pages and proxy cleanup remain intact.
- MACOS-022 records the independent reviews and runtime evidence. Aggregate
  quality and signed-package verification passed. The fix belongs to release
  1.3.

## [2026-09-29] correction | Evaluate schedule edits against the current plan

- `user-confirmed`: a schedule edit is evaluated against the current plan. An
  edit that no longer covers now stops a running pause, and the plan runs
  again at its new interval, even the same day. Turning off is such an edit.
  Skip and End early stay final, and every fresh start is announced. This
  replaces the 2026-09-28 resume-from-original-start rule; legacy terminal
  rows are reevaluated.
- `observed`: SCHEDULE-005 keeps only observed natural ends, which bound a
  date's later runs against rollback and replays. Tart and the test iPhone
  pass edit stops, off and on, and a later same-day run with Posato closed,
  including its start notice. Quality and independent reviews passed.

## [2026-09-29] planning | Release 1.3 composition and waves

- `user-confirmed`: release 1.3 takes the prepared `MACOS-022` and
  `SCHEDULE-005` fixes (PRs #107 and #108) in its first wave instead of a
  1.2.1 patch, and adds `SYNC-020`, `MACOS-020`, and `MACOS-021`.
- `user-confirmed`: Intel support on macOS 13 Ventura is a release gate.
  `MACOS-016` merges into `MACOS-015` as one High-risk delivery row that
  continues from PR #109; the 2019 MacBook Air becomes a dedicated test Mac
  driven by `posato-control`, under a narrow `AGENTS.md` exception the row
  proposes.
- `user-confirmed`: `MACOS-017` becomes a Firefox discovery row with PR #110
  as its spike; delivery stays in the backlog as `MACOS-023`. `DOCS-004`
  prepares the 1.3 packaging, and `NAV-001` precedes `SCHEDULE-004`.

## [2026-09-29] correction | Retry session publication after a retryable exchange

- `observed`: an iPhone session start or early end reached iCloud only after
  **Sync now** because a `CKAccountChanged` notification during the following
  pass made the account guard report an unknown outcome, and nothing
  retried. `SYNC-020` adds a bounded automatic retry on both platforms and
  iOS background time; the guard is unchanged (`user-confirmed`).
- `observed`: `posato-control vm network` makes the offline sync step
  unattended.

## [2026-09-29] implementation | Screen stacks on Navigation 3 with system back

- `user-confirmed`: back on the Mac is Command-[, Escape, and the trackpad's
  two-finger swipe between pages; onboarding stays forward-only.
- `observed`: Navigation 3 `1.1.2` pulls Compose runtime 1.11 and crashes
  with Compose UI 1.10.3 at launch; `1.1.1` with navigationevent `1.0.1`
  works on the Mac and iOS. Compose Desktop dispatches Escape as back, and
  synthetic phased scroll events drive AppKit swipe tracking in Tart.
- `observed`: NAV-001 passes on Tart, the iPad Simulator, and the test
  iPhone; see its execution record.

## [2026-09-29] experiment | Intel Ventura evaluation

- `observed`: an opt-in notarized x86-64/macOS 13 candidate passes package,
  signature, notarization, and Gatekeeper checks. On the 2019 MacBook Air
  with macOS 13.7.8 it needed the top-level x86-64 Skiko library and a pre-14
  AppKit activation fallback; it then launched, and setup completed after a
  restart let Service Management submit the daemon.
- `observed`: three CloudKit bootstrap attempts were cancelled at Posato's
  30-second deadline with default discretionary QoS; a later manual sync
  succeeded (`user-confirmed`). The cause is `open` and deferred.
- `MACOS-015` continues from this evaluation; the
  [execution record](../tasks/executions/macos-015-intel-ventura.md) keeps
  the evidence limits.
- `user-confirmed`: the maintainer accepted the direction of the ADR 0003,
  ADR 0008, and `AGENTS.md` changes in advance: the x86-64 build refuses
  Rosetta, arm64 also drops to macOS 13 as supported without separate
  verification, Intel stays while the toolchain allows, a separate
  `appcast-intel.xml` with a shared build number. The
  [brief](../tasks/specifications/macos-015-intel-ventura.md) lists them.
- `user-confirmed` (2026-09-30): the MacBook Air is shared with another
  person's account, so it cannot be a dedicated test Mac: Posato's daemon,
  proxy settings, and background items are system-wide. Verification uses an
  arm64 macOS 13 Tart guest running the x86-64 build under Rosetta through a
  verification-only switch; no physical Intel Mac and no `AGENTS.md`
  exception.
- `observed` (2026-09-30): delivered and verified under Rosetta in Tart
  (macOS 13.6 `ventura` line, sync on macOS 15.6.1); the macOS 13 daemon
  submission failure is fixed by one re-registration; the availability page
  lists Intel from Posato 1.3. Topics updated: macOS enforcement, unattended
  verification, MVP open questions.

## [2026-09-30] decision | Pause set rules and the ADR 0006 amendment

- `user-confirmed`: blocklists are named **Pause sets**; a set missing on a
  device is empty, a running part never releases an item early, manual
  start during a scheduled pause stays unavailable, and **Pause sets**
  replaces **Paused items** as a destination (`SCHEDULE-003`).
- `observed`: the application-group name only gates readiness, enforcement
  resolves current state, the Mac helper keeps the last request, and a 1.2
  replica stops on an unknown kind; the rules retire the group and plan a
  composed Mac request.
- `user-confirmed`: the ADR 0006 amendment is accepted after its security
  review: kinds 12-19 with the all-zero first set as the duplicate-free
  migration identity and local per-part retention bounded by host limits;
  `PRIVACY.md` edits ship with the release.

## [2026-09-30] implementation | Clear ownership of a removed network service

- `observed`: MACOS-020 reproduced the stale **Restrictions active** after
  the owned network service disappeared, and fixed it in the daemon's
  ownership engine; see `topics/macos-enforcement.md`.
- `user-confirmed`: ADR 0004 now says a confirmed-absent recorded service
  holds no Posato-owned tuple.

## [2026-09-30] planning | Loopback proxy exceptions in release 1.3

- `user-confirmed`: `MACOS-024` joins release 1.3 wave 2 (idea 23). A
  session's system proxy captured local Codex MCP connections, which failed
  with an empty response; the row adds loopback exceptions while the proxy is
  applied and restores the previous exceptions afterwards.

## [2026-09-30] planning | posato.app first screen and product line

- `user-confirmed`: backlog row `WEB-002` (idea 24) reworks the site's first
  screen, especially on phones, and replaces the product line
  **Pause. Then choose.** everywhere it appears; no release yet.

## [2026-09-30] implementation | Keep loopback connections working during a session

- `observed`: Codex's HTTP stack ignores the macOS proxy exceptions list, so
  `MACOS-024` adds a loopback-only relay in the listener besides the owned
  loopback exceptions; see `topics/macos-enforcement.md`.
- `user-confirmed`: the ADR 0004 and ADR 0005 amendments with decisions D1
  to D7.

## [2026-09-30] maintenance | Test iPhone Auto-Lock for unattended runs

- `observed`: the test iPhone locked itself between driver runs during the
  `SCHEDULE-004` measurements and every run failed with
  `DEVICE_AUTOMATION_LOCKED`; the unattended setup now asks for Auto-Lock
  Never.

## [2026-10-02] implementation | Pause sets compose every running part

- `observed`: SCHEDULE-004 slice 5 composes the manual session and each
  scheduled occurrence, each with its own set, into one pause with what each
  part already holds, the latest end and the device limits; the iPhone uses
  one Swift composer for the app and the monitor extension (table version 2,
  held records in the App Group). Findings in `ios-enforcement` and
  `macos-enforcement` ("Composed pauses"); AC-02 and AC-03 ran unattended,
  AC-04 was checked by the maintainer (`user-confirmed`).

## [2026-10-02] maintenance | Restore the quality gate on main

- `observed`: `quality` failed on `main` after the `MACOS-015` and
  `SCHEDULE-004` merges: detekt `LongMethod` in the desktop `main()` (62 of
  60 lines), and two `NativeSafeBacktickNameRuleTest` cases that a cached
  result had hidden since #105. The test's engine read the repository
  `.editorconfig`, which enables the rule only under `shared/src`, so the
  rule never ran there; the test now enables it explicitly.

## [2026-10-02] planning | Release 1.3 scope before packaging

- `user-confirmed`: `WEB-002` (new homepage and product line, from PR #126)
  and `SCHEDULE-006` (minimal fix for the iPhone schedule table size) join
  release 1.3 before `DOCS-004`; `MACOS-021` narrows to a short measurement;
  `MACOS-017` returns to the backlog, with PRs #110 and #114 closed as
  reusable material.

## [2026-10-02] tooling | Faster verification after the SCHEDULE-004 retro

- `observed`: the `SCHEDULE-004` acceptance runs spent most of their time
  waiting on wall-clock schedules and CloudKit, rebuilding VM onboarding and
  editor paths by hand, and rerunning the full quality gate for formatting.
- `posato-control` gains `vm onboard` (about 1.5 minutes instead of up to
  half an hour), `flow schedule|set|session` for the desktop in a VM and iOS,
  and `flow icloud` for the desktop in a VM; `observe` takes several
  websites. Gradle gains `qualityLint`, and the merge checklist asks for a
  rebase onto the current `main` with `quality` on the tip. A test time
  control is backlog row `QUALITY-012` (idea 26).

## [2026-10-02] implementation | Helper CPU spin on open proxied connections

- `observed` (`MACOS-021`): the first-session helper CPU spike from
  `MACOS-012` recurs, including on a Mac running 1.2.0, where the helper held
  one core for the whole session. `DirectTCPConnection` never suspended its
  dispatch sources, so every open upstream connection spun the proxy queue.
  System services open such connections in a fresh clone's first session.
- The fix runs each source only while a read or write is pending; a fresh
  clone's first session dropped from 100% of a core to under 1%. It ships in
  1.3 (`user-confirmed`).

## [2026-10-02] fix | iPhone schedule table bound

- `observed`: the iPhone's version-2 schedule table bound (256 KiB) was
  smaller than the largest supported configuration, which is about 450 KB:
  1,024 websites of 253 characters shared by ten sets, 64 apps, and ten
  plans with every stoppable date. A failed write also left the previous
  table in force without notice.
- `SCHEDULE-006` raises the bound to 1 MiB. A table that cannot be written
  now removes both table versions, so the app reports a platform failure (a
  retrying scheduled pause) and the monitor extension starts nothing.
  `flow schedule` now scrolls to the time buttons on small iPhones.

## [2026-10-02] delivery | New homepage and product line (WEB-002)

- `user-confirmed`: **A little space. For what matters.** replaces **Pause.
  Then choose.** in `DESIGN.md`, the site, the README, and About Posato; the
  App Store subtitle follows in `DOCS-004`. The homepage keeps the bolder
  experiment's layout; on a phone the poster sits under the lead, so even a
  375 x 667 screen shows the product first.
- A 24-second hero of real Mac captures, then sync and privacy scenes,
  replaces the old `Hero` composition as the site video and the README GIF.
  It shows the reported active state, not a recorded blocking attempt, and
  its paired captures do not demonstrate delivery latency.

## [2026-10-02] release | DOCS-004: Posato 1.3 public packaging prepared

- `observed`: the showcase, README, `posato.app`, store text, and both store
  screenshot sets now show pause sets, Intel Macs on macOS 13, and the 1.3
  update rule; `PRIVACY.md` carries the pause set edits. The App Store
  subtitle is "Space for what matters." (`user-confirmed`), because the
  product line exceeds the 30-character limit.
- `observed`: an iOS crash on Pause sets, a set, **Back to pause sets**, then
  **Schedules** (`IllegalStateException` from `androidx.navigationevent`,
  3 of 4 tries on Simulators), stale **Paused items** copy on an active
  session, and default-set counts during a scheduled pause; the `DOCS-004`
  record lists them as findings for `RELEASE-005`.

## [2026-10-04] fix | Nested stack crash and pause set wording (NAV-002, SESSION-006)

- `observed`: on iOS, leaving a pause set's screen and then switching
  destinations crashed Posato. Navigation 3 discards a removed screen's
  content in a later recomposition, after the enclosing stack's back
  dispatcher was disposed with its children, so the nested stack's
  dispatcher was disposed twice and threw. `PosatoNavStack` now skips that
  second disposal; the pinned libraries are unchanged.
- Session no longer shows the default set's counts while only a scheduled
  pause restricts, and the remaining **Paused items** copy now names pause
  sets.

## [2026-10-04] release | RELEASE-005: Posato 1.3.0 candidates verified

- `observed`: the notarized arm64 and x86-64 builds 1.3.0 (28) and iOS
  1.3.0 (6) from one revision passed the release checks. The arm64 build
  ran setup, pause sets, the browser pause page, schedules, and the upgrade
  from 1.2.0 on macOS 26 and 15. The x86-64 build refused to run under
  Rosetta, and its verification twin ran setup, a pause, and a schedule on
  macOS 13. The iPhone upgrade from 1.2 kept blocking with Posato closed.
- `user-confirmed`: if a rollback makes 1.2.0 latest again, the Intel feed
  answers 404 until a fixed release, an accepted exception while no Intel
  installation exists.

## [2026-10-04] retro | Release 1.3 retro fixes

- `observed` in `RELEASE-005`: `flow schedule` saved weekday plans that
  never started on a Sunday run; a host rebuild reached a Tart guest only
  through `vm sync`, so a launch ran the previous build; `vm create` without
  a staged package left a clone without the driver; `observe` left its result
  only in the transcript; Chrome and the `ventura` key had to be added by
  hand; the hero crops drifted when the captures gained rows.
- `posato-control` now saves flow schedules on every day unless `--days`
  says otherwise, starts clones without a package, refuses an outdated
  package with `PACKAGE_OUTDATED`, and keeps each guest envelope; the
  primary golden VM carries Chrome; `npm run compare:hero` shows the hero's
  key frames beside the published ones.
- `user-confirmed`: the quit question during an in-app update becomes
  backlog row `MACOS-026` (idea 27), first in line for 1.4.

## [2026-10-05] idea | Longer quick choices for a manual pause

- `user-confirmed`: session setup should offer more than 25, 45, and 60
  minutes. Idea 28 proposes 1 h, 2 h, 4 h, 8 h, and **Until end of day**;
  backlog row `SESSION-007` owns it and changes no release.

## [2026-10-05] retro | Navigation retro of ten agent sessions

- `observed` across ten sessions: agents learned `vm onboard`, `flow`, and
  `vm sync` from private notes; rebuilt the release route, back navigation,
  the browser pause page, the previous-release upgrade, and the CloudKit zone
  reset by trial; looked for execution records under the wrong name; resolved
  `docs/wiki/log.md` conflicts by hand on most rebases; and lost the most time
  to tool errors that hid their cause (a paused iCloud Keychain, a full disk,
  a shared VM clone, a failed scenario step).
- The verify-posato skill and feature map, `releasing.md`, `website/README.md`,
  and a reviewer reading route now carry that knowledge; the wiki log merges
  with Git's union driver; `posato-control` names the cause of those errors
  and resumes a paused keychain before `flow icloud link`; `qualityLint` runs
  the Swift checks.
- `user-confirmed` (2026-10-04): the implementing session runs `quality` on
  the rebased tip before ready, and the merging session reruns it only when
  its own rebase changed code.

## [2026-10-05] tooling | qualityLint covers every Detekt and ktlint run

- `observed`: `qualityLint` now runs Detekt and ktlint for the prototypes,
  the native helper, and the companion, the last static checks that only
  `quality` ran, so a prototype Detekt finding fails it in seconds instead of
  the full gate; it still builds no app and runs no tests.

## [2026-10-05] idea | Helper reads as unavailable while blocking works

- `user-confirmed`: on the maintainer's Mac, 1.3.0 reports setup incomplete
  and the helper unavailable, and a schedule as unable to start, although
  System Settings allows the helper and blocking works. Idea 29 records it;
  backlog row `MACOS-027` owns the reproduction and fix and changes no
  release.

## [2026-10-05] design | One shared interface that adapts per platform

- `user-confirmed`: `DESIGN-004` keeps one Compose interface and adapts it:
  iOS gets a UIKit-like stack with bars, large titles, system menus, alerts,
  pickers, swipe actions, and an iPad sidebar in landscape; the Mac keeps its
  drawn controls; Material stays the Android flavour. `DESIGN.md` gains the
  Platform Adaptation section and idea 30 records the decision.
- `observed`: the native audit rose from 12/20 to 15/20 with no open P0 or
  P1. `posato-control` drives the new interface with `adjustWheels` for system
  pickers, and verify-posato describes how iOS and the Mac drive differently.

## [2026-10-05] tooling | Verification tooling after the DESIGN-004 retro

- `observed`: a `--vm` command now refuses with `TOOL_OUTDATED` when the
  guest holds another driver than the worktree's, and a scenario names the
  state it starts from in `precondition` steps that fail with
  `PRECONDITION_NOT_MET` and a remedy; the feature map lists what each
  scenario needs, leaves, and is cleaned up with.
- `observed`: the pinned Sparkle archive is cached in the Gradle user home,
  so a clean build or a new worktree needs no network; `run --summary` and
  `snapshot --labels` shorten output.
- `observed`: VM step reports use the copied evidence paths on the host.
  Sparkle copies disable APFS clones so the package contains only the
  requested architecture, including on a macOS 27 host.
  A scoped native reset of the test account's private Development zone
  restored fresh linking when its old workspace key did not arrive.
  The Swift quality runner seals the Simulator host after copying resources,
  so a cached executable does not retain a signature without its resource seal.
- `observed`: a broader wait before every iOS action was not added. The
  current wait for a still element before a tap passes a transition-heavy
  scenario at the default and the largest text size, and no failing case for
  typing or swiping could be shown.

## [2026-10-07] idea | Plain HTTP pages hang in Safari after an iPhone pause ends

- `observed`: on the test iPhone, after a pause that blocked websites ends,
  every plain `http://` site hangs on a black page in Safari unless Posato is
  in front, while HTTPS loads. Idea 31 records it; backlog row `IOS-007` owns
  the reproduction and fix and changes no release.

## [2026-10-07] task | IOS-007: the first Safari page after an iPhone pause can hang

- `observed`: after a website pause ends, the first page an already running
  Safari opens hangs, HTTPS included, on every end path and without the test
  driver; the second page and a fresh Safari load. No change to Posato's
  clear avoided it. The maintainer accepted it as an iOS limit
  (`user-confirmed`); the limits page states it, and
  `observe-unblocked-ios.json` ends Safari with the new `terminateApp` step
  before opening the page.

## [2026-10-07] tooling | Stabler unattended verification runs

The verification driver holds one idle VNC connection per Tart clone, since
the first connection after a few idle minutes can crash Tart; the Swift test
Simulator boots before its test host; `flow icloud` keeps every press and
resumes a paused keychain before a removal; an iOS tap rides out a transient
accessibility error. The slow workspace removal after a link was traced to a
first removal attempt that does not finish, not to a paused keychain.
[Unattended verification](topics/unattended-verification.md) records both.

## [2026-10-08] idea | Two Mac defects found while measuring verification

- `observed`: right after a link, the first **Remove workspace** fails with
  "Sync didn't finish" and a second press removes it (idea 32, backlog row
  `SYNC-021`); once in six runs, **Move to My set and delete** failed to save
  without a log (idea 33, backlog row `TARGETS-009`). Neither changes a
  release.

## [2026-10-08] decision | Routine verification without iCloud

- `user-confirmed`: routine verification no longer links iCloud. Synchronization
  and linked-only screens are verified when a change touches them and once on
  the development build of each release commit. The Pause sets update notice
  moved to `pause-sets-notice-desktop.json`, and `pause-sets-desktop.json` no
  longer needs a link.

## [2026-10-08] decision | Native Swift tests only when a change touches them

- `user-confirmed`: `quality` runs `iosSwiftTest` only when the branch changes
  a file the suites guard, and every release commit runs it by name. `observed`
  in five measured runs: the 195 tests take about 1.3 s, but the task about
  145 s, most of it a 75 to 174 s wait for the test host app to launch; the
  guarded files changed in 4 to 10 percent of commits, and no record shows the
  suites catching a regression after their change landed.

## [2026-10-08] tooling | Onboarding no longer switches the helper off

- `observed`: `vm onboard` clicked the Login Items switch on every pass, which
  turned the approved helper off again; every run retried setup and needed a
  second round. Switches that are already on are now left alone, and onboarding
  fell from about 159 s to 90 to 111 s over five runs.

## [2026-10-08] planning | Release 1.4 composition

- `user-confirmed`: release 1.4 adds `MACOS-026` (an in-app update without
  the quit question), `SESSION-007` (longer quick choices for a manual
  pause), `MACOS-027` (a working helper that reads as unavailable, with one
  work session to reproduce it in a Tart VM), and `DOCS-005` (the 1.4
  packaging, because `DESIGN-004` changes almost every captured screen).
  The release has no target date; it is published when its rows are done.
- `SYNC-021` and `TARGETS-009` wait for a recheck on `main` after PR #147:
  both were seen in VMs whose onboarding switched the helper off and on
  again (`inferred` as a possible cause), and no product source has changed
  since.
- `observed` (2026-10-08, `store status`): App Review approved iOS 1.3.0
  (build 6); the version is `READY_FOR_DISTRIBUTION`, so `RELEASE-005` is
  done.

## [2026-10-08] tooling | Onboarding puts off the iCloud connect alert

- `observed`: the guest's "can't connect to iCloud" alert, raised once the
  golden image's test Apple Account needed attention, hid setup's
  administrator dialog and onboarding timed out in four of four runs.
  `vm onboard` now answers it with Later, and seven of seven runs finished.

## [2026-10-08] tooling | Phone and VM verify in parallel

- `observed`: running the iPhone and the VM as two parallel tracks after the
  host builds cut the routine verification workload from a median of 438 s
  to 288 s over five runs each, every run passing. The `verify-posato` skill
  now describes the order. Signing the test Apple Account in again in the
  primary golden image removed the iCloud connect alert.

## [2026-10-08] tooling | The clone boots while the host builds

- `observed`: creating the verification clone while `quality` and the
  desktop build run, then syncing the signed package into it, cut the
  routine verification workload from a median of 288 s to 268 s over five
  runs, every run passing. The `verify-posato` skill now orders it that way.

## [2026-10-09] tooling | An expired golden account no longer reads as syncing

- `observed` 2026-10-08: the guest's "This Mac can't connect to iCloud"
  alert names "Apple Account", so the iCloud Keychain read took it for the
  signed-in account row and reported `syncing`. The read now reports
  `needs-attention`, a paused keychain still wins so its unattended repair
  runs, and `vm onboard` reports and marks a clone that showed the alert.
  A unit test covers the read; the alert itself could not be raised again on
  the renewed golden VM, so the onboarding path is not exercised end to end.

## [2026-10-09] planning | Verification time for new platforms

- `user-confirmed`: ideas for keeping routine verification near 268 s once
  Android and Linux are verified (a time budget, path-based platform tracks,
  measured parallel tracks, one readiness check, shorter onboarding waits)
  are recorded as open in the unattended verification topic for
  `PLATFORM-001`, none accepted yet.

## [2026-10-09] tooling | VM state outlives the worktree

- `observed` 2026-10-08: removing a merged pull request's worktree deleted
  the Tart log that held a running golden VM's VNC address, and the driver
  could no longer reach it. The per-clone state and the JDK copy that guests
  run the driver with now live in Tart's home beside the clones, so a running
  VM stays reachable from any checkout.

## [2026-10-09] tooling | quality no longer replaces the verification package

- `observed`: `./gradlew quality` staged its ad-hoc package in the same
  directory as `posato-control build -t desktop`, so a signed package became
  ad-hoc after every quality run. Verification VMs then could not finish
  onboarding, and the build order had to put the signed build last.
  `posato-control` now stages into its own `verification-package`.

## [2026-10-09] tooling | flow icloud waits for the first sync to settle

- `observed` in the `SYNC-021` recheck: `flow icloud link` returned as soon
  as **Remove workspace** appeared, while it was disabled and the first sync
  still ran, and `flow icloud remove` gave up after 300 s on a workspace
  whose removal took up to about 7 minutes.
- A link now returns only once that sync has settled, both actions wait
  900 s by default, and results and timeouts report the presses and the
  row's last state. The product defect stays with `SYNC-021`.

## [2026-10-09] planning | SYNC-021 joins release 1.4; TARGETS-009 dropped

- `observed` (recheck on `main` `572e341`, fresh Tart clones, test Apple
  Account): the first **Remove workspace** after a link failed in 6 of 6
  runs; removal took 3 or 4 presses and up to about 7 minutes while the
  sync companion paged records 16 at a time. Deleting a pause set in use
  right after a link passed 3 of 3.
- `user-confirmed`: `SYNC-021` joins release 1.4 wave 1 and builds a
  repeatable long-history reproduction before the test account's zone is
  cleaned; `TARGETS-009` is dropped.

## [2026-10-09] task | SYNC-021: one press removes a long-history workspace

- `observed`: on the test Apple Account's zone, about 400 pages of
  deletion-only history, a Mac removal stopped after 10 passes of 16 pages
  and needed 3 presses; the first sync after a link read the same history one
  page per companion process for about 4.3 minutes.
- One press now keeps resuming while each checkpoint is new, with a 20-minute
  ceiling, and the Mac row says "Removing workspace…"; the link's sweep and
  iOS keep their caps (`IOS-008`). One run on the real history removed the
  workspace with one press in about 6 minutes.
- `user-confirmed`: ADR 0007 gains a verification-only zone deletion and
  history seeding amendment, with `T-14` updated; the seam ships only in
  Development packages with an ad-hoc or Apple Development identity.
- Verification was kept to a minimum by the maintainer's order; the deferred
  runs, the seeding operation, the zone cleanup, and the slow first sync after
  a link (idea 35) belong to backlog row `SYNC-022`.

## [2026-10-09] task | SESSION-007: longer quick choices for a manual pause

- `user-confirmed`: setup offers 25 and 45 minutes, 1, 2, 4, and 8 hours, and
  **Until end of day**, which ends the pause at the next local midnight.
- Decided by the agent under the maintainer's delegation of 2026-10-09,
  awaiting confirmation: on the Mac the choice ends the lengths' group so
  Review stays in the window; the iOS lengths reflow to two rows at large
  text; a stale end-of-day choice resets to 25 minutes.
- `observed`: a drag that starts on the iOS countdown wheel turns the wheel
  instead of the page, so the iOS driver starts screen swipes outside system
  pickers; the Mac accessibility tree exposes a length's visible text, not its
  spoken description.

## [2026-10-09] fix | MACOS-027: a working Mac helper read as unavailable under load

- `observed`: in Tart under heavy load, 1.3.0 and `main` showed "Setup
  incomplete" with the helper enabled. The on-demand daemon exited before a
  new connection was counted, and under saturated disk I/O launchd started
  it up to two minutes late, so helper reads ended with an unknown outcome;
  a strict `codesign` check also took 6.9 s against a 5 s limit.
- The daemon now counts a connection when it is accepted and waits 10 s
  only before its first one; unfinished quiet reads keep ready for up to
  five minutes with a retry every 30 s; the signature check allows 30 s per
  command and 45 s in all. A removed or tampered helper still reads as
  unavailable at once.

## [2026-10-09] task | MACOS-026: in-app updates relaunch without the quit question

- `observed` in a macOS 26 Tart clone with notarized candidates: a build
  without the change asked "Quit Posato?" during **Install and Relaunch**;
  with it, the update relaunched the newer build with no dialog while a
  schedule was on, and after **End session** following a refused install
  during a pause.
- A person's quit still asks: Command-Q and **Quit Posato** showed the
  dialog during a pause, also right after a refused install.
- Updating from 1.2 or 1.3 to 1.4.0 still asks once while a schedule is
  on; press **Quit** to continue. During a pause the install is refused
  instead; builds before 1.2 never ask. Idea 27 is resolved.

## [2026-10-10] task | DOCS-005: Posato 1.4 public packaging prepared

- The showcase, both App Store screenshot sets, the README, `posato.app`,
  the What's New, the update feed notes, and the GitHub release notes now
  show Posato 1.4 from real captures of `27c593d`; they publish with
  `RELEASE-006`.
- The `SESSION-007` Mac choice group, its labels, the 25-minute reset, and
  the iOS reflow are `user-confirmed` (2026-10-10) in `DESIGN.md`.
- `observed`: the Mac exposes the quick lengths as "1 h" … "8 h"; what
  VoiceOver speaks is idea 36, owned by backlog row `SESSION-008`.

## [2026-10-10] idea | Stale app summary in the Pause sets list

- `observed`: on the Mac the Pause sets list keeps "Apps on this Mac: none
  chosen" after applications are chosen, until the next policy change, in
  both `main` `27c593d` and published 1.3.0. Idea 37 and backlog row
  `TARGETS-010` own the fix; release 1.4 ships with the known limit.

## [2026-10-10] release | RELEASE-006: Posato 1.4.0 published

- Tag `v1.4.0` and its GitHub Release are latest with both DMGs, both feeds
  (build 29), and `SHA256SUMS`; iOS 1.4.0 (7) waits for App Review.
- `observed`: updating 1.3.0 to 1.4.0 in the app keeps the automatic-start
  consent, and a schedule then starts on its own; the first attempt's
  failure came from that test clone's consent reading 0 (cause `open`).
- `user-confirmed`: Keychain access to the signing keys is pre-granted, an
  accepted `T-13` residual risk; `releasing.md` now checks for Rosetta after
  a macOS update.

## [2026-10-10] tooling | Release 1.4 retro: verification guards and evidence checks

- `posato-control` refuses guest-side commands below 20 GB free (5 GB in a
  `--allow-low-disk` clone), serializes `vm create` with a machine-wide lock,
  lists clone leases (`vm leases`), reports schedule consent, probes the
  iPhone's UI automation (`doctor -t device`), checks Rosetta, and keeps every
  command's envelope in its run directory.
- `pr-evidence --pr N` checks a pull request's `Verified` line against the
  head's product change and its cited runs before `gh pr ready`.
- `docs/development/build-variants.md` maps the Mac package variants; the
  `agent-delegated` provenance label joins `AGENTS.md`; `qualityLint` rejects
  Polish letters in repository text.

## [2026-10-10] idea | A stale Resume restrictions notice after a pause ends

- `observed`: on the maintainer's Mac with 1.4.0, an ended pause left
  "Restrictions not active on this Mac." with a flickering "Resume
  restrictions" button until a relaunch. An isolated probe traced it to an
  early return in `clearAfterEnd` that leaves the view stale, so the session
  owner loops. Present since at least 1.0.0; idea 38 and backlog row `SESSION-009`
  own the fix.

## [2026-10-11] delivery | Linux, Android, and folder sync for release 1.5

- `observed`: the folder transport implements the existing bootstrap and
  mailbox ports, so the exchange, reducer, and removal run unchanged on a
  folder; a pairing code delivers the workspace key. Two Tart Macs, a Tart
  Ubuntu guest, and an Android emulator shared pauses, sets, and schedules
  through `posato-control relay`; a schedule made on a Mac started on
  Android in the background and after a reboot.
- `observed`: Linux blocks through a marked `/etc/hosts` block written by a
  root service that clears itself at the end; Android through a DNS-only
  `VpnService` and a usage-access block screen.
- New verification commands: `posato-control linux`, `android`, `relay`,
  and `flow folder`; the Linux golden VM and the Android emulator are set up
  as described in the unattended verification guide.
- `observed`: the test iPhone joined a Tart Mac's workspace in iCloud Drive
  through the Files picker and showed the Mac's pause on its next foreground,
  after listing was changed to download the folder under file coordination.
- `user-confirmed` (2026-10-19): pairing also works by QR code and link,
  `posato://join?code=<code>`, with the same one-time code; a phone camera
  opens it in Posato.
- `observed` (2026-10-20): on a Galaxy XCover7 (Android 14), **Allow
  access** ended Posato because an API 36 overload was called on API 34;
  the emulator (Android 17) hid it. The review corrections (tunnel after a
  reboot, removed items kept paused, battery request) passed on the phone,
  the Linux clone, and the test iPhone. After a reboot Android enforces only
  after the first unlock.
- `posato-control` drives Android (UIAutomator, phones and emulators) and
  Linux (AT-SPI through `java-atk-wrapper`) with the shared commands and
  flows, as it drives the Mac and iOS.
- `user-confirmed` (2026-10-20): Android is edge to edge with predictive back,
  and Back from Pause sets or Schedules returns to Session before it leaves
  Posato (DESIGN.md).
- `user-confirmed` (2026-10-20): ADR 0010 is accepted. Roadmap revision 23
  adds `SESSION-010` (idea 39, a running pause adopted at link time without
  the set's websites), `TARGETS-010`, and `DOCS-006` to release 1.5, with an
  x86-64 Linux package from a GitHub Actions runner in `RELEASE-007`.
- `open`: a removal by another device reaching the iPhone's view of an
  iCloud Drive folder (six minutes without it once, about two minutes
  another time), other folder services, and IPv6 on a network that has it.

## [2026-10-20] tooling | vm create claims a machine-ledger lease

- `posato-control vm create` claims a 5 GB, 24-hour lease for its clone from
  the host's `machine-ledger` right before `tart clone`, and `vm destroy`
  releases it. A claim refused below the ledger's reserve stops the clone
  with `DISK_SPACE_LOW`; `--allow-low-disk` claims below the reserve. A host
  without the ledger, or a failed call, only logs a line.

## [2026-10-20] fix | SESSION-010: a device that joins during a pause enforces it

- `observed`: adoption now takes the set's websites from the converged
  projection, so a device that links during another device's pause blocks
  them in the same pass. A Linux clone wrote the block 6 s after joining an
  Android pause through a folder, and a Mac VM showed the set's website in
  the adopted pause (idea 39).

## [2026-10-20] tooling | VM clones claim their memory from machine-ledger

- `vm create` and `linux create` pass the guest's memory, read from the
  golden VM with `tart get`, with their `machine-ledger` claim. The ledger
  counts the memory ceilings of running VMs, emulators, simulators, and
  Colima against the host's RAM, so parallel sessions of several projects
  cannot push the Mac into swap and skew measurements. A claim beyond the
  budget, or during a quiet measurement, stops the clone with the new
  `HOST_MEMORY_COMMITTED`, which no flag overrides.

## [2026-10-20] idea | Ideas 40 to 47 and roadmap revision 24

- `user-confirmed`: the maintainer's ideas 40 to 47 are filed. Four small
  ones join release 1.5 before its packaging (`TARGETS-011`, `MACOS-028`,
  `SYNC-023`, `TARGETS-012`); four that change enforcement, schedules, the
  synchronized model, or the brand rule are backlog candidates for 1.6
  (`MACOS-029`, `SCHEDULE-007`, `TARGETS-013`, `HISTORY-001`).

## [2026-10-20] feature | SYNC-023: when this device last synchronized

- `observed`: a linked device's sync section shows "Last synced <time>"
  for the last pass that completed, kept on the device per workspace and
  never synchronized; a failing pass or a restart keeps the earlier time
  (idea 42). A Galaxy XCover7 linked to a folder showed "Last synced
  10:24 PM".

## [2026-10-20] design | TARGETS-011: a pause set without apps is complete

- `user-confirmed` (idea 40): session Review and schedule rows no longer
  warn when a set has websites but no apps chosen on a device, with or
  without app access; **Choose apps** stays in the set's Apps tab. A set
  with neither still offers **Add websites or apps** (`DESIGN.md`
  Readiness).

## [2026-10-20] fix | TARGETS-010: app choices refresh pause set summaries at once

- `observed`: the Mac and iOS application stores now announce each
  successful change, so the Pause sets list, schedule set choices, and a
  running pause pick up chosen or removed apps at once (idea 37). In a Mac
  VM the list read "Apps on this Mac: 1" right after the choice, and an app
  chosen during a pause was blocked within 5 s.

## [2026-10-20] fix | MACOS-028: the Mac window never shrinks to its toolbar

- `observed`: the window had no minimum height, so it could be 53 points
  tall, only its toolbar, and the resident window kept that size when it
  was closed and opened again (reproduced in a Tart clone through System
  Events). It now has a minimum height of 480 (`agent-delegated`; enters
  `DESIGN.md` once the maintainer confirms the value); a smaller
  request or a remembered smaller size opens at the minimum. Launch, a login
  launch, and reopening from the Dock opened at the normal size before and
  after; how a person's window got that small is `open`.

## [2026-10-20] feature | TARGETS-012: duplicate a pause set

- `observed`: **Duplicate** in a set's menu, and in its iOS swipe actions,
  adds "<name> (copy)" with the set's websites and this device's apps; other
  devices choose their own apps (idea 43). The copy appeared with its apps
  on a Galaxy XCover7 and in a Mac VM.

## [2026-10-21] decision | Roadmap revision 25: release 1.5 waits for six rows

- `user-confirmed`: `SYNC-024`, `SYNC-025`, `SYNC-026` (idea 48),
  `ANDROID-002`, `LINUX-002` (idea 49), and `LINUX-003` (idea 50) join
  release 1.5 before `DOCS-006` recaptures and `RELEASE-007` publishes.

## [2026-10-21] fix | SYNC-025: folder mode never names iCloud

- `observed` on a Galaxy XCover7: a folder holding a copy of a workspace this
  device removed now says so instead of "Sync with iCloud didn't finish.";
  folder-mode messages and announcements name the folder. The removed-copy
  state is not stored across restarts (`SYNC-026` owns the rebuilt section).

## [2026-10-21] fix | LINUX-002: Linux follows the desktop's light or dark setting

- `observed` in a Tart Ubuntu 24.04 clone: Posato reads
  GNOME's `org.gnome.desktop.interface color-scheme` with `gsettings` at
  its first frame and again whenever dconf rewrites the user's settings
  folder, so it opens dark when the desktop is dark and switches live both
  ways. The folder is watched instead of the session bus. Desktops without
  this GNOME key, such as KDE, keep the light palette; the XDG desktop
  portal's appearance setting is a later idea.
- `observed`: on a fresh clone with no dconf folder yet, Posato waited for
  the folder to appear, then followed the first switch to dark.
- Verified 2f313155 Linux light to dark to light while running: light run
  `20261021-143152-d6f4`, dark run `20261021-143157-d660`, light run
  `20261021-143202-287a`; relaunched while dark, run
  `20261021-143212-a8de`, opens dark.
- A Navigation 3 screen kept the surface color captured when its entry was
  created, so after a live light or dark switch its background stayed
  behind (`observed` on Linux; `inferred` for the Mac and Android, which
  share `PosatoNavStack`; the iPhone uses `CupertinoNavDisplay`, which never
  had it). The entry now reads the color itself.

## [2026-10-21] decision | Roadmap revision 26: export and import, warmer light palette

- `user-confirmed`: `TARGETS-007` (idea 14, one-time export and import of
  pause sets and schedules with an optional code) and `DESIGN-005` (idea 51,
  light surface #F4F3EB) join release 1.5. `observed`: the test Apple
  Account's long-history zone was removed during `SYNC-024`'s
  verification, so `SYNC-022` must rebuild it.

## [2026-10-21] fix | ANDROID-002: the block screen follows Dark Mode

- `observed` on a Galaxy XCover7 (Android 14) on `bb1a9e3f`: "Paused by
  Posato" over Calculator shows Posato's dark palette in Dark Mode (run
  `20261021-141029-7af5`) and the light palette in Light (run
  `20261021-141041-dbc3`). The block screen now uses the shared theme
  through `PosatoAndroidTheme`; its window background mirrors the matching
  surface (`inferred` to avoid a flash; the first frame was not captured).
  Blocked by a running 45-minute pause with Calculator in its set; the
  theme was switched with `cmd uimode night yes|no`.

## [2026-10-21] feature | SYNC-026: join a folder workspace in two steps

- `user-confirmed` layout (2026-10-21 mockup): choose the folder and scan or
  type the code in either order; the device joins once both are done and
  waits while the code has not reached the folder; an empty folder offers
  Create workspace. `observed` on a Galaxy XCover7: scan first, folder
  first, a late offer, and an expired code.

## [2026-10-21] implementation | LINUX-003: Posato for Linux stays running

- `observed` in Tart GNOME (Xorg and Wayland) and Openbox clones: closing
  the window keeps Posato running with a StatusNotifierItem that Ubuntu's
  AppIndicator extension shows, schedules start with the window closed and
  after a login launch, and a quit during a pause leaves the service to end
  it. GNOME never reports the menu closing; the extension finds themed
  icons only through an `index.theme`; dbus-java throws unchecked errors
  for a missing session bus.

## [2026-10-21] design | DESIGN-005: a warmer light palette

- `user-confirmed` (idea 51): the light surface becomes `#F4F3EB` with the
  container, outline, and canvas tones shifted (`PosatoPalette.kt`,
  `DESIGN.md` "Semantic palette"); posato.app's light theme, the macOS pause
  page, and the Android block screen's window follow. Muted text keeps AA on
  the surface (4.96:1) and surfaceContainer (4.57:1); dark and high
  contrast are unchanged.
- `observed` on `10352422` (Galaxy XCover7, Android 14): in Light the set,
  session setup, review, active pause, and block screen all draw on
  `#F4F3EB` (runs `20261022-074340-6d87`, `-074410-a9cf`, `-074427-e4bf`,
  `-074435-a8b4`, `-074442-4963`); in Dark they stay `#1C2520` (runs
  `20261022-074531-9719` to `-074603-47ce`). On the test iPhone in Light the
  set, the pause-set list, and session setup draw on `#F4F3EB` (runs
  `20261022-081446-15d0`, `-081535-f743`, `-081657-9662`). In a Tart macOS
  clone in Light the window draws on `#F4F3EB` with the sidebar on
  `#EBEAE1` (runs `20261022-084638-8ec5`, `-084646-1e16`), and the pause page
  in Safari on `#F4F3EB` (run `20261022-084657-5cc2`).

## [2026-10-22] tooling | posato-control appearance switches Light and Dark Mode

- `posato-control appearance [light|dark]` switches the test iPhone or the
  Simulator through `XCUIDevice.appearance` (XCUIAutomation, iOS 15 and
  later) without Control Center or Settings, and Android through
  `cmd uimode night yes|no`; it reports `before`, `mode`, and `changed`.
  `observed` on the iPhone 13 mini (iOS 26.5): each switch took about 4 s,
  a fresh driver read back the new mode, and the Home Screen widgets
  changed; `observed` on the Galaxy XCover7 too. Captures no longer need
  the maintainer to switch the phone by hand.

## [2026-10-22] implementation | TARGETS-007 exports and imports pause sets

- A `.posato` file carries the live pause sets, the default set, and the
  schedules; an optional nine-character code seals it with PBKDF2 (1,000,000
  rounds, measured: 1.43 s on the XCover7), HKDF, and AES-256-GCM. Import
  combines, keeps separate, or replaces, and syncs like hand edits.
- `observed` on the desktop: a store write that reads first fails at once
  while another connection writes, so a multi-row change belongs in one
  transaction. Mac file panels take no synthetic keys but are in Posato's
  accessibility tree; the GTK chooser leaves keyboard focus nowhere.

## [2026-10-22] docs | DOCS-006: public packaging for 1.5

- `user-confirmed` text moved: ADR 0010's accepted Linux, Android, and
  folder sync limits now live on the limits page, which lists Linux and
  Android as supported and keeps only Windows planned. The README, the site,
  the App Store text, the update feed notes, and the release notes draft
  describe 1.5; the App Store text names no other mobile platform.
- `user-confirmed` 2026-10-21: Linux and Android stand level with the Mac and
  iPhone (four download buttons, steps that pair a computer with a phone,
  a hero that shows all four); `PRIVACY.md` covers 1.5; ADR 0010's mixed
  Android and Linux limit bullet is split by platform.
- `user-confirmed` 2026-10-22: the site, README, and video show light
  captures, and the stills pair the Mac with a phone; Linux shows in the
  hero's device row. `observed`: since 2026-10-21 13:04 the test iPhone's
  Screen Time passcode keypad is unreadable to the driver
  (`kAXErrorServerNotFound`), so consent does not finish unattended.

## [2026-10-22] tooling | pressKeys types an inaccessible passcode keypad

- `observed` on the test iPhone (iOS 26.5): the Screen Time "Enter iPhone
  Passcode" keypad exposes its keys to XCUITest in Dark appearance and not in
  Light. The iOS driver now finds the keypad in a screenshot and taps measured
  key positions; an optional `pressKeys` fails when a keypad appears and is not
  typed, and coordinate-tap lines are removed from the xcodebuild log.

## [2026-10-22] tooling | Release 1.5 retrospective fixes

- `flow icloud remove --vm` refuses a guest signed in to an Apple Account
  listed in the machine-wide `~/.tart/posato-control/protected-fixtures.json`
  unless `--destroy-fixture` is passed, after a verification run removed the
  long-history zone `SYNC-022` needed.
- `pr-evidence` accepts a `Verified <sha>` line only when every path except
  `docs/`, `.md` files, `.agents/`, and `.claude/` matches the head; its old
  directory list missed `androidApp/` and `linuxHelper/`. It must pass
  before `babysit-pr adopt`.
- `tools/roadmap-mirror` and the `publish-row-pr` skill publish a row's pull
  request and update the GitHub Projects mirror. `observed` 2026-10-22:
  GitHub's item list for the project came back empty or without new items
  for many minutes while writes and reads by id worked.
- `doctor -t device` and `-t android` report the phone's appearance; a
  review rule asks screen changes to update the recipes that drive them;
  roadmap revision 27 adds `QUALITY-013` and `PLATFORM-003`.

## [2026-10-22] web | Ask for a GitHub star on posato.app and in the README

- `user-confirmed`: as the first step of promoting the open-source project,
  the hero and the README ask visitors whom Posato helps to star the
  repository; `DESIGN.md` records the hero sentence.

## [2026-10-23] release | RELEASE-007: Posato 1.5.0 published

- Tag `v1.5.0` and its GitHub Release are latest with both DMGs, both feeds
  (build 30), the first Linux `.deb` packages for arm64 and x86-64, the
  first release-signed Android APK, and one `SHA256SUMS`; iOS 1.5.0 (8)
  passed App Review and is released.
- `observed`: both `.deb` files are built and smoke-tested from the release
  commit by the `Linux packages` workflow; the APK is signed with
  `apksigner` outside Gradle, its password piped from the Keychain.
- `observed`: updating 1.4.0 to 1.5.0 in the app keeps data, the helper,
  and schedules, and a schedule set on 1.4.0 starts on its own on 1.5.0,
  which proves migration 14 on macOS.
- `user-confirmed`: the Android keystore lives outside the repository with
  a maintainer backup; `releasing.md` now covers Linux and Android.

## [2026-10-23] tooling | Release 1.5 retro: Linux launch and onboarding rerun

- `observed`: a tree read right after `launch -t linux` failed in five of
  six tries; `launch` now waits until the tree can be read, and six of six
  passed.
- `QUALITY-013` delivered: `flow onboard -t linux` continues when the
  pausing service is already installed, proven on a fresh clone and a rerun
  on the same clone.
- `superseded`: the `RELEASE-007` record named a missing `/tmp/posato-dbus`
  as the cause; without the file both sides use the X11 autolaunch bus, and
  the failure was the registration delay.

## [2026-10-23] fix | MACOS-030: helper connections renewed before their bound

- `observed`: on 1.5.0 the Mac client stopped at its 257th helper operation
  and never replaced the helper; a pause showed "Restrictions need attention"
  after 64 minutes and kept its restrictions past its end. A harness that
  sends 900 Status requests through the real helper in a Tart guest failed on
  `main` at the 253rd and passes with the fix.
- An update is now refused for a running schedule only while it holds
  restrictions, and a schedule's clear-and-apply runs under one permit.

## [2026-10-24] release | Posato 1.5.1 for Mac published

- `observed`: 1.5.1 (build 31) ships the `MACOS-030` fix; a 1.5.0 that lost
  its helper refuses its own update with "Posato could not confirm that
  blocking has stopped", and quitting and reopening it lets the update
  through, as the notes say.
- The 1.5.1 update gate refused while a schedule held restrictions and
  admitted the update when the running schedule applied nothing.
- The 1.5.0 Linux and Android packages are attached again unchanged.

## [2026-10-24] tooling | posato-control fixes from the 1.5.1 run

- `observed`: `flow schedule` stopped at "did not become visible within the
  scrolling limit" because scrolling to an open time wheel's **Done** fails;
  an accessibility press needs no scrolling, so the wheel's arrows and
  **Done** are pressed in place. A plan the editor refuses now fails with
  the editor's reason, such as the 15-minute minimum.
- A relayed command that captured a window leaves a note, and the next one
  allows the agent's picker-bypass request if it covers Posato.
- `superseded`: the `RELEASE-008` record's "`vm install --replace` cannot
  drive Finder on macOS 13"; a password request left by `sfltool` covered
  the image's window. A replace on macOS 13 passes, and the drag timeout
  now names what the screen shows.

## [2026-10-25] decision | Release 1.5.2 for Mac: recover without a press

- `observed` on 1.5.1: a few seconds of load on the Mac ended the helper
  through one late lease renewal, the daemon restored the proxy, and Session
  showed "Restrictions need attention" with no website blocked (idea 55).
- `user-confirmed`: the red notice appears only when Posato cannot recover
  without the person. Roadmap revision 31 composes 1.5.2 with `MACOS-031`
  and a widened `MACOS-029`, which folds in `SESSION-009`.

## [2026-10-25] experiment | Windows guests can be verified unattended

- `observed`: an unofficial Tart fork, built from source, installs Windows 11
  ARM64 unattended; its guest agent runs `tart exec` in the signed-in session.
- `observed`: the Linux jar with Compose's `windows-arm64` runtime starts on
  Windows, and the Java Access Bridge reads and presses Posato's Compose tree.
  Disposable clones ran onboarding with seven strict assertions in 58 to
  63 s in four runs. `jpackage` with WiX 3.14 builds an MSI that installs and uninstalls
  quietly.
- `open`: an x64 target, signing, the pausing mechanism, and the fork's
  dependence on private Virtualization framework settings. Details in
  [Unattended Verification](topics/unattended-verification.md#windows-guests-platform-002-spike).

## [2026-10-25] decision | Release 1.6 composed with Posato for Windows

- `user-confirmed`: after the Windows spike, release 1.6 brings Posato to
  Windows as one delivery row (`PLATFORM-002`) on a shared resident-window
  core (`PLATFORM-003`), with a break in a scheduled pause, a briefly opened
  website, and a decision on a calm history of pauses.
- Idea 56: setup wording names the Mac on Linux, Android, and Windows; owner
  `ONBOARDING-005` in the same release.

## [2026-10-26] decision | The Mac applies a pause again by itself (`MACOS-029`)

- `user-confirmed` ADR 0004 amendment: with the grant and automatic starts
  on, a running pause is applied again by itself under the scheduled-start
  gate; the red notice appears only when the attempts fail or the switch is
  off. `DESIGN.md` adds the "Applying restrictions again…" caption.
- `observed` in Tart and with the test iPhone: a killed helper, a relaunch,
  and a pause received from the iPhone all ended at **Restrictions active**
  without a press; `SESSION-009`'s stale notice and drain loop are fixed.

## [2026-10-26] fix | A busy Mac keeps a pause's restrictions (`MACOS-031`)

- `observed` in Tart: two 8 s daemon stalls ended the helper and the pause
  on 1.5.1 code; with the fix the same helper holds them past the lease.
- `user-confirmed` ADR 0004 amendment: a renewal that only times out is
  retried until no renewal has succeeded for the 15 s lease. The daemon's
  idle exit waits again once after a late check and 10 s after a restore it
  starts itself.

## [2026-10-26] release | Posato 1.5.2 for Mac published

- `observed`: 1.5.2 (build 32) ships `MACOS-031` and `MACOS-029`; on the
  release a killed helper was replaced and its pause applied again, the
  daemon stall harness passed against the installed helper, and 1.5.1
  updated in the app with data, the helper, and schedules kept.
- A harness started with `nohup` in one `vm exec` loses its helper when
  that exec ends; run it inside an exec that lasts the whole test.

## [2026-10-27] fix | Each platform names its own setup and device (`ONBOARDING-005`)

- `observed` in Tart Linux and Windows guests and on the Android emulator:
  the last onboarding step said "Website pauses are unavailable until Mac
  setup is complete.", and Windows called itself a Mac. Linux and Android
  now show their access text; a desktop is a Mac only when `os.name` says
  so, otherwise a computer. Mac and iOS wording is unchanged (Tart macOS
  VM, test iPhone). Idea 56 is resolved.

## [2026-10-28] feature | Posato for Windows with one resident core (`PLATFORM-002`)

- `observed` in Tart Windows 11 arm64 clones, with UAC off and on, and on a
  GitHub Actions x64 runner: the MSI installs a LocalSystem service that
  blocks the chosen websites with Windows Filtering Platform filters for the
  installing user and ends the chosen Start menu programs; schedules run
  with the window closed, Posato starts at login, a major upgrade keeps a
  running pause, and uninstall leaves nothing behind.
- `observed`: a Windows, an Ubuntu, and a Mac guest shared one folder
  workspace; the Mac and Linux behave as before on the shared resident core
  (idea 53, `PLATFORM-003` folded in).
- `observed`: a filtered token cannot open a LocalSystem service's process,
  so the pipe client checks the server through the Service Control Manager;
  runs with UAC off would have hidden it.

## [2026-10-28] process | Releases no longer check macOS 15

- `user-confirmed` (2026-10-28): the `legacy` (macOS 15) golden VM is no
  longer kept and the release matrix drops its run; `primary` covers current
  macOS and `ventura` the x86-64 build on the oldest supported macOS. The
  line stays in `posato-control` for a brief that names a macOS 15 risk.

## [2026-10-28] feature | Posato in Polish (`I18N-001`)

- Posato follows the system or per-app language in Polish on every platform,
  with Polish plurals, the macOS pause page, the Android block screen,
  `/pl/` on posato.app, and a prepared `pl-PL` listing with screenshots;
  nothing was uploaded. Idea 12 records what was delivered.
- `observed`: Compose resources cannot load in a JVM unit test (Skiko's
  system theme fails to initialize), so view models take localized words
  from an entry point rather than calling `getString`.
- `observed`: on iOS a control's identifier stays in the accessibility tree
  while the tab bar hides it, so the driver now scrolls until the control is
  hittable.

## [2026-10-28] process | A new language is one list entry plus its translations

- The `I18N-001` retro makes `PosatoLocales` in `buildSrc` the single list of
  shipped languages, with CLDR plurals and digit grouping for Polish,
  German, French, Spanish, and Portuguese. `verifyCatalogs` checks every
  translated catalog, including its plurals and large numbers, and
  `verifyLocaleLists` checks the language lists of the apps, site, and store.
  `verifyEnglishText` now rejects any accented letter outside a translation.
  [Localization](../development/localization.md) lists the steps.
- `user-confirmed`: Spanish ships as `es-ES` and Portuguese as `pt-BR`.
  Copy in a language the maintainer does not review directly is accepted
  from an independent review with a back-translation.
- `posato-control store capture -t sim --locale <dir> --out <dir> [--prepare]`
  replaces the hand-run capture recipe in `docs/store/en-US/listing.md`; each
  store locale adds a `capture.json` with its launch language, locale, and
  synthetic names. Controls are pressed by id, so one path serves every
  language; the iOS pause set row (`pause_set_row`) and the iOS About bar
  button (`about_title`) gained ids for it.
- `observed`: a Simulator launched with `-AppleLocale en_US` shows a 12-hour
  schedule time picker, which `flow schedule`'s 24-hour wheel values cannot
  turn, so preparation runs in `en_GB`.

## [2026-10-28] idea | Redirect rules beside blocking

- `user-confirmed` (2026-10-28): idea 59 records redirecting a chosen host to
  an address the person enters, beside unchanged blocking; whether a rule is
  always on or bound to a session or pause set stays `open`. Owner: backlog
  row `REDIRECT-001`.

## [2026-10-28] feature | German, French, Spanish, and Portuguese

- `I18N-002` (roadmap revision 37, idea 60) ships the four languages that
  the `I18N-001` retro prepared: the apps on every platform, the pause page,
  `/de/`, `/fr/`, `/es/`, and `/pt/` on posato.app, and four prepared store
  listings with screenshots. One agent per language drafted the copy and an
  independent review translated it back into English; the maintainer
  accepts it from that report.
- The site's language list moved to the footer, since six names no longer
  fit the header on a phone.
- `posato-control resize-window` shows the Mac window at its minimum width,
  and `launch -t device --arg ...` now reaches the app, so a language proof
  runs on the test iPhone. The narrow pass there shortened three languages'
  tab labels; the [localization guide](../development/localization.md)
  keeps the lessons.

## [2026-11-01] feature | A break in a running scheduled pause

- `SCHEDULE-007` (idea 45) lets a person take a break during a running
  scheduled occurrence: restrictions are released on every device of the
  workspace for the chosen minutes and return without a press until the
  occurrence ends. The break is a synchronized fact (mandatory operation
  kinds 20 and 21, ADR 0006); a device that receives it late releases only
  the remainder, and a break that ends while a device is offline is never
  taken there. The [schedule rules](../product/schedules-decisions.md) keep
  the accepted limits and wording.
- The serial cross-device matrix ran on a Mac in a Tart guest, the test
  iPhone, Linux, Android, and Windows. A file from the iPhone reaches the
  bridged guest's iCloud Drive dataless; the verification relay now leaves
  such a file in place instead of deleting it everywhere, and the
  folder-sync recipe in the verify-posato skill records the iCloud delivery
  latency to the iPhone.

## [2026-11-01] feature | A website that opens briefly during a pause

- `TARGETS-013` (idea 46) adds a window rule per pause-set website: every
  30, 60, or 120 minutes on the device's wall clock it opens for 5, 10, or
  15 minutes while every running part that covers it has a rule. The rule
  is a synchronized fact (mandatory kind 22, ADR 0006); the held set,
  retention, and limits are unchanged, and enforcers follow precomputed
  per-website segments so a part's end needs no new request (ADR 0004,
  0005, 0010 amendments, decided under the owner's delegation pending
  confirmation).
- Each platform's enforcer evaluates the windows on its own clock with the
  application terminated or hidden: the Mac helper and proxy, the iPhone
  monitor extension with one Device Activity per boundary (see
  [iOS enforcement](topics/ios-enforcement.md)), the Linux and Windows
  services on their one-second tick, and Android's VPN at query time. On
  Windows filters stay per host, so a ruled site that shares an address with
  a blocked one stays blocked in its window.
- The serial matrix passed on a Tart Mac, the test iPhone, Linux, Android,
  Windows, and two Macs exchanging a rule through a folder workspace, with
  fresh browser loads as the proof; command-line probes only support it. The
  [verify-posato pause-set recipes](../../.agents/skills/verify-posato/features/pause-sets.md)
  keep the browser probe method and the driver gaps found on the way.

## [2026-11-03] process | Proportionate device verification

- The [engineering quality contract](../development/engineering-quality-contract.md#tests-and-runtime-checks)
  now asks for one representative real-time device run per affected target;
  timing precision and limits are proved by injected-clock tests written
  failing first. `SCHEDULE-007` and `TARGETS-013` spent most of their time on
  real-time matrices and on review rounds about the measurement method.
- The [review rules](../development/review-rules.md) grade a finding about the
  verification method as `Recommended` unless it names a product defect the
  recorded evidence would pass.

## [2026-11-03] decision | A calm history of scheduled pauses

- [The history decision](../product/history-decisions.md) records idea 47:
  a day ran as planned when none of its scheduled pauses was ended early;
  skipped ones and days without a plan stay neutral, and nothing counts
  totals or streaks.
- `observed`: skip and End early facts leave with their schedule and a
  natural end is forgotten after a day, so each device writes its own small
  day record (ended early at once, ran as planned once the day is over); it
  is never synchronized.
- The owner accepted it on 2026-11-03 (PR #219): the `DESIGN.md` section is
  added pending delivery, the `PRIVACY.md` text ships with the `HISTORY-002`
  backlog row.

## [2026-11-04] maintenance | Drive set saves and website windows on Android

- `observed`: Android's `testTagsAsResourceId` reached only the main window,
  so buttons in dialogs and menus, such as Save in "New set" and **Open
  briefly…**, carried no resource id. Each tagged control now turns its own
  tag into the resource id.
- `observed`: a set reopens on the tab it last showed, so `flow set
  --window` selects Websites first. It now also drives iOS through the row's
  swipe action, and `--website` combines with `--rename-from`.

## [2026-11-04] tooling | First-time App Store localizations

- `store prepare` now sets a locale's keywords (from `docs/store/<dir>/keywords.txt`),
  support, marketing, and privacy policy URLs, and creates the App
  Information localization with the name Posato even without a subtitle,
  because a new localization starts empty instead of copying en-US.
- `store status --version <v> --locale <code>...` reports what each locale
  still lacks before `store submit`; the
  [iOS App Store release](../development/apple-provisioning.md#ios-app-store-release)
  lists the commands for all six store locales.

## [2026-11-06] delivery | Posato for Android on Google Play (ANDROID-003)

- Android 1.6.1 picks the sync folder through the Storage Access Framework,
  explains usage access and the overlay before Settings, and asks for
  neither all-files access nor the battery exemption; a deep-Doze run
  showed schedules start and end on time without the exemption.
- On the Galaxy test phone a paused app was never covered, also on 1.6.0:
  Samsung publishes usage events about six seconds late, so the guard now
  reads back ten seconds.
- Play publishing: an R8 bundle with a build digit in `versionCode`, Play
  App Signing holding the existing release key, a separate upload key, and
  `posato-provisioning play` commands
  ([Google Play publishing](../development/google-play.md)).

## [2026-11-06] tooling | Retro ANDROID-003: phone network check, launcher starts, Play gotchas

- `posato-control doctor -t android` reports `android.network` from `dumpsys
  connectivity`, and `observe -t android --website` fails with
  `PRECONDITION_NOT_MET` when the device has no network other than a VPN,
  instead of reading every site as unreachable.
- `observe -t android --application` starts the resolved launcher activity
  with `am start`; `monkey` refuses to run on emulator images without
  physical keys.
- The Linux and Android feature map asks for app covering on the wired test
  phone after a `GuardService` change or for a release, because Samsung
  publishes resume events late; [Google Play publishing](../development/google-play.md)
  gains a Gotchas section.

## [2026-11-06] tooling | Play upload deadline scales with size

- `observed`: the first `play upload` of the 1.6.1 production candidate
  (6.4 MB bundle, 63.6 MB R8 mapping) stopped with `PLAY_UNREACHABLE`; the
  rerun succeeded. `inferred`: the mapping outlasted the fixed ten-minute
  upload deadline.
- Uploads now get ten minutes plus the time a 512 kbit/s uplink needs for
  their bytes; other requests keep 60 seconds
  ([Google Play publishing](../development/google-play.md)).

## [2026-11-13] release | Posato 1.6.0 closeout

- `observed`: iOS 1.6.0 (9) passed App Review and is released; the
  [`RELEASE-010` record](../tasks/executions/release-010-release-1-6.md) is
  done with the publication and the 1.5.2 to 1.6.0 in-app update.
- [Releasing](../development/releasing.md) step 9 deletes the release's
  clean clones and candidate folder after copying out cited runs, and the
  in-app update runs on a `primary`-line clone now that a `peer` golden VM
  is optional.

## [2026-11-16] decision | Release 1.7 composed with a calm history

- `user-confirmed`: release 1.7 delivers the calm history of scheduled
  pauses (`HISTORY-002`) and fixes the desktop write and expiry defects
  (`SESSION-012`, `SESSION-011`); `RELEASE-011` publishes Android on
  Google Play and GitHub Releases together again.

## [2026-11-16] maintenance | Public copy proofread, platform matrix dropped

- The English and Polish site pages, the README, the privacy policy, and
  the limits were proofread; Polish copy now names a workspace with the
  same word as the apps.
- `user-confirmed`: the platform matrix is removed from
  [limits and platforms](../product/limits-and-platforms.md) and from every
  page that linked it; the supported versions list stays. The apps take the
  Polish line from the site, and the privacy policy takes effect on
  November 6, 2026.

## [2026-12-03] fix | Break registration outside the compose lock (#236)

- `observed`: a Device Activity stop, or a start of a begun interval, can
  wait for the extension's callback; made under the compose
  lock, **Take a break** hung for 31 seconds. `SCHEDULE-008` makes no such
  call under the lock; the rule and its limits are in
  [iOS enforcement](topics/ios-enforcement.md).

## [2026-12-04] fix | Proxy relay capacity on the Mac (#235)

- `observed`: the helper's proxy relayed at most 64 connections and closed
  the next one without an answer. `MACOS-032` relays 512, answers `503` past
  them, and raises the helper's open-file limit; details in
  [macOS enforcement](topics/macos-enforcement.md).

## [2026-12-05] feature | Calm history of scheduled pauses (HISTORY-002)

- `user-confirmed`: each device records when a schedule's days, times, or
  on-off state last changed, and a run counts only if it started after
  that change; the history starts at the device's first check, with no
  catch-up. Details and limits in the
  [history decision](../product/history-decisions.md).
- `observed`: on Mac, Linux, Windows, and Android a 15-minute schedule
  read **Ran as planned** once the clock passed midnight; the test iPhone
  cannot move its clock from the driver, so its run waits for
  `RELEASE-011`.

## [2026-12-05] process | Tear down test state before the hand-over

- `observed`: after the `MACOS-032` merge babysit-pr removed the worktree, so
  removing the clone's iCloud workspace needed a new worktree, a build and a
  sync. `publish-row-pr` now tears down clones and device data before the
  hand-over, and names who sets the mirror row Done after a merge.

## [2026-12-05] fix | Desktop session writes on a busy database (SESSION-012)

- `observed`: a pause received through the folder could wait for **Retry**,
  and **End early** on a scheduled pause could leave a manual pause, because
  SQLite refuses a read-then-write transaction at once while another
  connection writes. `SESSION-012` makes the session reads pure, retries a
  refused session write once, and orders the two ends; details in
  [macOS enforcement](topics/macos-enforcement.md).

## [2026-12-05] fix | Helper expiry after a pause ends while Posato is closed (SESSION-011)

- `observed`: the shared session code acknowledged a helper's expiry only
  while its row was active, so a pause that ended while Posato was closed
  left the Linux and Windows helpers reporting it. `SESSION-011`
  acknowledges it once the ended session is cleared (idea 58 in
  [open questions](topics/mvp-open-questions.md)).

## [2026-12-05] process | Waits and moved clocks in verification

- `observed`: during the release 1.7 wave, verification agents sat idle for
  hours on waits that never reported, and a day-end check was planned
  around a real midnight. `verify-posato` now says how a wait ends and that
  time-dependent checks move the target's clock; the test iPhone's clock
  cannot be moved, so `RELEASE-011` takes the `HISTORY-002` iPhone run.

## [2026-12-05] process | verify-posato map reconciled with a live pass

- `observed`: a live pass on the Mac, Linux, and Windows clones, the
  Android emulator, and the test iPhone brought the feature map in line
  with the shipped behavior. Open harness gaps: `scrollTo` on Linux and
  Windows does not scroll (licenses), Escape does not go back on Windows,
  and there is still no command for the Linux helper status, a guest iCloud
  sign-out, or the many-tunnel relay check.

## [2026-12-05] tooling | Four posato-control gaps closed

- `observed`: `scrollTo` on Linux and Windows now turns the mouse wheel over
  the page's scroll pane, so `licenses.json` passes on both clones; setting
  the scroll bar's AT-SPI value instead crashed Posato's JVM in
  java-atk-wrapper. Escape went back on Windows in every run of this pass, so the map no
  longer sends Windows to the screen's Back. `linux check socket --line
  status` reads the Linux service's status, and `proxy-capacity` drives the
  `MACOS-032` relay-limit check in a Mac clone. The remaining harness gap
  is the guest iCloud sign-out.

## [2026-12-05] fix | Android About shows the installed version

- `observed`: About Posato on Android read the installed package's
  `versionName` nowhere and always said "Version unavailable".
  `ANDROID-004` makes the shared `applicationVersion()` composable so the
  Android actual reads it through `LocalContext`, and `licenses.json` now
  fails while About says "Version unavailable" on the Mac, Linux, Windows,
  and Android.

## [2026-12-05] release | DOCS-008: Posato 1.7 public packaging prepared

- The limits page, README, `posato.app`, privacy policy translations, App
  Store and Google Play text, update feed notes, and draft GitHub release
  notes describe the history of scheduled pauses and the 1.7 fixes in six
  languages, with History captured on the Mac and Android.
- `observed`: a History grid with weeks of recorded days can be captured
  without touching the database by moving a guest clock a week at a time
  (within the 7-day catch-up) and relaunching Posato after each move;
  ending a running scheduled pause early makes a ring. The iPhone cannot
  take part, because the driver cannot move its clock.
- `agent-delegated`: the App Store description now holds History inside
  Schedules and drops two sentences so German and French stay within 4,000
  characters; Play release notes live in `docs/store/<locale>/play/`.

## [2026-12-05] planning | Two verification driver gaps enter the backlog

Roadmap revision 48 adds `QUALITY-014` (sign a verification VM out of iCloud
and back in) and `QUALITY-015` (drive the Files picker on the test iPhone),
ideas 61 and 62, the driver gaps the verify-posato upkeep left open.

## [2026-12-06] release | Posato 1.7.0 closeout

- `observed`: Posato 1.7.0 was published on 2026-12-06; the
  [`RELEASE-011` record](../tasks/executions/release-011-release-1-7.md) is
  done with the publication and the 1.6.0 to 1.7.0 in-app update.
- `user-confirmed`: the closeout did not wait for App Review or Google Play
  review; iOS 1.7.0 (10) was `WAITING_FOR_REVIEW` with automatic release,
  and Play production 1070001 under review.
- Roadmap revision 49 adds `QUALITY-016` to `QUALITY-019` (ideas 63 to 66),
  four `posato-control` gaps the release worked around.

## [2026-12-06] tooling | Roadmap revision check in the quality gate

- `observed`: `verifyRoadmapRevision` in `quality` and `qualityLint` fails
  when the release roadmap changes against the merge base with `origin/main`
  without raising its revision, when the revision falls, or when it skips a
  number the prose does not name; #247 needed review to catch a missed bump.

## [2026-12-06] tooling | Verification runs outside the worktree

- `user-confirmed`: `posato-control` writes run directories to
  `$POSATO_RUNS_DIR`, otherwise `$XDG_STATE_HOME/posato/verification/runs`
  (`~/.local/state` when unset), shared by every worktree and clean clone, so
  cited evidence survives worktree removal after a merge. A macOS guest keeps
  its runs in its own checkout and the relay copies them to the host. The
  release closeout no longer copies runs out of clean clones.

## [2026-12-06] fix | Action feedback across the application

- `observed` (code reading): of 98 traced user actions, 43 showed progress,
  blocked a repeat press, and reported failure; 46 did so partly and 9 not
  at all. The [action feedback audit](topics/action-feedback-audit.md)
  records the findings and their resolution.
- `observed` (Tart VMs, Android emulator, iOS Simulator): the fix pull
  request adds a busy state to `PosatoButton`, draws the existing busy flags,
  stops discarding results, separates failure from cancel in pickers, and
  keeps Android requests through rotation. Fast local writes often finish
  before a snapshot can see their progress state.

## [2026-12-06] roadmap | Screen recording enters the backlog

Roadmap revision 50 adds `QUALITY-020` (idea 67): `posato-control` records
a short screen video on each target and copies files out of a macOS guest.

## [2026-12-06] tooling | iPhone clock, zone deletion check, no Console reset

- `observed` (test iPhone, iOS 26.5): `posato-control clock -t device`
  moves the clock through Settings > General > Date & Time and back to
  automatic time. Set Automatically stays enabled with Screen Time on and
  Posato authorized, so a History day can become final on the iPhone without
  a wait for midnight.
- `vm sync-fixture delete-zone` now accepts every stopped golden image of the
  driver, Linux and Windows included, and still refuses another clone or any
  running VM.
- `user-confirmed`: agents no longer ask the maintainer for a CloudKit
  Console reset. They run `vm sync-fixture delete-zone` first and reset the
  Development schema with `cktool` only when it cannot run.

## [2026-12-06] fix | One press links or removes with a long iCloud history

- `observed`: on the test account's long-history zone, `main` needed two
  iPhone presses to link (100 pages, then 112) and six on a Mac; the branch
  links in one press on both and removes in one press on the iPhone (a Mac
  removal took two presses in 1 of 4 runs, cause `open`), reading the
  history 100 changes per page and resuming from a stored position after a
  relaunch. See
  [cross-device synchronization](topics/cross-device-synchronization.md).

## [2026-12-07] tooling | Retro tooling: iPhone system log, zone history count, log checks

- `launch -t device --system-log` keeps the test iPhone's `Posato` and
  `cloudd` system log lines through pymobiledevice3, without root, and
  `logs -t device --system` reads them; `flow icloud` on a clone keeps the
  guest's unified log for Posato, its companion, and `cloudd`, since the
  application's own output was empty (`observed` 2026-12-07).
- `vm sync-fixture stats` counts what a fresh change token reads. CloudKit
  reports deletions to a fresh token: after two link and remove cycles the
  test zone read 7 deletions and no live record, up from 3 (`observed`
  2026-12-07). The ADR 0007 amendment now lists this read-only seam.
- `doctor -t device --udid` checks the named phone, which may be given by its
  hardware UDID; `verifyWikiLog` in `quality` checks each log heading, its
  body, and date order, and seven out-of-order entries moved to their dates.

## [2026-12-07] implementation | A new device joins a long iCloud history in pages of 100

- The applying change fetch reads up to 100 changes per page on iOS and the
  Mac companion, and the replica applies each page all or nothing with its
  token, in author-sequence order, since CloudKit shuffles a page's records
  (`observed`). A fresh test iPhone joined about 1,970 operations in 26 s
  instead of 2,239 s; the remaining per-page cost and the next step are in
  the cross-device synchronization topic and the
  [execution record](../tasks/executions/sync-fast-join.md).
## [2026-12-07] roadmap | Sync exchange latency enters the backlog

Roadmap revision 51 adds `SYNC-027` (idea 68): find what starts a sync
exchange between linked devices on each platform, decide whether the delays
seen on 2026-12-07 are a bug, and set an expected latency.

## [2026-12-07] implementation | Local edits and incoming pages stop reading the replica history

- The writer keeps the ADR 0006 reduction incrementally and the store trusts
  its last snapshot while a content summary in the state row matches
  (migration 19); every open still checks every row. A local edit costs
  about the same at 200 and 10,000 operations, and the local time per page
  of a fresh iPhone join stays flat. The ADR 0006 amendment is
  `user-confirmed` (2026-12-07) and in the ADR; see the
  [execution record](../tasks/executions/sync-bounded-join-phase-1.md) and
  the cross-device synchronization topic. The later phases (encrypted
  checkpoints with the writer's change token, then local compaction) stay
  proposed, `agent-delegated`, in the
  [design](../tasks/specifications/sync-bounded-join-design.md).

## [2026-12-07] maintenance | The iPhone system log reader cannot outlive its run

A `launch -t device --system-log` reader of 16:18 still ran at 23:19,
when the host load stood at 99-156 (`observed`; its share of that load is
`open`): no remaining state named it, so no `terminate` stopped it. Its
worktree and transcript were gone, so how its state was lost stays `open`.
The reader now ends itself after two hours, a launch that fails with any
error stops it, and the device's lifecycle commands stop each reader older
than a minute that no worktree's state names; see
`tools/posato-control/README.md`.

## [2026-12-07] implementation | A new device joins from an encrypted checkpoint

Bounded-join phase 2a: devices read checkpoints and join from the newest
valid one, falling back to the full walk; release builds do not write them
yet. On the test iPhone a join of about 3,000 records took 7.8 s instead of
33.4 s, and on a fresh Mac clone 19.8 s instead of 35.4 s. Device runs found
a mailbox delegate that dropped the lookup and a Mac page reread that
assumed a stable change order; both are fixed. See the
[execution record](../tasks/executions/sync-bounded-join-phase-2a.md) and
the cross-device synchronization topic. The ADR 0006 and 0007 checkpoint
amendments and the threat-model rows are `user-confirmed` under the
maintainer's overnight mandate, for morning review.

## [2026-12-08] implementation | Linked devices in use exchange within seconds

`SYNC-027` (idea 68): the 2026-12-07 delays were by design, since nothing
told a device that another had written and it waited for its own next
trigger (up to 30 minutes on a resident Mac, until reopened on an iPhone).
A live device, an application in the front or a resident desktop, now
checks the workspace every 10 s after a pass that exchanged, quietly and
without shortening the retry series. Folder runs between a Mac clone and
an Android emulator took 5 to 17 s including the relay; an idle iCloud
check on the Mac costs four companion requests. CloudKit push stays open,
and the iPhone legs wait for UI automation on the test iPhone. ADR 0009 D4
and ADR 0010 are amended under the maintainer's overnight mandate, for
morning review. See the
[execution record](../tasks/executions/sync-027-exchange-latency.md).
## [2026-12-08] implementation | Devices write checkpoints, gated until 1.9.0

Bounded-join phase 2b: iOS and the Mac write checkpoints from the ordinary
exchange, at most once per UTC day and only when due, retire their own
earlier incarnations, and prune at seal. A release gate keeps writing off
until 1.9.0, so 1.8.0 ships the reader alone. A fresh Mac clone joined in
9.1 s instead of 19.8 s. The iPhone device legs are still open: the test
iPhone's UI automation would not start. See the
[execution record](../tasks/executions/sync-bounded-join-phase-2b.md) and
the cross-device synchronization topic. The ADR 0006 and 0007 phase 2b text
is `user-confirmed` under the maintainer's overnight mandate, for morning
review.

## [2026-12-08] implementation | Devices compact their replica locally

Bounded-join phase 3: after a completed pass a device replaces the stored
rows its state covers, older than 8 days, with one authenticated local
base; the iCloud zone keeps every bundle. A writer open on the JVM took
4-5 ms instead of 76 ms (10,000 operations) and 209 ms (30,000). A
compacted Mac clone kept syncing both ways with the test iPhone after a
relaunch, and the iPhone joined it fresh. See the
[execution record](../tasks/executions/sync-bounded-join-phase-3.md) and
the cross-device synchronization topic. The ADR 0006 local compaction
amendment is `user-confirmed` under the maintainer's overnight mandate,
for morning review.

## [2026-12-08] decision | Maintainer confirms the overnight sync decisions; push sync enters the backlog

The maintainer confirmed every decision taken under the overnight mandate of
2026-12-07 and 2026-12-08: bounded join phases 2a, 2b, and 3, and
`SYNC-027`. The provenance labels in ADR 0006, 0007, 0009, and 0010, the
Apple MVP threat model, the cross-device synchronization topic, the idea
queue, and the task records now say so instead of "for morning review".
Roadmap revision 53 adds idea 69 and the `SYNC-028` backlog row: `SYNC-027`
keeps its 10-second change check, and push-driven exchange through CloudKit
subscriptions is a later decision.

## [2026-12-08] decision | Release 1.8 composed: faster and steadier sync

Roadmap revision 54 composes release 1.8 from the work merged since 1.7.0
(`user-confirmed`): `SYNC-029` records the bounded join (#258, #260, #261,
#263, #265), `SYNC-027` moves from the backlog, `DESIGN-006` records the
action feedback (#253), and `IOS-008` and `SYNC-022` close as delivered by
#256. `DOCS-009` and `RELEASE-012` complete the release, and the
composition freezes. Ideas 34 and 35 now name their answers. Adding the
1.8 option to the mirror's Release field through the API kept every option
and item value when each existing option was passed with its id.

## [2026-12-08] decision | The `mandate-accepted` provenance label and its check

`user-confirmed` (2026-12-08): AGENTS.md gains the `mandate-accepted` label
for text the coordinator accepts under an explicit maintainer mandate that
authorizes accepting authority text. It names the mandate date and becomes
`user-confirmed` when the maintainer confirms it. On 2026-12-07 such text
was labelled `user-confirmed` "for morning review", and a reviewer blocked a
pull request over it. `verifyMandateProvenance`, part of `quality`, now
fails on a `user-confirmed` label with mandate wording but no dated
maintainer confirmation, and on a `mandate-accepted` label without a date,
in the ADRs, product and security documents, `DESIGN.md`, and wiki topics.
It found three September labels from the delegated night mandate of
2026-09-26 (`NOTIFY-001` and `ONBOARDING-004` in `DESIGN.md`, and the
`SCHEDULE-001` product decisions) without a recorded confirmation of the
decisions themselves; the maintainer confirmed all three on 2026-12-08, so
they now read `user-confirmed` with that date. The unattended verification guide now
pairs the test iPhone with one Mac VM for iCloud, never two Macs.

## [2026-12-08] release | DOCS-009: Posato 1.8 public packaging prepared

- The limits page, README, `posato.app`, privacy policy, App Store What's
  New, Google Play release notes, update feed notes, and draft GitHub
  release notes describe faster sync, quick joins on a long history, and
  the action feedback in six languages, with no new media.
- `inferred`: bounded join phase 3 (local compaction) made the privacy
  policy's statement that earlier entries stay untrue; the policy now says a
  device can replace older synchronized changes with a summary that leaves
  out deleted sets' websites and sessions about a month old.
- `agent-delegated`: the App Store and Play descriptions stay at 1.7 (no
  claim changed); release notes claim the stores only after review.

## [2026-12-09] tooling | Guest text recognition reads small frames

- `observed`: on a macOS 27.0.1 host the recognizer behind `vm text`,
  `vm install`, and `vm prompt` returned no line for the `ventura`
  golden's 1440 x 900 frames, while a doubled copy of the same frame read
  normally. The bridge now doubles frames narrower than 2000 pixels before
  recognition and keeps the boxes in the original frame's coordinates.

## [2026-12-09] tooling | Release 1.8 retro: driver guards

- `posato-control` refuses every command that creates or drives a guest or a
  device in the primary checkout of a repository with linked worktrees
  (`MAIN_CHECKOUT_REFUSED`); `doctor`, `build`, `artifacts`, `pr-evidence`,
  and the read-only `cleanup`, `devices list`, and `vm leases` still run
  there, and `POSATO_ALLOW_MAIN_CHECKOUT=1` overrides it.
- `observed` (release 1.8 runs): XCTest reports "Timed out while enabling
  automation mode" 60 s after its runner starts, so the 60 s probe limit cut
  it off. The `device.automation` probe now waits up to 120 s and keeps the
  partial xcodebuild log on a timeout.
- The release route merges a pull request only after its checks finish.

## [2026-12-09] release | Posato 1.8.0 closeout

- `observed`: Posato 1.8.0 was published on 2026-12-09; the
  [`RELEASE-012` record](../tasks/executions/release-012-release-1-8.md) is
  done with the matrix, the 1.7.0 to 1.8.0 in-app update, Play production
  1080001, and iOS 1.8.0 (11) `WAITING_FOR_REVIEW` with automatic release.
- `observed`: on development builds of R (the 1.8.0 source), a device
  joined a 3,052-change iCloud Development zone from a checkpoint sealed by
  the verification fixture in 36 s on the Mac and 8.2 s on the iPhone; the
  app's checkpoint writer stayed gated (`GATED allowed=false`), and the Mac
  release build kept `sync_replica_base` empty. One press removed the
  workspace on the iPhone and on the Mac. The release candidates were not
  run against iCloud.

## [2026-12-09] roadmap | Verification-driver gaps from release 1.8 enter the backlog

Roadmap revision 55 adds `QUALITY-021` to `QUALITY-028` (ideas 70 to 77):
the Windows golden's upkeep and its slow commands, the Linux chooser on
AT-SPI, the Mac clone lifecycle, the iCloud and database evidence commands,
the `iosSwiftTest` hang under host load, the release matrix's disk
footprint, and the three driver gaps of PR #269. `QUALITY-019` gains
`RELEASE-012` as an origin.

## [2026-12-10] roadmap | CloudKit push and checkpoint writing start ahead of release 1.9

Roadmap revision 56 starts two rows outside a release for 1.9
(`user-confirmed`): `SYNC-028` (idea 69) becomes delivery after a
feasibility spike, so that an in-use iPhone or Mac receives a change within
seconds without opening Posato, with a new Mac process that holds only the
iCloud and push entitlements; `SYNC-030` turns on checkpoint writing and
runs the iPhone legs phase 2b could not.

## [2026-12-10] task | SYNC-030: checkpoint writing turns on with 1.9.0

On the test iPhone and Mac clones, builds at a local 1.9.0 wrote
checkpoints without the verification switch, from a compacted Mac replica
and from an iPhone upgraded from 1.8.0; fresh devices and a `v1.8.0` build
joined from them, and a linked 1.8.0 device kept receiving and authoring.
No defect; 1.9.0 needs only its version and a release note for devices on
1.7.x or earlier. The phase 2b iPhone legs had already passed on #263; the
sync topic said open.

## [2026-12-10] task | SYNC-028: push notices of a pause on another device

A silent CloudKit push did not wake a suspended iPhone and reached no Mac
clone, so the row became a visible notice on the iPhone for a pause
started or ended early elsewhere, from a content-free signal record in a
zone per kind and a zone subscription; the gate passed in about a second
with Posato suspended or not running. Query subscriptions sent no push, and
a registration before notification permission gets no token. The Mac
stays on polling; ADR, privacy, and threat-model texts await the
maintainer.

## [2026-12-10] task | MACOS-025: the Mac helper replaces a running pause in place

A set edit during a manual pause on the Mac no longer clears the helper and
applies again: the helper takes the new websites on its live listener
through a helper-only Replace, and `proxy-gap` saw no reading with the proxy
off where the base build left it off for about 0.28 s and loaded the
blocked page. The maintainer confirmed the ADR 0004 amendment and the threat-model
note. The macOS enforcement topic, idea 25, and the
pause-sets decisions record it.

## [2026-12-10] discovery | Allowlist pauses and daily budgets measured on Windows

`PLATFORM-006` (roadmap revision 58, idea 78) measured in a Windows 11
guest that a local resolver behind one NRPT rule for `.` blocks every name
outside an allowlist in Chrome, Edge, and Firefox and restores at once,
that an IP-literal secure DNS server bypasses it until a browser policy
turns secure DNS off at the next restart, that URL policies block Shorts
addresses but not Shorts opened inside YouTube and label the browser as
managed, that foreground time is measurable from the user's session, and
that an unlock window leaves open connections open. The Linux leg was
blocked by the disk reserve. The proposal and open questions are in
`topics/allowlist-and-daily-budgets.md`.

## [2026-12-10] discovery | Allowlist pauses and daily budgets measured on Linux

The Linux leg of `PLATFORM-006` ran in a later run. In an Ubuntu
24.04 X11 guest a runtime `systemd-resolved` drop-in (`DNS=` with
`Domains=~.`) sent every name to the helper's resolver with no parallel
query to the link's server; lookups fail closed if the resolver stops, and
the drop-in is gone after a reboot. Chrome on Linux reads a changed policy
file within seconds, unlike on Windows; ending TCP connections with `ss -K`
bounded reachability after an unlock window to between 40 and 70 s in one
trial; and the
active window's process is measurable each second on X11. GNOME on Wayland
is not measurable on this host, which has no GNOME golden.

## [2026-12-11] roadmap | A local resolver on Linux and Windows and subdomain matching start ahead of release 1.9

Revision 60 starts `PLATFORM-007` (Linux and Windows move website blocking
to a local resolver in the helper, as the base for allowlist pauses and
daily budgets) and `TARGETS-014` (a paused website covers its subdomains on
the Mac and Android). The allowlist topic records the maintainer's
decisions for the resolver base and the test iPhone observation that
Screen Time already blocks unlisted subdomains.

## [2026-12-11] decision | A paused website covers its subdomains on the Mac and Android

`TARGETS-014` makes the macOS helper's proxy and Android's VPN treat a
listed host and its `www` name as one website that also covers every name
below it, as Screen Time already does on the iPhone; a listed subdomain
never covers its parent, and suffix siblings stay open. The ADR 0005
amendment records the rule, how window rules of several covering entries
combine, and the residuals: a person's own proxy exception for one
subdomain, the device-wide reach of a listed parent outside browsers, and a
listed public suffix. Linux and Windows follow in `PLATFORM-007`.

## [2026-12-11] docs | Tidy the wording of records and ideas

`AGENTS.md` asks records to name blockers by cause and error code and ideas
to use Posato's own terms. A few execution records, wiki pages, idea 4, and
`RESEARCH-001` (roadmap revision 61) follow it.
## [2026-12-11] decision | Linux and Windows block subdomains through a local resolver

`PLATFORM-007` adds a resolver to the Linux and Windows pausing services and
routes names to it during a pause (a runtime `systemd-resolved` drop-in, a
volatile NRPT rule), keeping `/etc/hosts` and the WFP filters as a second
layer. The ADR 0010 amendment, the threat model, the privacy policy, and
the limits page describe it; the allowlist topic keeps the guest results.

## [2026-12-12] docs | Pause sets follow the subdomain rule

The pause-set decisions now describe a website with its `www` form and its
subdomains, and a subdomain's window follows every entry that covers it
(`TARGETS-014`). The browser pause-page check in `verify-posato` waits for
the text before its line break.

## [2026-12-12] fix | Bottom tab labels stay on one line

On a narrow iPhone the Polish **Harmonogramy** tab label broke mid-word onto
a second line and rose out of line with the other tabs. A bottom tab label is
now one line that shrinks in half-point steps down to labelSmall's size and
only then ends in an ellipsis (`observed` on an iPhone 13 mini Simulator in
all six languages, at the default and the largest text size). Compose's
step-based auto-size did not shrink an ellipsized line on iOS and laid the
text out without the style's line height (`observed`), so the item measures
the unbroken line itself and keeps the line height.

## [2026-12-12] decision | A daily budget for websites starts for release 1.9

Roadmap revision 62 starts `TARGETS-015`, the daily budget of unlocks for
websites, after the maintainer accepted a clickable mock-up. The
allowlist topic records the decided rules: whole windows, renewal at
midnight, one allowance shared by devices, and either a budget or "Open
briefly" on a website.

## [2026-12-12] feature | Daily limits for websites

`TARGETS-015` lets a website in a pause set carry a daily limit, opened in
5, 10, or 15 minute windows from Session during a pause, shared by the
person's devices and renewed at midnight. The pause-set rules, ADR 0006
kinds 23-25, the helper and page amendments, the privacy policy, and asset
`A-11` record it; the allowlist topic keeps the measured reachability after
a window closes on each platform.

## [2026-12-15] plan | Roadmap revision 63: release 1.9 is composed

Roadmap revision 63 composes release 1.9 (`user-confirmed`): the seven rows
started ahead of it close as delivered, `SYNC-030` (#278), `SYNC-028`
(#279), `PLATFORM-006` (#280, #281), `MACOS-025` (#282), `TARGETS-014`
(#284), `PLATFORM-007` (#286), and `TARGETS-015` (#289); `QUALITY-025` and
`QUALITY-019` join from the backlog for the release verification;
`DOCS-010` and `RELEASE-013` complete the release, and the composition
freezes.

## [2026-12-15] plan | Roadmap revision 64: release 1.9 adds in-product help and announcements

Roadmap revision 64 revises the frozen release 1.9 (`user-confirmed`) so that
new features are found: `HELP-001` sets one source for the FAQ of the
application and `posato.app` and the guide lists per platform, `QUALITY-029`
generates the guide screenshots on all five platforms, `HELP-002` publishes
`/help` and a blog, `HELP-003` brings the FAQ, a "What's new" sheet, and "?"
entry points into the application, `HELP-004` writes the content in every
shipped language, and `DESIGN-007` adds a visible menu button on a website
row after its mock-up is accepted. Ideas 79 and 80 record them; `DOCS-010`
and `RELEASE-013` move to waves 4 and 5.

## [2026-12-15] tooling | Guide screenshots from posato-control

`QUALITY-029` adds `posato-control guide capture`. It reads a help guide's
platform file in the `HELP-001` format, runs each screen's setup in English,
launches Posato again in each shipped language, and writes one image per
screen with numbered tap markers at the bounds of the elements the guide
names. `launch --language` now sets the language on every target, Linux and
Windows through the JVM locale. `flow set` on a set that exists adds only
the websites it lacks, so a guide can repeat its set with a daily limit.
`DESIGN.md` now sets the markers' style, the brand board's Clay with a
white edge (`mandate-accepted`, mandate 2026-12-15).

## [2026-12-15] tooling | The macOS helper is addressed by name on a release build

`QUALITY-019`: `posato-control` resolves a process name that several
processes share to the one that owns a visible window, so `--process
PosatoMacOSHelper` reaches the application picker while the session helper
runs beside it. On a notarized candidate in a Tart clone the picker was
refused before the change and driven by name after it; idea 66 is resolved.
## [2026-12-15] plan | Roadmap revision 65: help on posato.app is organized by topic; HELP-001 starts

Roadmap revision 65 replaces the platform-first help structure of revision
64 with the topic-first one the maintainer accepted after a clickable
mock-up (`user-confirmed`): topic categories with a row of five platform
tiles, a guide written once with a block per platform that builds a
platform-neutral page and a variant per system, platform hubs, and one FAQ
grouped by topic and bundled in the application. The `HELP-001` and
`HELP-002` outcomes, the coverage matrix, and idea 79 follow it.
`HELP-001` then defines the help source in `docs/help/`: a guide is an
`index.md` plus one file per system, whose screens name English setup
commands, reach steps by element id, and tap markers by element, so one
list serves screenshots in every language. The maintainer accepted the
help product page with its corrected lists, and the four design additions
for the help pages, the FAQ screen, the "What's new" sheet, and the "?"
icon, which now stand in `DESIGN.md` (`user-confirmed`).

## [2026-12-15] content | Help content and the 1.9 What's new in six languages

`HELP-004` writes the help that `HELP-002` and `HELP-003` build from: 27
FAQ entries, 24 shared guides with a file per system, 10 platform-only
topics, and What's new for 1.9, in English and in Polish, German, French,
Spanish, and Portuguese, which `verifyEnglishText` now accepts under
`docs/help/<code>/`. `guide capture` took the guide screens on the test
iPhone in English and Polish, and two guides on the Android emulator,
which other runs shared. Screens whose
controls have no element id, or whose state no command reaches, stay
listed as gaps in their platform files. The code showed that the Mac has
an **Open Posato at login** switch, so the help product page's
`keep-running` difference now says so (`user-confirmed`).

## [2026-12-15] tooling | Release evidence commands for iCloud and checkpoints

`QUALITY-025` fixes four driver gaps that `RELEASE-012` worked around.
`db query` reads `sync_replica_checkpoint`: the statement runs inside a
temporary view and each BLOB comes back as its literal (`X'0A1B'`), where the
guest's `sqlite3` printed raw bytes that failed the command. `vm sync-fixture` names a missing or stopped
clone (`VM_UNAVAILABLE`) instead of a guest that is not signed in.
`flow icloud link|remove` drives the test iPhone too, opening the iCloud row
that every launch collapses and confirming the removal alert by its title,
with the protected-fixture guard of a Mac removal. A `launch -t device`
without `--system-log` keeps the running system log reader. See
`tools/posato-control/README.md`.

## [2026-12-15] design | Every website row has a menu button

`DESIGN-007` ends every website row in a set's Websites tab with ⋯ on all
five platforms, as the mock-up the maintainer accepted showed
(`user-confirmed`). On the iPhone it is the system menu, an exception to
the swipe-only rule for website rows that `DESIGN.md` now records. The
button has the id `targets_website_menu` everywhere. Two findings for
later rows: on a desktop verification host an icon button's id and its
icon's description merge into one string unless the label sits on the
button as text, and the iOS Daily limit and Open briefly dialogs are
centered alerts where `DESIGN.md` describes the system sheet.
## [2026-12-15] implementation | posato.app builds its help pages and blog from their sources

`HELP-002`: the site reads `docs/help` at build time and makes the help
home, topic pages, guide pages with a variant per system, platform hubs,
and the FAQ, in each language whose help directory exists. A screenshot
not taken yet shows a placeholder and a guide not written yet gets no
link, so `HELP-004` and `QUALITY-029` fill the pages in without a site
change, while a partial translation stops the build. `/blog/` holds the
1.8 and 1.9 posts in every shipped language; a post appears once
`Version.xcconfig` reaches its version.

## [2026-12-15] implementation | German and French tell a break from a pause; the iPhone picker speaks every language

German and French named a break with the same word as a pause, so **End
break** and **End pause** read the same in German and almost the same in
French. Both catalogs, website pages, and store descriptions now give a break its own
word (`mandate-accepted`, mandate 2026-12-15). The iPhone application
picker's Cancel, Save, and selection count were literal English strings in
Swift; they now come from each language's `Localizable.strings`.

## [2026-12-15] design | DESIGN-008: the iOS rule choices open as the system sheet

On the iPhone, **Open briefly…** and **Daily limit…** open the system sheet
with a grabber and medium and large detents, through a new `PosatoSheet`
that stays a dialog on Android and the computers. A second Compose view
controller draws the sheet with the theme of the screen below. Compose takes
every drag inside a scrolling column, so the content scrolls only when it
overflows; otherwise a drag on it pulls the sheet down (`observed`).
`posato-control` gains the iOS action `swipeDown` to drive that.
## [2026-12-15] plan | Roadmap revision 66: the iOS rule sheet and the guide screenshot gaps

Roadmap revision 66 adds two rows to the frozen release 1.9
(`user-confirmed`). `DESIGN-008`, in wave 3, opens the "Open briefly…" and
"Daily limit…" choices of a website row on iOS as the system sheet that
`DESIGN.md` names, in place of the centered dialog that `DESIGN-007` (#297)
found. `QUALITY-030`, in wave 4, adds the element ids and driver commands
that the 61 guide screens `HELP-004` (#298) could not capture need, and fixes
the three driver faults it found. `DOCS-010` and `RELEASE-013` wait for both
and move to waves 5 and 6.
## [2026-12-16] tooling | Guide screenshots reach every screen they can

`QUALITY-030` gives Session's sync row, the This Mac row, its password
switch, **Pause notifications**, and the pause sets menus element ids, and
the guides reach their screens through them. `flow folder link --clear`
starts each folder guide from a new workspace, and on the iPhone `link`
chooses the folder in the Files picker. `flow schedule --start-in` and
`--await-start` start a scheduled pause during a guide's setup, and
`build --update-feed` shows the Mac's Updates section. Windows `launch`
turns OneDrive off in the clone, so its backup reminder no longer covers
the window. Three Mac screens stay gaps (`observed`). "Restrictions need
attention." needs a failed apply, which only a host command causes. The
This Mac options for removal and for starting without the password sit
below the window edge, and in the guest `scrollTo` does not move the
Session page; only the host's `vm scroll` does.

## [2026-12-16] implementation | Help inside the application

`HELP-003`: the application bundles `docs/help` at build time, with
English where a translation has none, and shows the FAQ under About
Posato, a "What's new" sheet once per version, and a "?" that opens the
guide for the running system on posato.app. The version last shown stays
in one local table, never synchronized. A new installation records its
version during setup and sees no sheet. Decisions under the mandate of
2026-12-15 are in the execution record. On Linux and Windows the driver
now reads an icon button's id from its description.

## [2026-12-16] plan | Roadmap revision 67: the guide screenshots in the repository

Roadmap revision 67 adds `QUALITY-031` to the frozen release 1.9
(`user-confirmed`). The guides on `posato.app` still show "Screenshot coming
soon": `QUALITY-029` delivered `guide capture`, `HELP-004` kept its images
outside the repository, and `QUALITY-030` makes the remaining screens
reachable, but no row committed the images. `QUALITY-031`, in wave 5, takes
every guide and blog screen on all five platforms in all six shipped
languages, shrinks the images without loss, and commits them under
`docs/help/screenshots/`. A row cannot depend on another row in its own
wave, so `DOCS-010`, which links the guides, moves to wave 6 and
`RELEASE-013` to wave 7.

## [2026-12-16] verification | QUALITY-031: the guide and blog images in the repository

`QUALITY-031` commits 1,080 guide and blog images, one for each declared
screen without a `gap`, on five platforms in six languages, shrunk without
loss. Only `website-still-opens/mac` still shows the placeholder on the site.
Capturing them found scroll faults in the driver on four targets. On the
Mac, the guest's wheel went to a point another window covered. On Linux and
Windows, `scrollTo` stopped with the element cut off at the window's foot.
On the iPhone, `scrollTo` stopped with the element half under the tab bar.
Each failed before its fix and passes after it. The Mac correction is in
[macOS enforcement](topics/macos-enforcement.md), under "Driving".

## [2026-12-16] fix | A website's name keeps one line on Session

On Session, the rows of "Open briefly" windows and daily limits placed a
website's name beside its status. A status that filled most of the row, such
as the French or Spanish daily-limit text while a window is open, or a
shorter one at a larger text size, left the name a column a few letters
wide, and the name broke inside the word ("exa", "mpl", "e.co"). Both rows
now share one layout: the status sits beside the name when both fit on one
line, and below it otherwise. A name that fits the row keeps one line. A name
wider than the whole row wraps at the row's width instead of being cut short,
so two long names that differ only at the end stay apart before a choice
spends a daily limit. The layout is common code, shared by every platform.

## [2026-12-17] decision | The blog in DESIGN.md, and a "?" on more screens

`DESIGN.md` gains "posato.app blog", which records the blog as `HELP-002`
built it: the post list, the post page, and the screenshots, which sit
outlined without a device frame (`user-confirmed`). The maintainer also
confirmed the two `QUALITY-031` decisions: guide and blog images are taken
in the light appearance, and the schedule guides use a Work set. Roadmap
revision 68 adds the `HELP-005` backlog row (idea 81) for a "?" on
Schedules, a set's Apps tab, and the sync rows on Session.

## [2026-12-17] maintenance | "At a time" in Polish, and a dead blog rule

The Polish daily limit copy used a word for "at a time" that also reads as
"simultaneously". The 1.9 post, the 1.9 what's new entry, and the daily
limit guide now say "each time" in Polish, the wording the maintainer chose
(`user-confirmed`). Other uses of the same word mean "at once" and stay.
The site drops the 22-pixel size on blog list titles, which the
information page heading rule always overrode, so the list keeps its
rendered 26 to 32 pixels.
## [2026-12-17] release | DOCS-010: Posato 1.9 public packaging prepared

- The README, `posato.app`, the limits pages, the store What's New and
  Play release notes, the update feed notes, and the draft GitHub release
  notes describe daily limits, subdomains, the iPhone's push notice,
  steadier Mac pauses, and help in six languages, and link the 1.9 blog
  post and the guides. The README and site show the blog's daily-limit
  screenshots; the translated privacy pages gain the `SYNC-028` changes.
- `inferred`: a person cannot tell the 1.9 checkpoint join from the 1.8
  join, so the texts claim only its update limit for devices on 1.7.
- `open`: the site has no version gate for the home page, the limits
  page, or the README, so the packaging waits for `RELEASE-013` unless the
  maintainer accepts an early merge, as for 1.5 to 1.8.

## [2026-12-17] release | Posato 1.9.0 closeout

- `observed`: Posato 1.9.0 was published on 2026-12-17; the
  [`RELEASE-013` record](../tasks/executions/release-013-release-1-9.md) is
  done with the full matrix, the 1.8.0 to 1.9.0 in-app update, Play
  production 1090001, and iOS 1.9.0 (12) `WAITING_FOR_REVIEW` with
  automatic release.
- `observed`: on development builds, a 1.9.0 device wrote a checkpoint
  and a fresh 1.9.0 device joined from it (`merged=true`), in both
  directions between the test iPhone and a Mac clone; a 1.8.0 device
  passed over a 1.9 checkpoint and joined by reading the changes, as the
  `TARGETS-015` amendment of ADR 0006 allows, so the `SYNC-030` promise of
  a 1.8.0 checkpoint join was corrected.
- `observed`: Cloudflare Pages skips a production build when a merge
  changes no watched path, so the release merge left the site on 1.8 until
  a production deployment of `main` was created.
- `open`: whether a checkpoint should claim only the kinds it holds, and
  backlog rows for the verification-driver gaps the record lists.

## [2026-12-17] roadmap | Release 1.9 gaps and guardrails enter the backlog

Roadmap revision 70 adds `QUALITY-032` (idea 82), the verification-driver
gaps that `RELEASE-013` worked around; `WEB-003` (idea 83), a production
build of `posato.app` on every release merge; and `QUALITY-033` (idea 84),
the guardrails from the 1.9 retrospective. `QUALITY-023` gains
`RELEASE-013` as an origin. The open question of the 1.9.0 closeout,
whether a checkpoint should claim only the kinds it holds, is closed: the
maintainer declined it (idea 85, `user-confirmed` 2026-12-17).

## [2026-12-18] design | Shared posato.app layout

[DESIGN.md](../../DESIGN.md#posatoapp-website) records the site layout.
The six home pages share the demo and download layout, three illustrated
steps, expandable features and installation instructions. A light privacy
section leads into help and a short linked limits summary. The footer groups
language links under the current language. The header and footer mark the
current page, and installation rows stack system requirements on phones.
The reading pages share responsive navigation for guides, FAQ sections,
limits and privacy. Blog posts link to adjacent releases, and Support
separates the contact channels.

## [2026-12-19] fix | iPhone Screen Time request after App Review 5.1.1(iv)

App Review rejected iOS 1.9.0 because the message before the Screen Time
request said **Allow Screen Time access** and offered **Not now**. On iPhone
and iPad the onboarding step now has one action, **Continue**, which always
opens the system request and moves on after it answers; the Schedules
Screen Time card asks with **Continue** as well. [DESIGN.md](../../DESIGN.md#first-install-onboarding)
records the rule, and the help pages and iPhone scenarios follow it.

## [2026-12-23] docs | README says what Posato is first

- `user-confirmed`: under the product line, the README now opens with "A
  free, open-source website and app blocker for Mac, iPhone, Windows, Linux,
  and Android. No account needed."; the product line stays.
