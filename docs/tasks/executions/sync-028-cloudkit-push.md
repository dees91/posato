# Execution: `SYNC-028`

- **Brief:** [`../specifications/sync-028-cloudkit-push.md`](../specifications/sync-028-cloudkit-push.md)
- **Status:** `blocked` (spike gate failed on both platforms, repeated with
  device logs; reported 2026-12-10)
- **Review tier:** high-risk
- **Implementer:** agent
- **Reviewer:** pending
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
