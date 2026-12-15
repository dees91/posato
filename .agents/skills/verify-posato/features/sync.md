# Sync with iCloud

Expand the **iCloud** row on Session to reach **Sync with iCloud** before
linking, or **Sync now** and **Remove workspace** afterwards. The collapsed
row always names the current state; opening it never starts an exchange.
Launch and foreground do not touch CloudKit or synchronizable Keychain
before consent. After an explicit fresh join finds a missing workspace key,
foreground and **Check again** may continue that same account/workspace in
process memory. Missing keys cause reads only; verified adoption commits the
established row and permits ordinary exchange. Restart forgets this waiting
attempt and offers explicit **Sync with iCloud** again. A linked device offers
**Sync now** and **Remove workspace**. Exchange
opportunities also follow launch, foreground, and local policy/session commits;
one active exchange can retain at most one queued opportunity.

Every press shows its progress until its work ends: **Sync now** reads
"Syncing…" with an activity indicator until the exchange it asked for ends,
then "This device finished syncing just now." or the failure with its cause
(connection, account, or the plain sentence); the first **Sync with iCloud**
says "Connecting to iCloud…" (folder: "Creating the workspace…"); **Add a
device** reads "Creating code…". **Remove workspace** shows "Removing
workspace…" with an indicator on every platform (the note on minutes on
the Mac, Linux, and Windows), then "The workspace is removed from this device." or "The workspace
was not removed. Choose Remove workspace to try again.".

## Sub-features

- `sync-consent-gate`: unlinked launch remains local-only until explicit
  consent.
- `sync-establish` / `sync-join`: establish or adopt the same private workspace,
  including simultaneous opt-in and waiting for a synchronizable key.
- `sync-exchange`: publish immutable pending bundles and accept remote bundles
  into the replica in both directions. A completed exchange converges pause
  sets (with their exact domains, default, and on-off state), website
  windows, schedules (with skips, early ends, and breaks), and the
  application group name into the visible policies while application
  selections stay local; [Pause sets](./pause-sets.md) and
  [Schedules](./schedules.md) hold those recipes. Bounded session starts and deliberate ends
  also converge; each receiver applies its own authorized selections. A Mac
  that needs administrator confirmation offers Resume restrictions. The timer
  alone does not prove that restrictions were applied.
- `sync-retry`: offline or uncertain outcomes preserve pending bytes. A
  retryable pass retries on its own after 5 s, 15 s, 1 min, 5 min, and
  15 min, then waits for **Sync now**, a foreground, a local change, or the
  Mac's periodic exchange. Reconnection alone starts no exchange. iOS holds
  background time during a pass and during a retry wait of up to 15 s. No
  delivery-time guarantee exists.
- `sync-session-time`: while the host can run, accepted future starts become
  eligible without another exchange or a Session-screen subscription. Relaunch
  restores the accepted projection locally after the existing workspace/key
  gates. Observed expiry is terminal through restart and clock rollback.
- `sync-account-gate`: sign-out before an attempt stops both exchange legs;
  returning to the original account allows the same pending work to retry.
- `sync-remove`: confirmation deletes the workspace and undelivered changes,
  retains local websites, and permits a new consent without a console reset.
  Other devices must remove their old workspace before joining the new one.
  A device that removed a workspace refuses to re-adopt that same identifier
  while CloudKit still surfaces it; **Sync with iCloud** reports retryable
  through the existing unlinked copy until the old anchor is gone or a
  different workspace is visible.
- `sync-capacity`: action required names its cause when the devices together
  hold more than 1,024 websites, more than 10 pause sets, or more than 10
  schedules, or when the shared workspace is full, each with its own remedy.
- `sync-adopt-relaunch`: a linked relaunch attempts exchange using the adopted
  key; completion therefore exercises the key read and writer open.

## Session convergence verification

Use the [session recipe](sessions.md) on the already linked pair. Start on
Mac, let iPhone receive through foreground or Sync now, and capture actual
restriction evidence on the receiver. End from iPhone and exchange on Mac;
verify both cleanup outcomes. An iPhone in the background, such as after
`observe-blocking-ios.json` opened Calculator, receives the end only at its
next foreground: bring Posato to the front before `observe-unblocked-ios.json`.
Repeat with iPhone starting and Mac receiving;
an onboarded clone applies the received pause by itself (`MACOS-029`), and
any remaining administrator dialog is `vm prompt admin`. Repeat after relaunch and with
one peer offline through start/end, then reconnect: an ended or expired
session must never be applied. Test ordinary expiry independently on each
peer; a short foreground test does not replace an iPhone suspended interval
meeting the scheduler minimum. Keep physical run directories in the execution
record and distinguish timer, action-required, and actual enforcement proof.

## Driving it with posato-control

### In Tart VMs (unattended)

The two iCloud devices are always the test iPhone and one Mac clone
(`vm create --line primary`, `--vm primary`), never two Macs.

- Start from an empty workspace, and leave one: press **Remove workspace**
  before `vm destroy`, which refuses a running guest whose database shows a
  linked workspace. A clone never receives a workspace key that
  an earlier clone of the same line created, so when a primary clone waits for
  the key, link the test iPhone (it can read that key), press **Remove
  workspace** there and confirm, press **Check again** on the clone until
  **Sync with iCloud** returns, establish there, and then let the iPhone
  join.
- A `paused` keychain never delivers the workspace key, and a later sign-in
  can pause a clone's keychain after `vm create` reported it `syncing`.
  `flow icloud link` with `--vm` therefore checks the keychain before the flow
  and whenever two minutes pass without an outcome, runs Resume Data Sync when
  it is paused, and reports `iCloudKeychain` and `iCloudResumed`; it stops with
  `ICLOUD_KEYCHAIN_PAUSED` and the next command when the resume fails.
  `flow icloud remove` needs no key and skips the check, so a clone whose
  keychain cannot be resumed can still remove its workspace.
- `flow icloud link` returns only after the first sync after the link has
  settled, and both actions wait 900 s by default. Since 2026-12-07 the
  applying fetch reads 100 changes a page, and a fresh test iPhone joined
  about 2,000 operations in under 30 s; seed such a history by importing a
  pause-set file of many domains with `flow import --mode replace` on a
  linked clone (one record per added or removed domain, about one a
  second). A zone with a long history makes that sync run for minutes; the test Apple Account's
  long-history zone was removed on 2026-10-21 (`SYNC-024`), so `SYNC-022`
  must rebuild one before it reproduces anything. Since
  `SYNC-021` one Mac press keeps removing while it makes progress: the row
  reads "Removing workspace…" (`row: removing`) with both actions disabled,
  also after the window is closed and reopened, and `presses` should be 1.
  A link's leftover sweep and an iPhone removal keep going the same way,
  read the history 100 changes per page, and continue from the stored
  position after a relaunch. On a long-history zone an iPhone link, an
  iPhone removal, and a Mac link took one press (2026-12-06); more presses
  there is a regression. A Mac removal took one press in 3 of 4 runs and
  two in one, cause `open`.
  The result's `row` and `presses` show where a slow run stood. To clean
  the test account's zone history, build with `--verification-seams`,
  remove the workspace on every device, and run `vm sync-fixture
  delete-zone` in a running `primary` clone, before `vm destroy` or in a new
  clone, which needs no onboarding (without one it stops with
  `VM_UNAVAILABLE`); wait until its `nextLinkNotBefore` before the next link, and
  check that link for ten minutes as `SYNC-014` does. Repair
  the golden VM the same way (`docs/development/unattended-verification.md`).
  Resume Data Sync can raise "This Mac can't connect to iCloud" over its
  password sheet; `vm icloud --resume` presses Later and answers the sheet
  (`vm prompt icloud-later`, then `account-password`, by hand). The key then
  arrives without another press.
- Measure the zone's history before and after an iCloud verification with
  `vm sync-fixture stats` on a local-only clone of a `--verification-seams`
  package, and cite both `changes` counts with their run ids: a run that
  leaves the history much longer slows every later link and removal. It is
  read only and, unlike `delete-zone`, tolerates other clones; it needs only
  the test account and a local-only Mac. On the iPhone, launch with
  `--system-log` to keep `cloudd`'s CloudKit errors with the run; on a
  clone, `flow icloud` keeps them in `guest/desktop-system.log`.
- **Checkpoint join (bounded join, phase 2a).** Releases before 1.9.0
  never write a checkpoint (see "Checkpoint writing" below); on them only
  `vm sync-fixture checkpoint` on a linked clone of a
  `--verification-seams` package does. It reads to the end, seals, and
  saves the chunks under today's head name, then reports `chunks`, `bytes`,
  and `authors`. A device on this release that links afterwards (or whose
  change token expired) merges that checkpoint and reads only the changes
  after it; one on an older release ignores the chunks in the feed. Compare
  the link time against a link to the same zone on `main`, and cite `vm
  sync-fixture stats` before and after. Remove the workspace on every
  device and `delete-zone` afterwards: a checkpoint's chunks stay in the
  zone like bundles.
- Since `SYNC-027` a live device (an application in the front, or a
  resident Mac with its window and menu closed) checks the workspace every
  10 s after a pass that exchanged, so a change normally arrives within
  about 10 s plus the sender's own pass. The 1 to 10 minutes seen before
  were the receiver waiting for its next trigger, not CloudKit's
  Development environment (`inferred` from the 2026-12-07 runs, where
  **Sync now** or a relaunch delivered at once). An iPhone in the
  background receives only at its next foreground. Poll the receiver
  (`db query` for the expected row, or the Session summary) for up to
  2 minutes before calling it lost, and schedule an offline-start check at
  least 15 minutes ahead.
- **Checkpoint writing (bounded join, phase 2b).** Devices write a
  checkpoint at the end of a completed pass, at most once per UTC day, when
  at least 100 operations arrived since the newest known one (with none
  known, 100 accepted operations) or it is older than 7 days. Builds before 1.9.0 write only when switched on for the
  launch: `launch --env POSATO_VERIFICATION_CHECKPOINT_WRITING=1` on the
  test iPhone (a debug build) or on a clone of a `--verification-seams`
  package. Without the switch, or in a package without the seams, nothing
  is written: on the Mac read `sync_checkpoint_writing` with `db query`
  (no row, or no `attempt_day`) and `vm sync-fixture stats` (no new
  records). After a write, the row holds today's UTC day and the horizon.
  A build at 1.9.0 or later writes without the switch; to rehearse it
  before the first writing release ships, build with `MARKETING_VERSION =
  1.9.0` set locally and never committed (`SYNC-030`), and install it over
  a linked iPhone with `xcrun devicectl device install app --device <test
  iPhone UDID> <path to Posato.app>` to keep its data (never without
  `--device`: the maintainer's own iPhone may be connected). An older
  release's joiner is a Debug build of its tag (`v1.8.0`) from a detached
  worktree: the published builds use CloudKit Production and never see the
  Development zone.
  The iPhone's database is not readable; its proof is the system log
  (`launch -t device --system-log`, then `logs -t device --system`), where
  each pass writes `Posato sync checkpoint writing: <OUTCOME> allowed=…`
  (`GATED` and `NOT_AUTHORED` on a build before 1.9.0 without the switch,
  `observed` 2026-12-08). The Mac logs no such line. A writer that
  already wrote today, or that finds another device's head of today,
  waits for the next UTC day: use another workspace (head names include
  it), not the clock, for a second write the same day. The checkpoint
  retires this device's earlier incarnations: relaunch the writing app
  and author once more before the pass that writes.
- **Reset the Development zone** when **Remove workspace** keeps ending in
  "Sync did not finish" (a test that left hundreds of records) or a fresh
  clone cannot link. Never ask the maintainer for a CloudKit Console reset
  (`user-confirmed` 2026-12-06). First run `vm sync-fixture delete-zone` as
  above: a `--verification-seams` package, the workspace removed on every
  device, then wait for `nextLinkNotBefore`. It accepts stopped golden
  images of every platform and refuses any other clone or running VM.
  Only when it cannot run, reset the Development schema from the host:
  `xcrun cktool reset-schema --team-id <posato.apple.developmentTeam>
  --container-id iCloud.app.posato.sync`, with the CloudKit management
  token saved in the login Keychain (`xcrun cktool save-token --type
  management`). It wipes **all** Development data of every account, not
  only the test zone, and restores the production schema, so tell the
  maintainer afterwards. Either way, reinstall the test iPhone afterwards,
  because it still names the deleted workspace.
- **Local compaction (bounded join, phase 3).** After a pass a device
  drops accepted rows older than 8 days once at least 200 can go; the
  iPhone's system log shows `Posato sync local compaction: <OUTCOME>`
  (`NOT_DUE` on a fresh workspace, `observed` 2026-12-08). A launch with
  `--env POSATO_VERIFICATION_COMPACTION=1` (iOS debug build, or a clone of
  a `--verification-seams` package) compacts every droppable row, and so
  does a clock moved far ahead: `sync_accepted_bundle` then drops toward
  zero, so the "accepted count stays stable" checks in steps 4 and 8 below
  do not hold on such a run.
- A session started on the iPhone reaches the Mac at the Mac's next
  exchange, within about 10 s while it is resident (`menu --open` starts
  one at once, as does **Sync now**). A clone onboarded with the switch on
  and automatic starts agreed (`vm onboard` does both) applies it by itself
  (`MACOS-029`; `observe --expect blocked` passed about 40 s after the
  iPhone's start, `observed` 2026-12-08); otherwise it shows Resume
  restrictions and needs its own `vm prompt admin`. Application choices
  stay local, so each device pauses only the apps chosen on it.

### Between a Mac VM and the test iPhone

Read `tools/posato-control/README.md` for commands and scenario syntax. Use a
Tart VM clone (`--vm primary`, never the host Mac) and the connected test
iPhone, both signed in to the test Apple Account. `doctor` must confirm the signing
identity,
profile, companion, development team, and device. The Simulator proves only
local behavior and truthful degradation without its own iCloud account.

The rows start collapsed when Session is recreated, including after a relaunch
or a return from Pause sets. Expand iCloud again before addressing its
buttons. Snapshot-verify the expansion first: tapping an already-expanded
header collapses it again. On a compact iPhone (13 mini and similar), the
expanded actions sit below the tab bar. `waitFor` does not scroll. After
expanding, run an unscoped `scrollTo` for the action label, then tap. Compose
drops labels of clipped controls until they are on screen; the iOS driver
swipes the screen when the only scroll view is the full-window wrapper, so
do not pin `within` to the Session heading.

```json
{"action":"scrollTo","query":{"text":"Remove workspace","role":"button"},"timeoutSeconds":20}
```

Replace the action label with **Sync with iCloud**, **Sync now**, or
**Check again** as appropriate.

Scenario query keys are camel case: `textContains`, never `text-contains`.
The iOS driver ignores an unknown key, so the query then matches any button
and `scrollTo` or `tap` succeeds on the wrong element. While the collapsed
header sits under the tab bar its label is only `iCloud`, so reach it first
with `scrollTo` on `{"textContains":"iCloud,","role":"button"}` (the comma
appears only once its status is on screen), tap it, then `scrollTo` the
action. This sequence reached and pressed **Sync now** on the compact iPhone
during `MVP-001`.

1. Build both applications; use `build -t device --driver --udid <test
   iPhone>`, then `install` and `launch` with the same `--udid`, preserving
   existing state, never with `--fresh`. `flow icloud link|remove` drives
   the Mac clone and the test iPhone (`-t device --udid <test iPhone>`),
   expanding the row after a relaunch and scrolling to its buttons; a fresh
   iPhone install joins with `onboarding-sync-consent-ios.json` (iCloud
   consent, Screen Time, and the rest of setup in one run). Any other press
   in the row is driven by scenario steps as below.
2. Capture `snapshot --format text` and a screenshot of Session. Expand the
   iCloud row with `tap --text-contains "iCloud," --role button`. For an
   unlinked device expect **Sync with iCloud** and a local-only description;
   `select count(*) from sync_bootstrap_state` is zero on desktop.
3. Press **Sync with iCloud** once. Expect completion or **Waiting for the
   workspace key from your other device.** A pending fresh join offers
   **Check again**, and returning to the app also offers a bounded check;
   neither creates a workspace. A changed account/workspace ends that
   attempt and restores the explicit consent action. Completion is **This device
   completed its latest sync
   attempt. Other devices may still need to sync.**
4. Through Pause sets, add a reserved synthetic domain on one device. Return
   to Session and wait for completion. Press **Sync now** on the other device.
   Repeat in the reverse direction. Both devices must converge to the union
   of their websites: after each **Sync now**, the peer shows the new domain
   in Pause sets and the read-only queries below agree on both devices.
   On Mac, compare counts before and after each step using the read-only
   queries below; registrations are also bundles, so establish the baseline
   before adding the domain. A repeat exchange must not add accepted entries.
5. For offline retry, disconnect the authoring target: a Mac VM clone, never
   the host Mac, with `$PC vm network --line <line> --state off`. Add a
   domain or end a session; the change stays local while sync reports
   retryable (`sync_session_intent` or `sync_pending_bundle` is nonzero).
   Reconnect with `--state on` and, without **Sync now**, wait for the
   automatic retry to empty both tables; then verify one acceptance on the
   peer. Never alter the host Mac's connectivity.
6. For the account gate, arrange pending work offline, then sign the VM clone
   out of the test Apple Account in System Settings before the next attempt.
   The driver has no sign-out or sign-in command yet (`open`; a harness gap:
   extend the driver rather than asking the maintainer), so this step is not
   driven today. Expect action required, unchanged
   pending/accepted counts and cursor state. Restore the original account and
   retry, then verify one peer acceptance. Run in both directions. Device DB
   access is unavailable; Mac reception and device status are the evidence.
7. Press **Remove workspace**, inspect the destructive confirmation, and
   confirm. Expect local-only with local websites retained: removal deletes
   the anchor and every bundle record inside the exact zone and keeps the
   zone, which the app never deletes. A peer whose next attempt finds the
   zone but no anchor must require action; its own removal then skips record
   deletion and clears only its key and local state. On the iPhone the
   confirmation is an alert in Posato's own tree (not SpringBoard's) with
   **Remove workspace** and **Keep workspace**; press it with `tap -t
   device --text "Remove workspace" --role button --near-text "Keep
   workspace"`, since the row's button keeps the same label (`observed`
   2026-12-10); after it, the linked Mac's **Sync now** reads "Sync needs
   attention" and `flow icloud remove` there finishes in one press
   (`observed` 2026-12-08). CloudKit may keep
   surfacing the old records for several minutes. Until the timed proof
   below passed 2026-09-12 in both shapes and directions, so the settle rule
   is retired and re-establish timing is unconstrained: on every matrix run
   the record purge was visible in under a minute and the press completed
   with a fresh workspace. If **Sync with iCloud** is pressed while that old
   anchor is still visible, this device must not report completed and must
   not gain an established row (`sync_bootstrap_state` stays zero;
   `sync_removed_workspace` is at least one and does not increase during
   the refused presses). Retry the same action until the old anchor is gone,
   then a fresh establish succeeds and survives a further wait. A peer still
   linked to the old workspace must remove it before joining the new one.
   Repeat with the devices reversed. Remove only the synthetic website
   fixtures afterward.
8. For a timed re-link after removal, start with both devices linked. On the
   Mac, remove the workspace, add `design-proof-16.example` while unlinked,
   then press **Sync with iCloud** within three minutes while the iPhone is
   still linked. Per press record wall-clock time, device, status, whether
   the peer was still linked, press count, and the Mac counts
   (`sync_bootstrap_state`, `sync_removed_workspace`, `sync_accepted_bundle`).
   The iPhone must show action required; remove there, link, and confirm the
   website arrives. Then run the both-removed shape: remove on both devices,
   re-establish, and confirm the website arrives. In both shapes, after a
   wait of at least ten minutes, both devices still complete an exchange
   with the Mac holding one established row, and the Mac's accepted count
   stays stable across repeat exchanges. Then run the whole matrix with the
   devices reversed. A run that loses the website or the row is a failure,
   not a fallback. Cleanup removes only the fixture domain; both devices
   end linked to the newest workspace. Observed 2026-09-12 (workspaces B,
   C, D): a still-linked peer either requires action on a different anchor
   or waits for the workspace key until iCloud Keychain delivers it (up to
   about 20 minutes on the first run); both converge through remove there,
   link, and confirm the website arrives.
9. Exercise simultaneous opt-in from a state cleared through the removal UI.
   Coordinate presses against one absolute wall-clock time, allowing for iOS
   driver startup. Retry the losing side after key delivery; a completed
   exchange after relaunch proves that its adopted key opens the writer.
   XCTest log output may be buffered: calibrate startup before scheduling the
   presses, then verify their overlap from the recorded timestamps afterward.

### Push notices of a pause on another device (`SYNC-028`)

The iPhone shows a notice when a pause starts or ends early on another
Apple device, while Posato is suspended or not running. Recipe, with a
linked Mac clone and the test iPhone:

1. Launch the iPhone with `launch -t device --udid <id> --system-log
   --system-log-process Posato,cloudd,apsd,SpringBoard`. Notifications
   must be allowed: on a fresh install, start and end one pause on the
   iPhone first and tap **Allow** with a `springboard`-scoped tap. The log
   then shows `Posato pause notices registered`.
2. Suspend Posato with `xcrun devicectl device process launch --device
   <id> com.apple.mobilesafari` and wait for SpringBoard's
   `app.posato.ios application state changed to ... running-suspended`;
   for the not-running case end it with `devicectl device process
   terminate --pid <pid>` (`devicectl device info processes` lists it) and
   wait for `task:none`.
3. Start a pause on the Mac with `flow session -t desktop --vm primary`,
   or end it early with a scenario that presses **End session early** and
   **End session**. The guest's signal save is a `client/modify-records`
   of `PosatoMacOSSync` with no fetch before it.
4. Read the notice in the device log: `apsd` `Received message for
   enabled topic ... priority 10`, then SpringBoard `[app.posato.ios]
   Saving notification ... shouldPresentAlert: YES`. Do not run a scenario
   to look for the banner: the driver brings Posato to the front first,
   and in the front the notice is not shown (`Received response 0`).
5. Opening Posato adopts the pause without a "started elsewhere" notice:
   only the scheduled "Pause over" request (fixed identifier) is added.

Pitfalls (`observed` 2026-12-10): a registration made before notification
permission gets no token until Posato registers again; subscriptions read
back with `fetchAllSubscriptions` only in a debug build; the iPhone's live
check does not notice a removal on the other device until **Sync now**.

## Second-install join and delayed key

Run unattended on a Mac clone (`--vm primary`, never the host Mac) and the
connected test iPhone, under the same
account, with no active session. Agree on exact workspace cleanup before the run.
Opening the iCloud row is never consent. Use `tap --text "Check again"
--role button` only after inspecting the row; other setup sections can offer
that label too, so scope the selector to the iCloud content when necessary.

- Direction A: remove the iPhone's old workspace first if linked; reset and
  reinstall its app. Remove the Mac's old workspace, then explicitly link
  the Mac. Immediately press Sync with iCloud in the iPhone's fresh flow.
- Direction B: remove the Mac's old workspace, then the iPhone's old workspace;
  link the iPhone fresh. Create a fresh clone (`vm create`, `vm onboard`)
  and perform its fresh-install join there. Never restore an old bootstrap row as proof of a join.
- Record immediate linking or an observed wait. While actually waiting,
  inspect Continue primary, Check again secondary, the summary's separate
  saved-choice/sync facts, and the collapsed Session iCloud status. Continue
  can advance setup while a key check runs. Inspect manual progress/completion,
  including a repeated wait; automatic unchanged waits must not chatter.
- Use manual Check again and a real leave/return foreground opportunity when
  a wait window permits them. On Mac, verify whether actual focus changes
  deliver the existing resume signal; otherwise record manual checking as
  the verified route. Capture screenshots and accessibility snapshots.
- On the joining Mac, `select count(*) from sync_bootstrap_state` is zero
  while waiting and one after adoption. Device DB access is unavailable:
  iPhone status and Mac receipt are the physical evidence there. Check that
  account/anchor loss, candidate recovery, and storage/cancellation outcomes
  are covered by unit tests; do not manufacture them in a live database.
- Complete permissions through their existing routes and select local apps
  in Pause sets. After exchange settles, compare Mac pending/accepted counts
  before and after selection, with no domain edit. Synced items remain
  invisible until SYNC-011; picker selections remain local.
- If delivery is immediate, label physical waiting **not observed**. Unit
  tests prove the new delayed-key path; earlier PoC runs do not substitute
  for its physical evidence. Keychain off/on on the joining iPhone is optional
  and needs an extraordinary reason named in the pull request. It does not guarantee a missing app key
  or approval prompt. Record actual messages; do not sign out, reset encrypted
  data, or delete passwords for this recipe.
- Finish with **Remove workspace** on the clone before `vm destroy`, and on
  the iPhone remove the workspace before it joins another one.

Useful Mac queries (`db query -t desktop --sql "…"`):

```sql
select count(*) from sync_bootstrap_state;
select candidate_workspace_id is null, established_workspace_id is null
from sync_bootstrap_state;
select count(*) from sync_removed_workspace;
select count(*) from sync_pending_bundle;
select count(*) from sync_accepted_bundle;
select count(*) from sync_staged_bundle;
select transport_progress is null from sync_replica_state;
select merge_ordinal, horizon, length(chunk_bytes) from sync_replica_checkpoint;
```

Never select key material, bindings, anchors, identifiers, bundle bytes, or
cursor bytes. Keep screenshots, logs, snapshots, and run output in the run directory
outside the checkout. Record categorical outcomes and counts only. The
phone database cannot be inspected, so do not claim its row counts from UI.

## Evidence limits and failure behavior

Status has seven categories: local-only, pending, syncing, completed local
attempt, retryable, waiting for key, and action required. The status caption
contains no value count, history, or promise of peer receipt. Since
`SYNC-023` an expanded, linked row adds a separate "Last synced <time>" or
"Not synced yet on this device" caption.
A screenshot of a button alone does not prove the outcome.

An expired CloudKit token restarts fetch from the first page once per attempt,
retaining accepted state. A second expiry is retryable. Adapter and common
tests own this injected boundary. Both adapters lack exact refetch; a rejected
bundle pins the cursor and requires action. Mid-operation account changes are
also an adapter-test boundary, not a physically observable driver row.

Local exact-domain save returns after committing locally and handing off its
ordered changes; it does not wait for network exchange. A linked device opens
its writer on demand. Authoring failure preserves the local save and reports
action required; key waiting or unavailability retains its specific status.
The handoff is volatile until outbox authoring, so process exit can lose an
unauthored diff while retaining local websites. Changes made before linking or
whose authoring fails are not backfilled. Tests own these interim limits and
the exclusion of old queued changes after removal and re-linking.

Removal stops at an uncertain account, zone, key, or storage outcome. A missing
zone permits remaining cleanup; a missing anchor permits only the own key
and local cleanup ending local-only; a different anchor permits only the old
known key and local cleanup, with action required. An unreadable anchor
stops cleanup. Never replace this flow with database deletion, app uninstall,
or console deletion: those bypass the behavior being verified.
