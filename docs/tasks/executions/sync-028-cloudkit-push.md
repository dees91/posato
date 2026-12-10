# Execution: `SYNC-028`

- **Brief:** [`../specifications/sync-028-cloudkit-push.md`](../specifications/sync-028-cloudkit-push.md)
- **Status:** `review` (redirected 2026-12-10: visible push on the iPhone,
  Mac on polling; gate passed the same day)
- **Review tier:** high-risk
- **Implementer:** agent
- **Reviewer:** independent agent (completed-change review, 2026-12-10)
- **Branch:** `sync-028-cloudkit-push`
- **Updated:** 2026-12-10

## Plan

0. Provisioning (`tools/posato-provisioning`, extended): a `capabilities
   ensure <app-id> push` command enables `PUSH_NOTIFICATIONS` on
   `app.posato.ios` and on the App ID the Mac listener signs with; profiles
   are regenerated with `profiles ensure --replace`. `observed`: the App
   Store Connect API cannot associate an iCloud container with a new App ID,
   and `app.posato.macos.sync` and `app.posato.macos` already carry
   `iCloud.app.posato.sync`. The listener therefore signs under
   `app.posato.macos.sync` with its own bundle, code identifier, and a
   reduced entitlement set; a dedicated App ID needs one portal step by the
   maintainer and stays a follow-up.
1. Spike (gate). iOS: `aps-environment`, `remote-notification` background
   mode, an app delegate that registers for remote notifications and saves a
   `CKRecordZoneSubscription` on `PosatoSyncV1` with
   `shouldSendContentAvailable`, and a push handler that runs one quiet pass
   and calls the completion handler only after it ends. Mac: a minimal
   `LSUIElement` Swift app with the container and push entitlements only,
   which registers and logs each push. Measure on the test iPhone plus one
   primary clone: Mac start/end -> backgrounded iPhone applies (system log
   timestamps, `observe-blocking-ios.json`); iPhone change -> listener push
   timestamp in the guest; whether the writer gets its own push. Record each
   risk with its label; stop a platform that fails and report.
2. iOS product: the delegate and subscription above, the push handler as
   `AppleSync.onPush()` (a quiet pass awaited like a **Sync now** press,
   ending with the session settled), subscription save through the
   CloudKit mailbox provider under the ADR 0007 binding pre/postflight, once
   per process after a completed pass.
3. Mac product: `PosatoMacOSPush.app` as a second executable of the
   `macosSyncCompanion` package, embedded at
   `Contents/Helpers/PosatoMacOSPush.app`; it writes one byte per CloudKit
   push to stdout and exits when stdin closes. The JVM verifies its
   signature like the companion, runs it while resident, restarts it with a
   backoff, and turns each byte into a quiet pass. The companion gains one
   operation that saves the zone subscription under the binding checks.
   Packaging signs it in development and Developer ID builds and its checks
   refuse an entitlement other than container, CloudKit service, and
   `aps-environment`.
4. Polling: unchanged (see review finding 4); the 15-minute check after a
   retry series stays the fallback. Folder sync unchanged.
5. Notifications: no remote alert. The `NOTIFY-001` local notices already
   announce a pause started elsewhere and its end; a push only makes them
   arrive sooner.
6. `posato-control` and `verify-posato`: whatever the spike needs to send
   Posato to the background, read push arrival, and time it; the sync
   feature map gains the push recipe.
7. ADR 0007 amendment, ADR 0009 note, sync wiki topic, idea 69 answer, one
   wiki-log entry at closeout.

## High-risk plan review

- **Verdict:** changes-required (independent agent, 2026-12-10), resolved
  below before implementation.
- **Critical or Required findings and resolutions:**
  1. A push may wake an iPhone process with no UI and so no sync runtime.
     The runtime moves to a process-wide holder the app delegate reaches
     without a scene; the spike measures a warm (suspended) and a cold
     (purged, not swiped away) wake. A swiped-away app gets no silent push
     (`source-claim`, Apple).
  2. The push handler races its pass against a 25 s deadline and answers
     the completion handler with new data, no data, or failed, whichever
     comes first; an unfinished retry falls to the next opportunity.
  3. One constant subscription ID (`posato-sync-v1-zone`) for the whole
     account, saved idempotently after every link and once per process;
     removal never deletes it.
  4. Step 4 changes: the `SYNC-027` 10 s live check stays. A push channel
     that silently dies (environment mismatch, lost zone, throttling)
     would otherwise turn 10 s into 15 minutes unnoticed; relaxing needs
     field data on delivery and is left as a follow-up. Push adds the paths
     the live check cannot reach (a backgrounded iPhone) and shortens the
     Mac's.
  5. The spike checks that an idle pass writes nothing to CloudKit and that
     one change causes a bounded number of passes on each side.
  6. The Mac is measured with the product bundle, identifier, signing, and
     JVM launch, not only a standalone probe; the package check pins the
     exact entitlement set (application and team identifiers, container,
     CloudKit service, `aps-environment` with the value per build). The
     Developer ID profile is regenerated after the development spike
     passes, and one Developer ID build runs in a VM if a Production
     writer can be arranged unattended; otherwise that leg is recorded
     `open` with the reason.
  7. `AC-04` gets a run with the listener stopped in the clone: the Mac
     still converges through the 10 s check.
- **Recommended, taken:** several timed samples per direction with their
  spread; a capped listener restart backoff that stops after repeated
  failures; a locked-phone push that fails cleanly. **Optional, taken:**
  the listener exposes no operation and reads stdin only to notice its
  parent's exit, so a forged byte can only start an extra pass.

## Spike result (2026-12-10)

Setup: test iPhone (iOS 26.5.2, debug build, Background App Refresh
`available`, Low Power Mode off, on the charger, unlocked) and one primary
Tart clone of the development package, both linked to the test Apple
Account's workspace; Development CloudKit environment and APNs sandbox.
The subscription `posato-sync-v1-zone` was saved by the Mac listener and
again by two spike bundles (`observed`: each save succeeded).

1. **Silent push wakes a backgrounded iPhone: fails.** With Posato in the
   front, each Mac write reached the iPhone as a push 1 to 2 s later, and the
   pass the push started answered `NewData` about 1 s after that (three
   pushes for a set edit at 14:43:45 to 14:43:51, one for a pause start at
   14:44:59; `observed`). With Posato suspended behind Safari (RunningBoard
   `running-suspended`), none of three Mac writes woke it: a pause end at
   14:46:33 and starts at 14:50:36 and 15:01:01 produced no
   `Posato push received` within 3, 2, and 12.7 minutes. `apsd` took in
   payloads of a push's size only once, at 14:48:31, two minutes after the
   14:46:33 write, and still did not wake Posato (`observed`). Apple treats
   `content-available` pushes as low priority and may hold or drop them for
   a suspended app (`source-claim`, Apple). `AC-01` cannot be met with
   silent pushes; the brief's stop rule applies to iOS.
2. **Mac listener receives the push in a Tart VM: fails.** The product
   listener (`app.posato.macos.push`, started by the resident JVM, verified,
   registered with a token, subscription saved) and two standalone spike
   bundles (code identifiers `app.posato.macos.push` and
   `app.posato.macos.sync`, both registered, one after a fresh subscription
   save) received nothing for three iPhone writes (15:14:58, 15:16:05,
   15:17:18), each checked 20 s to 3 minutes later (`observed`). The cause
   is `open`: the guest's `apsd` logged `Attempt to set push wake topics
   without dark wake enabled` and `Unable to get entitled topics`, which
   points at the VM or at the nested-helper identity (`hypothesis`); a
   hardware Mac was not tried, since the host Mac is the maintainer's.
3. **The writer receives its own push: no.** The iPhone, in the front, got
   no push for its own writes at 15:14:58, 15:16:05, and 15:17:18, while it
   got the Mac's (`observed`). The Mac side is inconclusive because the Mac
   received no pushes at all.

Also `observed`: an idle live check on the Mac only fetches
(`CKFetchRecordZoneChangesOperation` every 10.5 s, no modify), and one Mac
change caused one pass per push on the iPhone (no ping-pong).

Evidence (run directories outside the checkout): iPhone system logs
`20261210-143447-77b5` and `20261210-145846-7b54`; clone link
`20261210-143800-9f54`, set `20261210-144337-846e`, sessions
`20261210-144445-25d9`, `20261210-145021-30f0`, `20261210-150046-d864`;
iPhone sessions `20261210-151435-12de`, `20261210-151655-6f48`, early end
`20261210-151546-92cb`; workspace removal `20261210-151757-726d`.

**Stopped here** per the brief: no pull request. Implementation written
before the gate failed stays on this branch, uncommitted to `main`: the
zone subscription port and upkeep, the iOS delegate, runtime holder and
push handler, the Mac listener executable, its packaging, signing and
entitlement checks, the JVM supervisor, the provisioning commands
(`capabilities ensure`, `profiles developer-id`), and a draft ADR 0007
amendment. `./gradlew qualityLint` passes on it; `quality` was not run.

Account changes already made: Push Notifications enabled on
`app.posato.ios` and `app.posato.macos.sync`; the sync development profile
and the "Posato macOS Sync Developer ID" profile were reissued with the
tool (both now carry `aps-environment`). They stay valid for the existing
builds.

## Repeated spike (2026-12-10)

The first run shared the test iPhone with another task; the repeat had the
phone alone. iPhone build: Debug, Apple Development signing,
`get-task-allow`, `UIBackgroundModes` `remote-notification`,
`aps-environment` `development`, launched with `devicectl device process
launch` (no debugger, no XCTest runner) and sent behind Safari the same
way. The subscription reads back from the guest as zone subscription,
`shouldSendContentAvailable`, no alert fields (`observed`). The launch
logged registration with Background App Refresh `available` and Low Power
Mode off. A release-signed or TestFlight build was not tried.

1. **iPhone, backgrounded: does not work.** In the front, a Mac write at
   15:35:30 reached Posato as a push in under 1 s and the pass answered
   `NewData` 1 s later (`observed`). Six Mac writes from 15:38:05 to
   16:01:28 with Posato suspended (process alive throughout, not
   terminated) never woke it. The device log shows why (`observed`):
   - `apsd` recategorizes Posato's topics from `enabled` to `nonWaking`
     (topic filter 1 to 4) each time Posato leaves the front, and back when
     it becomes active; the server then holds the pushes.
   - The held pushes arrived in batches only with `apsd` keepalives, at
     15:50:53 and 15:57:09, 12 and 19 minutes after the first write.
   - `dasd` then queued `com.apple.pushLaunch.app.posato.ios` and refused
     it on every evaluation until 16:05 with `Application Policy`
     `[pushDisallowed]` (`Decision: AMNP`). Posato never ran in the
     background.
   Why iOS marks Posato `pushDisallowed` is `inferred`: the device's usage
   prediction for a rarely used development app; it is not a budget or a
   termination. A daily-used App Store build may score differently, which
   this spike cannot show.
2. **Mac in a Tart guest: does not work, cause `open`.** APNs works in
   the guest (`observed`, macOS 26.6.2): the development courier is
   connected, the certificate provisioned, and `usernoted` holds the four
   Posato topics, dark wake enabled, waiting for pushes. One identity bug
   was found and fixed: the companion, which shares the App ID and lacked
   `aps-environment`, made `cloudd` re-register the device's push token in
   the production environment on every pass, overwriting the listener's
   development registration. With `aps-environment` added to the companion
   only the development registration remains (15:37:27, succeeded). Still,
   an iPhone write at 16:07:54 produced no push in the guest (`apsctl`:
   0 push notifications on every connection); the Mac picked it up through
   its 10 s live check instead. A hardware Mac was not tried because the
   only one is the maintainer's. A known macOS 27 guest APNs failure does
   not apply to this 26.6 guest (`source-claim`, Apple Developer Forums
   threads 840500 and 796868).
3. **The listener's main-actor warning** is fixed: top-level code runs in
   `MainActor.assumeIsolated`.

Evidence: device log and series output in run directory
`sync028-spike2-iphone`; Mac sessions `20261210-153748-3b66`,
`20261210-154806-9707`, `20261210-155835-206e`; iPhone session for the Mac
leg run at 16:07. The clone was unlinked and destroyed.

## Plan after the maintainer's decision (2026-12-10)

Direction `user-confirmed` 2026-12-10: a visible push on the iPhone for a
pause start and end only; the Mac stays on the `SYNC-027` check. Design
choices below are `agent-delegated`.

1. **Removed from the branch.** The Mac push listener, its packaging,
   signing, checks, and JVM supervisor; the companion's `aps-environment`
   (nothing on the Mac registers for push now); the silent zone
   subscription, `remote-notification` background mode, push handler, and
   runtime holder on iOS. Push Notifications is disabled again on
   `app.posato.macos.sync` with a new `capabilities disable` command, and
   its development and Developer ID profiles are reissued.
2. **Signal zone.** A second zone, `PosatoSignalV1`, in the same private
   database. A released client never reads it, and the workspace zone's
   change feed, which rejects any unknown record type, stays untouched. It
   holds at most two records, `pause-started` (type `PosatoPauseStartedV1`)
   and `pause-ended` (type `PosatoPauseEndedV1`), each with one field `n`
   of 16 random bytes so that every save changes the record. No workspace,
   session, set, target, or device data.
3. **Writing.** Session authoring notes when it authors a manual start or
   an early end. After the next completed pass, which has published that
   change, the device saves the matching signal record once, under the
   account-binding preflight, creating the zone when it is missing. A
   start and an end in one pass write only the end. Expiry and scheduled
   pauses write nothing: every device reaches them by itself, and
   `NOTIFY-001` already announces the end locally. Folder workspaces
   write nothing. On the Mac the companion gains one operation
   (`signalPause`); on iOS the CloudKit provider saves it.
4. **Alerting (iOS only).** After a completed pass of an iCloud workspace,
   the iPhone saves two account-wide zone subscriptions on the signal zone,
   one per record type, with a localized title and body key, the default
   sound, a category per kind, and no `content-available`. It registers
   for remote notifications only while an iCloud workspace is linked and
   the Posato pause notices are on, and unregisters otherwise, so a device
   that removed the workspace or turned notices off gets no alert from
   another device's subscription. If a zone subscription cannot carry an
   alert, a query subscription on the record type replaces it.
5. **No duplicates.** In the front, a remote notice is not shown: the
   `SYNC-027` check applies the change and `NOTIFY-001` announces it as
   today. In the background, the remote notice shows; when Posato later
   adopts that pause, it skips its own "started elsewhere" notice if a
   remote start notice was delivered after the pause began (still listed,
   or tapped or dismissed, which a custom-dismiss category reports). Pauses
   never overlap, so a start notice after the pause began belongs to it.
   An early end has no local notice to collide with. The writer gets no
   push for its own write (`observed`, spike risk 3).
6. **Notification Service Extension.** Not built. Applying a pause in it
   needs the Kotlin sync core, which ships only as a 260 MB static
   framework with Compose (`observed`), a Keychain access group, and the
   app group on a new App ID; the API cannot associate the group
   (`inferred` from the container case), and the fit in about 24 MB is
   unmeasured. The notice brings the change when tapped and at the next
   foreground; this is recorded as the limit.
7. **Texts.** One title and two bodies per shipped language in
   `Localizable.strings`, written like the `NOTIFY-001` texts.
8. **Documents.** PRIVACY.md (the website copy follows its rules), ADR
   0006 and 0007 amendments, and a threat-model note, all
   `agent-delegated`; the sync wiki topic, idea 69, and the roadmap row.
   Release prerequisite: the two record types must be deployed to the
   Production schema before 1.9, as `SYNC-017` did.
9. **Spike, then verification** on the test iPhone once it is free: an
   alert from the signal subscription while Posato is suspended and while
   it is not running, latency, then `AC-01` to `AC-06`.

### Plan review (2026-12-10)

- **Verdict:** changes-required (independent agent), resolved in the plan
  before implementation:
  1. An early end does meet a local notice: the iPhone still holds the
     pause and its scheduled "Pause over". That notice is true for the
     iPhone, which keeps the pause until Posato opens or the original end
     clears it, so it stays; the plan's claim is corrected.
  2. A Swift-only Notification Service Extension could drop or rewrite
     notices, but dropping one needs Apple's notification-filtering
     entitlement, and keeping the end notice needs no extension (item 1).
     No extension; both limits recorded.
  3. A signal is written only while its change is fresh: a start while the
     pause it started is still running and began at most 2 minutes ago, an
     end at most 2 minutes after the person ended it. A start and an end of
     the same pause pending together write nothing. Skipped and conflicted
     intents write nothing. Pending state lives only in memory.
  4. The dedupe compares the notice's delivery time with the pause start
     minus 2 minutes, for clock skew. A "Clear All" that reports no
     dismissal can still give a second notice: recorded limit.
  5. The iPhone receives notices only while its last pass completed under
     the account binding; a pass that ends on an account or key problem,
     a removal, and `CKAccountChanged` unregister it until the next
     completed pass. Subscriptions are saved under the binding preflight.
  6. Remove workspace, on any Apple device, also deletes the signal zone
     and both subscriptions, best effort.
  7. Signal writes and subscription saves are best effort: they never
     change a pass's status or its retry, and save with `.allKeys`.
  8. `Localizable.strings` is a new catalog: the project's variant group
     gains it, and the localization guide lists it.
  9. Query subscriptions (record type, `TRUEPREDICATE`, zone, creation and
     update) are the default; any index they need joins the Production
     schema prerequisite.
  10-14. Recorded limits: a scheduled pause ended early elsewhere sends no
     notice; a remote notice landing after the iPhone already announced the
     pause in the front can still show; App Store and development profiles
     of `app.posato.ios` are reissued and the release archive must carry
     `aps-environment` `production`; the App Privacy answers are rechecked
     for the push token; the threat model notes that any device on the
     account can raise notices, bounded by CloudKit's rate limits.

## Texts confirmed by the maintainer (2026-12-10)

The direction and this wording are `user-confirmed` (2026-12-10): the
maintainer confirmed every text below as written in the pull request and
declined a content-available flag on the notice push:

- the `SYNC-028 pause signal amendment` of ADR 0006 (metadata boundary);
- the `pause signal and push notices` amendment of ADR 0007;
- the threat-model note before "Change and review rule";
- the `PRIVACY.md` changes under "iCloud sync" and "Notifications". As in
  `HISTORY-002` and `TARGETS-013`, the website's translated copies follow
  in the 1.9 packaging row;
- the notice texts in `iosApp/iosApp/<code>.lproj/Localizable.strings`.

## Spike gate and verification (2026-12-10)

Setup: test iPhone (iOS 26.5.2, Debug, Apple Development, `aps-environment`
`development`, launched with `devicectl` or the driver and sent behind
Safari with `devicectl device process launch com.apple.mobilesafari`), one
primary Tart clone of the development package, both linked to the test
Apple Account; Development CloudKit environment, APNs sandbox. Latency is
from the Mac companion's signal save (guest log, `client/modify-records`
without a preceding fetch) to SpringBoard saving the notice (device log).

**Gate: passed.** A visible notice arrived in about a second in both
states (`observed`):

| Posato on the iPhone | Mac action | Signal saved | Notice shown |
| --- | --- | --- | --- |
| in the front | start | 18:16:44.50 | push 18:16:45.09, not shown (front) |
| suspended | early end | 18:17:01.69 | 18:17:02.19 |
| not running (terminated) | start | 18:17:58.72 | 18:17:59.61 |

The final build then passed (`observed`, iPhone log
`20261210-182236-540c`):

- `AC-01` start, Posato suspended: notice at 18:23:03, 10 s after the Mac
  flow began (it includes the flow's own clicks).
- `AC-02` early end, Posato terminated: notice at 18:24:13.
- `AC-03` opening Posato after that start notice adopted the pause and
  added only the scheduled "Pause over" request, no "started elsewhere"
  notice (18:23:11). The iPhone's own start (signal saved 18:28:48) brought
  it no push in the following 68 s. In the front, a remote notice was not
  shown (`willPresent` answered with no options, 18:20:34).
- `AC-04` opening Posato applied the adopted pause at once (Session active,
  18:23:11). The banner itself was not tapped: the driver activates Posato
  before it can address SpringBoard, so a tap on a banner is not drivable
  today.
- `AC-05` the records hold only the random field; with **Pause
  notifications** off the iPhone unregistered and showed nothing for a Mac
  start (18:25:26 to 18:27:05); turned on again, it registered and the next
  Mac early end showed a notice (18:27:31). **Remove workspace** ran on the
  Mac: the companion deleted both signal zones and both subscriptions
  (18:30:45), and the iPhone unregistered on its next pass, which required
  action (18:33:44). The removal on the iPhone is in the final
  verification below.
- `AC-06` every pause above reached the iPhone through the exchange: a
  notice runs no code, and adoption happened on the next pass after Posato
  opened.

Findings on the way (`observed` unless marked):

1. **Query subscriptions sent nothing.** Two `CKQuerySubscription`s on the
   record types in one zone saved without error but produced no push for
   four Mac signals, in the front or the background. The cause is
   `inferred`: the auto-created Development record types have no queryable
   `recordName` index. Apple also reports that private-database query
   subscriptions must be created in Development and deployed with the
   schema before Production accepts them (`source-claim`, Apple Developer
   Forums thread 853177). Zone subscriptions avoid both, so each kind got
   its own zone, `PosatoPauseStartedV1` and `PosatoPauseEndedV1`, with a
   zone subscription carrying that kind's alert.
2. **A subscription saved under an existing identifier of another type is
   kept as it was.** Saving zone subscriptions under the query
   subscriptions' identifiers succeeded but left the query subscriptions in
   place, found by reading them back; the zone subscriptions therefore use
   new identifiers (`posato-pause-started-zone-v1`,
   `posato-pause-ended-zone-v1`). The development leftovers (both query
   subscriptions, the first spike's `posato-sync-v1-zone`, and zone
   `PosatoSignalV1`) were deleted with a temporary debug build.
3. **No push token before notification permission.** On a fresh install
   the iPhone registers when it links, before `NOTIFY-001` has asked for
   permission; `apsd` then marks Posato's topics `ignored` and keeps no
   token. Granting permission enables the topics, but nothing arrives until
   Posato registers again, so it now registers again when permission is
   granted.
4. **`CKAccountChanged` without a change.** iOS posted it after passes that
   adopted or ended a pause (17:43:53, 17:45:28, 17:59:59), which
   unregistered the iPhone. The observer is gone; a real account change
   reaches the registration through the next pass's binding checks.
5. **Unregistering and registering again works**: the notice returned
   after the switch was turned off and on.

Mac in the gate: alert notices are iPhone-only, and the Mac stayed on the
`SYNC-027` check as decided. Nothing on the Mac registers for push.

Evidence (run directories outside the checkout): iPhone logs
`20261210-181625-03d5` (gate), `20261210-182236-540c` (final build),
`20261210-174803-fc51` and `20261210-175631-7077` (query and same-identifier
findings), `20261210-180201-28da` (topics ignored before permission);
Mac link `20261210-173801-4d2d`, set `20261210-174305-862b`, removal
`20261210-183022-a3f2`. The clone was destroyed and Posato uninstalled
from the test iPhone.

Release prerequisites for 1.9: deploy the two record types (field `n`) to
the Production schema; the iOS archive exports `aps-environment`
`production`; recheck the App Privacy answers for the push token.

## Completed-change review (2026-12-10)

An independent agent reviewed the diff against `origin/main`: no Critical
findings. Resolutions:

- Required, `agent-delegated` text in ADR 0006, ADR 0007, the threat model,
  and `PRIVACY.md`: kept as drafted, by the coordinator's instruction to
  draft them for the maintainer to confirm in the pull request; the pull
  request does not merge before the maintainer relabels them
  `user-confirmed` or changes them. The maintainer confirmed them as
  written on 2026-12-10, and they are now `user-confirmed`.
- Required, `AC-05` names removal on the iPhone: driven on the iPhone in
  the final verification below.
- Fixed: the local start or end is noted in the same lock as its commit,
  so a pass that authors the intent first cannot drop the signal; the
  upkeep after a pass swallows its own failures, so the published status
  never changes; each iOS signal call has one 15 s deadline, as on the
  Mac; the iOS notice catalog joined `verifyCatalogs` (a removed key
  failed it); the iPhone registers again at each foreground, which covers
  a permission granted in Settings; a repeated stop is not logged; the
  ADR wording matches the code; a stale KDoc.
- Declined: signals on a pass that published but ended in a capacity
  refusal (the device then needs action anyway); unit tests for operation
  15's edges (the testing policy forbids tests written after the
  implementation; the binding checks reuse the tested helpers of the other
  operations); ordering `unlinked()` against a later `linked()` (heals on
  the next pass).

German and French notice texts were changed after an independent
translation review; Polish awaits the maintainer.

## Final verification (2026-12-10)

At `ff672636`, after the review's fixes, on a fresh clone and a fresh
install (`observed`, iPhone log `20261210-191324-09eb`): a Mac start
with Posato suspended showed a notice at 19:17:23, the Mac's early end at
19:17:47; with Posato terminated, the start showed at 19:18:47 and the
early end at 19:19:13. **Remove workspace** on the iPhone (run
`20261210-192030-cb8e`) logged "notices stopped: not linked" and
"unregistered" (19:20:40), and the next Mac start brought no Posato notice
in the following two minutes. The clone was destroyed and Posato removed
from the test iPhone.
