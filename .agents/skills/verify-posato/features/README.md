# Posato verification map

This directory is the maintained source for verifying the user-facing behavior
of Posato. Read the index before driving the app, then use the matching
feature file as the recipe.

## Baseline preconditions

- Build the CLI with `./gradlew :posato-control:installDist` and use
  `PC=tools/posato-control/build/install/posato-control/bin/posato-control`.
- Pick one target: `sim` (booted `iPhone 17`, app installed, no permissions
  needed), `desktop` (only in a Tart VM clone with `--vm primary|peer`, never
  on the host Mac; see the skill's unattended section), `device` (the connected, unlocked test iPhone, named with
  `--udid` on every command, and `posato.apple.developmentTeam` in the
  ignored `local.properties`), or
  `android`, `linux`, and `windows` ([Linux and Android](./linux-and-android.md),
  [Windows](./windows.md)).
- Launch through the CLI (`launch -t <target>`), wait for the `Pause sets`
  button (`wait --for exists --text "Pause sets" --role button`), and
  require `doctor -t <target>` to report `ok: true`. The app opens on the
  `Session` destination after every launch and relaunch, except on a fresh
  database, which shows the [first-install flow](./onboarding.md) first; run
  `first-install-skip.json` after every `--fresh` launch or `reset` (on
  Linux, Windows, and Android `flow onboard --skip-access`).
- Before a Websites or Applications recipe, switch destination with `tap
  --text "Pause sets" --role button`, wait for the row and open the set with
  `tap --text-contains "My set," --role button` (or the set the recipe
  names; the comma keeps the set screen's `More actions for My set` out),
  and wait for `Search`; the
  Sessions recipe starts on `Session` and needs at least one website first.
- Start recipes from a state with no website named `example.com` and no
  active session; the Simulator can start from `launch --fresh` and a desktop
  VM clone from `vm create`; on the test iPhone remove what you add and end
  what you start instead of resetting.
- Never drive an instance that this run did not launch.

## Scenario state

Scenarios share one app's data. The table names the state each one starts
from; the session and pause-set scenarios check it in `precondition` steps,
which fail with `PRECONDITION_NOT_MET` and the remedy instead of a misleading
timeout. Clean up what a scenario leaves before the next one, or start from a
fresh clone or `launch --fresh`.

| Scenario | Starts from | Leaves | Clean up with |
| --- | --- | --- | --- |
| `session-start*`, `session-start-saved-items*`, `session-relaunch-ios` | no active session | an active session (`session-start*` also `example.com`) | `session-early-end.json`; `remove-website*.json` |
| `session-expiry*` | no active session, `example.com` saved | nothing; it removes `example.com` | none |
| `add-website*` | no `example.com` | `example.com` | `remove-website*.json` |
| `choose-app-ios` | the test iPhone with My set holding no app; Screen Time allowed or undetermined | Calculator chosen in My set | Clear selection, or remove the app row |
| `onboarding-deferred-access-*` | a fresh database (`launch --fresh`); on Windows the service stopped | onboarding finished with access deferred | none |
| `schedules-consent-grant-toggle-desktop`, `schedules-consent-card-desktop` | a set-up Mac; for the card, the consent to start schedules off | the consent given again | none |
| `history-clear-cancel-desktop` | at least one recorded History day and a saved schedule | nothing; it cancels | none |
| `website-batch-list*` | no `design-proof-*.example` rows | 50 `design-proof-*.example` rows | `website-batch-list-cleanup*.json` |
| `pause-sets-desktop` | only My set, no schedules | nothing; it deletes its sets and schedule | none |
| `pause-sets-notice-desktop` | right after `flow icloud link`, before any scenario or `flow set` opens Pause sets; if Pause sets was opened before the link, `launch` again first | the one-time notice used up | a freshly linked clone before a rerun |
| `schedules-desktop`, `schedules-device` | no saved schedule on the device, also none arriving by sync | nothing; it deletes its schedule | none |
| `pause-sets-device` | no `Work` set | nothing; it deletes `Work` | none |
| `website-window-session-desktop` | a running manual session on a set with `window.example` ruled and `blocked.example` unruled (`flow set --window`, `flow session`) | the session | End early, or let it end |
| `daily-limit-session-desktop` | a running manual session on a set with `budget.example` limited to 30 minutes and `blocked.example` without a limit (`flow set --budget budget.example=30`, `flow session`), nothing asked for today | a 5-minute window of `budget.example` (25 minutes left today) | let the window end; the minutes stay spent until midnight |
| `daily-limit-close-desktop` | the Mac right after `daily-limit-session-desktop`, the window still open | the window closed early (still counted) | none |
| `schedule-break-desktop`, `schedule-break-end-desktop`, `schedule-break-manual-session-desktop` | a running scheduled pause on this device; for `-end`, a break taken by `schedule-break-desktop`; for `-manual-session`, a manual session inside which the schedule started | a running break (`schedule-break-desktop`); the used break (`-end`) | let the occurrence end, or End early |
| `schedule-break-closed-blocked-ios`, `schedule-break-closed-allowed-ios`, `schedule-break-started-during-ios` | the test iPhone with a running scheduled pause; for `-started-during`, a break running in one occurrence (website) while another occurrence with only Calculator has started | Posato terminated (each scenario closes it first, so the Device Activity monitor alone acts) | launch Posato |

An interrupted run leaves whatever it created so far; remove those rows by
hand with the same controls before rerunning.

## Driving conventions

- Every recipe names the exact `posato-control` command; keep labels, flags,
  and quoted copy unchanged.
- Main navigation is at the bottom on iPhone and iPad portrait, and in the
  sidebar on Mac and iPad landscape.
  Nested category-tab labels include counts; use `textContains` with role
  `button`. On the Mac open a row's menu before Edit or Remove: a website
  row's is `targets_website_menu`, other rows' read `Actions for <name>`; on
  iOS see the next section.
- Each website mode has one text field, selected with `--role textField`.
  Return submits the add batch and keeps focus; tap `Done` to dismiss the
  keyboard and restore the iOS bottom navigation.
- Use scenario `scrollTo` for offscreen rows on both targets. Do not substitute
  Tab counts or database writes for the real list interaction.
- Prefer `run --scenario <file>` over many single commands on iOS.
- Flows run in English. For a language proof (see
  [localization](../../../../docs/development/localization.md)), set only
  the app's language after the English steps and keep the guest or phone
  English. `<code>` is the language code, such as `pl`:
  - on the Mac,
    `$PC vm exec --line primary --script "defaults write app.posato.macos AppleLanguages -array <code>"`
    and `launch` again (the pause-page helper reads it at once; run
    `close-window` first, and `vm press return` for the first-close notice,
    so Safari's pause page is in front for `vm wait-text`);
  - on iOS, `launch --arg -AppleLanguages --arg "(<code>)" --arg -AppleLocale --arg <code>_<REGION>` (also on the
    test iPhone with `-t device`);
  - on the Mac, `resize-window -t desktop --vm primary --width 400 --height
    780` shows the window at its minimum width for the long-text check;
  - on Android, `adb shell cmd locale set-app-locales app.posato.android --locales <code>`,
    and `--locales ""` afterwards.
  - on every target, `launch --language <code>` does the same as the lines
    above, and on Linux and Windows starts Posato's JVM in the language
    (`-Duser.language`), as a session in that language would; `launch
    --language en` returns the Mac and Android to the system language.

  Press Posato controls by `--id`, which no language changes.

## iOS and the Mac drive differently

Since `DESIGN-004` one shared interface adapts per platform. The Mac keeps the
drawn controls and in-page links; iOS uses the system's navigation and controls.
On iOS:

- Every pushed screen has a bar whose back button reads `Back to <previous
  title>`, for example `Back to Session`, `Back to Schedules`, `Back to Pause
  sets`, or `Back to <set name>`. The Mac's in-page links stay lower case
  (`Back to schedules`, `Back to pause sets`). Session's setup has no Cancel or
  Change duration on iOS; go back with the bar.
- Status labels are sentence case (`No session active`), and screen eyebrows
  such as `YOUR NEXT PAUSE` and `ONE LAST LOOK` are absent; wait for a control
  of the screen instead, such as `Review session` or `Start this pause`.
- A website row edits on a tap and has the system menu button
  `targets_website_menu` (`DESIGN-007`), whose items carry the same ids as
  elsewhere; `swipeLeft` on its text still shows `Remove`, **Open briefly…**,
  and **Daily limit…**. Other rows have no `Actions for <name>` button: an
  app row and a pause set row remove or delete under `swipeLeft` (`Remove`;
  `Rename` or `Delete`). A schedule row
  edits on a tap, and `swipeLeft` reveals `Skip next` and `Delete`. The set
  screen keeps its bar menu, `More actions for <name>`.
- Questions are system alerts: ending a pause early (`Ready to return?`, `End
  session`), deleting a schedule (`Delete <name>?`, `Keep` or `Delete`),
  naming a set (`Save`, `Cancel`), and deleting one (`Delete <name>?`,
  `Delete` or `Move to <set> and delete`).
- Times use the system pickers. A schedule's Starts and Ends are compact pickers
  labelled `Time Picker` (Starts first, value `09:00`): tap one, run
  `adjustWheels` with `["10","30"]`, then tap the element with id
  `PopoverDismissRegion`. Session setup's length is a countdown wheel: run
  `adjustWheels` with `["0","30"]`. The wheels follow a 24-hour clock.
- The pause set is a system pop-up button labelled `Pause set` with the set as
  its value; its menu rows read `<name>, <detail>`.
- Session's selected items open as a pushed screen with `Back to Session` and
  `Edit`; there is no `Close list` or `Filter list`, and the filter field is
  always shown for websites. `About Posato` is an info symbol in Session's bar,
  and in the iPad sidebar in landscape.
- Prefer `flow set`, `flow schedule`, and `flow session`: they follow both
  interfaces.
- Restore data after a mutation. Do not remove proof artifacts during cleanup.

## Proof and skip reporting

- Capture the user action and the resulting state, not only the final screen.
- UI proof is a `snapshot` (or a `wait` naming the element) plus a
  `screenshot` from the run directory.
- Mutation proof includes a read-only second view of the stored value:
  `db query` on the desktop and Simulator, `find` after a relaunch on the
  iPhone.
- Record the feature ID, the target, and the run id with every artifact; cite
  the run directory, never paste screenshots or paths into tracked files.
- Report an unreachable path with the attempted command and the failing
  check. Do not report a skipped entry point as verified through another
  target.

## Feature entry contract

Each feature file starts with an H1 title and one paragraph describing the
user-visible behavior. It then uses exactly four H2 sections in this order.

1. `Sub-features` lists short IDs with one line for each behavior.
2. `How to get to it (user POV)` lists every user entry point.
3. `Driving it with posato-control` starts with `Preconditions:` and uses
   labeled bullets that pair each user action with an exact command and an
   observable result.
4. `Gotchas` lists traps that can waste or invalidate a verification run.

Keep implementation details out of the map. Name only user paths, stable
handles, required state, commands, and observable proof.

## Features

- [Pause sets](./pause-sets.md) covers the set list, creating, renaming,
  duplicating, choosing the default, deleting with Move to <set> and delete, the
  limit of ten, export and import, the set choice in Session and schedules, a
  website's window rule with Session's opening times, and a website's daily
  limit with Session's Daily limit section, Close now, and the close notice.
- [Schedules](./schedules.md) covers adding, validating, skipping, editing,
  turning off, deleting and persisting schedules, device readiness, the
  consent to start on a Mac, breaks, History, and sync.
- [Websites](./websites.md) covers adding, rejecting, editing, removing, and
  persisting exact domains on every target.
- [Application group](./application-group.md) covers automatic creation,
  name preservation, and recovery after a partial metadata-save failure.
- [macOS application mappings](./macos-application-mappings.md) covers the
  desktop-only application picker, driven end to end through the helper
  process, and how to read its result.
- [iOS application mappings](./ios-application-mappings.md) covers the
  device-only Family Controls picker, its access states, and the consent and selection steps the driver runs on the test iPhone.
- [Sessions](./sessions.md) covers setting up, reviewing, starting, ending
  early, and expiring one manual session on every target, what survives a
  relaunch, and the observed blocking and release of a website and an
  application.
- [Sync with iCloud](./sync.md) covers the one consent action, the truthful
  outcomes it reports, joining in either device order, and how a from-empty
  rerun starts in VMs.
- [Folder sync](./folder-sync.md) covers choosing a folder, the pairing
  code, exchange between Mac, Linux, Android, and iPhone through the relay,
  catch-up after a restart, and removal.
- [Linux and Android](./linux-and-android.md) covers installation and first
  run, website and application blocking, the Linux service's self-clear and
  refusal, and Android's background enforcement.
- [Windows](./windows.md) covers the Tart Windows clone, building and
  installing the MSI, onboarding, closing to the tray, and sessions, and the guest checks for
  connections, processes, the service, filters, the Run value, and a foreign
  pipe caller.
- [First install](./onboarding.md) covers the first-run flow (six steps on
  Apple devices, five elsewhere), the skip prelude every fresh launch needs,
  deferred access per platform, the upgrade row, and the degraded iCloud
  outcome.
- [Updates on Mac](./updates.md) covers the update-consent alert, preparing
  the previous release in a clone, the in-app update to the current one, and
  upgrading the previous release's development build on Mac and iPhone.
- [Back navigation](./navigation.md) covers explicit Back, Command-[ and
  Escape, the Mac trackpad swipe, the iOS edge swipe, and Back on Android,
  Linux, and Windows.
- [Help guide screenshots](./help-guides.md) covers `guide capture`: a
  guide's screens with numbered tap markers on each platform and in every
  shipped language.
- [About Posato and licenses](./licenses.md) covers the installed version,
  three offline legal documents, full-text scrolling, return to the selected
  primary destination, and About's login, quit, and notification controls.
- [Help inside Posato](./help.md) covers the offline FAQ under About, the
  "What's new" sheet once after an update, and the "?" buttons that open a
  guide on `posato.app`.
