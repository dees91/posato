# First install

A fresh install opens a first-run flow before Session and Pause sets:
purpose, privacy, Sync with iCloud (on iPhone, iPad, and Mac only),
this-device permission, first website, and a summary read back from the
services. Apple devices see six steps; Linux, Windows, and Android see five,
labelled "1 of 5" to "5 of 5". Purpose and privacy
cannot be skipped. Every service step offers a defer action that leaves the
device local-only or unpermitted. Finishing the summary persists completion;
every later launch opens Session directly. An install upgraded by a build
that seeds completion opens on Session without the flow.

## Sub-features

- `first-install-full` completes purpose, privacy, declined iCloud,
  unavailable permission, one website, and the service-read summary.
- `first-install-skip` dismisses the flow without adding anything, so older
  recipes keep passing after a fresh launch or reset.
- `first-install-other` walks the five-step flow on Linux, Windows, and
  Android with `flow onboard`.
- `first-install-upgrade` opens an upgraded database with existing product
  state directly on Session.
- `first-install-degraded` reports a retryable or action-required iCloud
  outcome without writing a bootstrap row.

- `second-install-join` joins an existing workspace in both device orders;
  delayed keys expose Continue primary and Check again secondary. See the
  [sync recipe](./sync.md#second-install-join-and-delayed-key) for setup,
  cleanup, foreground opportunities, and evidence limits.

## How to get to it (user POV)

- Fresh install, reinstall, `launch --fresh`, or `reset` shows the flow; the
  navigation chrome is absent until the summary is finished.
- Make some space opens privacy, then Continue opens iCloud. Not now
  defers an unconfigured service or leaves the website list empty. Configured
  services offer Continue. Go to Session finishes and persists completion.
- On iPhone the permission step asks for Screen Time access through the real
  system request and shows the read-back answer. It has no Not now (App
  Review guideline 5.1.1(iv)): **Continue** always opens the request, and once
  it answers, Continue moves on whatever the answer. On Mac **Set up Posato**
  (`mac_unified_action`) runs the whole setup: helper, approval, and the
  password, reading "Setting up…" meanwhile and "This Mac is ready." at the
  end, when Continue becomes the primary action; an interrupted setup names
  its missing step and offers **Try again**. Blocking settings still holds
  the separate Enable on this Mac action; approval required opens System
  Settings with Check again. After Not now, expand the Session screen's This Mac row to reach the
  same route later (see [Sessions](./sessions.md)). Removing a workspace never
  returns to the flow.

## Driving it with posato-control

Preconditions:

- Run `first-install-skip.json` after every `--fresh` launch or `reset`
  before any older recipe on the Mac or iOS; without it the `Pause sets`
  readiness wait cannot pass on a fresh database. It expects the iCloud step,
  so on Linux, Windows, and Android run `flow onboard -t <target>
  --skip-access` instead.
- Reserve `example.com` for the full fixture; start with no bootstrap row
  (`db query -t <desktop|sim> --sql "select count(*) from sync_bootstrap_state"`
  returns 0) and no `PosatoMacOSHelper` process (`pgrep -f PosatoMacOSHelper`
  is empty) before the permission step on Mac.

- **Mac in a VM:** `$PC vm onboard --line <line>` takes a fresh clone of the
  development package through the flow, helper approval and administrator
  prompt included, until **This Mac is ready.** Drive the flow by hand only to
  prove a step of it, or for a release (1.2 and earlier) whose screens
  `vm onboard` does not know: answer `vm prompt background`, then
  `vm prompt toggle --row PosatoMacOSHelper`, then `vm prompt admin`.
- **Linux, Windows, Android:** `$PC flow onboard -t <target> [--website
  example.org] [--skip-access]` walks the five steps from whichever one shows:
  Android answers the VPN and notification requests ("Access allowed"),
  Linux installs the pausing service and Windows checks it ("Pausing service
  installed"), and `--skip-access` presses Not now on the access step
  instead. Recipes: [Linux and Android](./linux-and-android.md),
  [Windows](./windows.md).
- **iPhone fresh install with iCloud:** `$PC run -t device --udid <test
  iPhone> --scenario
  tools/posato-control/fixtures/scenarios/onboarding-sync-consent-ios.json`
  presses Sync with iCloud, waits up to 120 s for "completed its latest
  sync attempt", allows Screen Time through the system sheets, skips the
  website, and lands on Session. On 2026-12-08 it joined a workspace a Mac
  clone had just established in one run, key included.
- **Full flow:** `$PC run -t sim --scenario tools/posato-control/fixtures/scenarios/first-install.json`.
  It declines iCloud, takes the unavailable permission answer, adds
  `example.com`, waits for `1 website saved` on the summary, captures a screenshot
  and a snapshot, and lands on Session. Confirm the side effects with
  `$PC db query -t sim --sql "select canonical_domain from local_pause_set_domain"`
  (one row) and zero `sync_bootstrap_state` rows.
- **Continuous entry:** on the website step, submit two websites one at a
  time with Return and no tap in between. After each submission the field
  stays focused and the keyboard stays up; the caption below the field reads
  `1 website saved`, then `2 websites saved`, while the field feedback
  describes only the last submission. A duplicate or invalid entry leaves the
  total unchanged, and invalid text stays in the field. **Continue** is
  visible above the keyboard without scrolling on iPhone, iPad portrait, and
  iPad landscape, and in iPad landscape the whole field and the total stay
  visible above it. The total is a live region, so on iOS it is exposed as a
  group: select it by text without `role`. The iOS snapshot reports the
  field's `focused` state; the desktop bridge does not, so on Mac prove focus
  with a screenshot showing the caret and focus border.
- **Expanded actions:** on iPad and Mac, the iCloud and permission steps
  show their actions in one wrapping row in primary, secondary, quiet order.
  Compact pages keep the full-width primary action above the others.
- **Late summary refresh:** during an attended second-install join, leave
  the joining device on Summary while the peer adds or removes a reserved
  fixture website. After a completed exchange, capture the updated saved
  count without navigating away. Repeat for removal. This needs two linked
  devices; the local-only full fixture does not prove remote arrival.
  Gated common tests cover an apply during the initial read, a failed read
  retaining the prior count, and cancellation when Summary closes.
- **Skip prelude:** `$PC run -t <desktop|sim|device> --scenario tools/posato-control/fixtures/scenarios/first-install-skip.json`
  after a fresh launch or reset (elsewhere `flow onboard --skip-access`). On the test iPhone it
  answers the Screen Time sheet with Don't Allow, because the step has no
  Not now; access stays undetermined, so Choose apps and the Schedules card
  ask again later (`observed` 2026-12-19). It names no secret, so the
  Simulator, which reports Screen Time unavailable, needs no passcode. It writes nothing except the completion row;
  confirm with one `local_setup_state` row and an immediate Session landing
  on the next launch.
- **Deferred access summary:** with access or Mac setup deferred (Not now on
  the access step; on iPhone Continue, then Don't Allow in the system request) and nothing granted beforehand, Summary names the setup
  still needed and where the choices are saved, and after Go to Session the
  desktop sidebar names the device. Run `onboarding-deferred-access-<mac|ios|linux|android|windows>.json` (the iOS
  one on the test iPhone only: the Simulator has no Screen Time, which hides
  the Summary notice); each asserts its
  platform's texts, screenshots and snapshots Summary and Session:

  | Platform | Summary notice | Summary noun | Sidebar |
  | --- | --- | --- | --- |
  | Mac | Website pauses are unavailable until Mac setup is complete. | Saved on this Mac | On this Mac |
  | iPhone | Allow Screen Time access in Pause sets before pausing websites or apps. | Saved on this iPhone | none |
  | Linux | Allow pausing on this computer before pausing websites or apps. | Saved on this computer | On this computer |
  | Android | Allow access before pausing websites or apps. | Saved on this phone | none |
  | Windows | Posato needs its pausing service before pausing websites or apps. Install Posato again to set it up. | Saved on this computer | On this computer |

  Apple runs also decline iCloud, so the local-only noun is shown. On
  Windows the MSI installs the service, so the deferred-access notice shows
  only when the service is stopped: run `$PC windows exec --script
  'Stop-Service PosatoHelper'` before `launch --fresh`, and start it again
  afterwards. Verify the initial state first: no Mac helper (`doctor`), no
  Screen Time grant, no Linux service (`systemctl is-active posato-helper`
  not `active`), Android installed with `--grants none`.
- **Upgrade:** back up the desktop databases, `reset -t desktop`, restore a
  database that already holds a domain, policy, bootstrap row, or session,
  and launch. The app opens on Session with no flow; from 1.9 on, What's
  new can cover it once, so run `$PC flow whats-new --expect shown|absent`
  first, chosen by the [rule for updates](./help.md#gotchas). Restore the
  backup afterwards.
- **Degraded iCloud:** on a Simulator with no signed-in account, launch fresh,
  reach the iCloud step, and press Sync with iCloud. Expect a retryable or
  action-required status, never success, and still zero bootstrap rows.
- **Mac setup prerequisite:** after deferring the helper, Session shows Finish
  setup and a persistent notice. Finish setup opens the existing helper controls;
  menu Start must reach the same route. Expand This Mac there. Check Mac setup or Enable on this Mac
  reads the real result; only Ready admits the duration form. Back to Session
  does not start a session. Pause sets and Schedules remain reachable.
- **Mac permission:** during the flow before Enable on this Mac, `pgrep -f
  PosatoMacOSHelper` is empty. Expand Blocking settings, then press Enable on this Mac on an approved Mac
  and expect the enabling caption immediately, then the enabled state. **Not
  now** stays usable while that call runs and does not cancel it; finish to
  Session and expect the shared This Mac row to show the late result without
  starting enforcement. The approval-required branch is unit-tested; only
  drive it attended, then use Check again after allowing Posato. A lost
  Enable reply shows that the request did not finish; Check again reconciles
  it. Registered but unlaunchable is not treated as enabled and does not
  offer Login Items removal from the app. After a Background Items database
  reset, Enable on this Mac is the Check result, not unavailable. An Enable that
  attempts registration and leaves the service unregistered reports that setup
  could not be completed instead of offering the same Enable again.
- **Accessibility:** capture large-text, keyboard, and VoiceOver passes for
  at least one step on each platform with a screenshot and a snapshot.

## Gotchas

- The flow has no navigation chrome; do not wait for `Pause sets` until
  Go to Session is pressed.
- A joining device whose workspace already holds a website shows only
  Continue at the website step, not Not now; the summary then counts the
  synced website.
- The first Sync with iCloud press gives consent for one setup attempt.
  A fresh join waiting for a key may then continue on Check again or foreground
  without creating resources. Restart forgets waiting and requires consent
  again. For second-install verification, deliberately retain the established
  peer's workspace; only creator/from-empty recipes clear it first.
- Typing the website needs the desktop window frontmost; keep the Mac
  unlocked and avoid competing foreground automation during input.
- During Mac setup, `vm dialogs` lists the App Background Activity request
  as a `notification`; answer it with `vm prompt background`.
- System Settings left in front after a prompt takes keyboard shortcuts such
  as Command-[; quit it before `vm press`.
- On the Mac `--fresh` and `reset` delete the clone's databases only; a
  fresh clone from `vm create` gives the same empty state.
