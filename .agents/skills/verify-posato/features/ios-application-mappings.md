# iOS application mappings

On an iPhone running a development-signed or TestFlight build a person grants
Screen Time access and chooses individual applications through Family Controls.
The shared UI knows only a count, not application names. The Simulator reports
this capability as unavailable.

## Sub-features

- `ios-mapping-access` reports not-determined, denied, restricted, and unavailable
  states without implying authorization succeeded.
- `ios-mapping-choose` opens Choose apps without requiring an existing group.
- `ios-mapping-count` shows the private selection count and Clear selection.
- `ios-mapping-retain` keeps prior choices after Cancel, rejected category/domain
  selection, or authorization loss before Save.
- `ios-mapping-automatic-group` creates Applications after a successful nonempty
  selection only when metadata is absent.
- `ios-mapping-empty` shows Make room beyond the browser.
- `ios-mapping-per-set` keeps choices per pause set: another set has its
  own, Duplicate copies them, deleting a set or an import drops the choices
  of sets that no longer exist, and the unique applications across all sets
  are capped at 50 ("This device already has the maximum number of chosen
  applications.").

## How to get to it (user POV)

- Open Pause sets from the bottom navigation, open a set, and select Apps.
- Read "Choices for this set on this iPhone only" and the real access state,
  then tap Choose apps.
- Allow Screen Time access if requested, choose individual applications, and
  Save. Cancel keeps the previous selection.
- Clear selection removes device choices; it does not delete group metadata.

## Driving it with posato-control

Preconditions:

- Target device, connected and unlocked, with development-team configuration
  in ignored local.properties. Require doctor to pass and a Debug iphoneos build.
- Record existing choices. No manual group creation or token injection is needed.

- **Open Apps:** `$PC tap -t device --text "Pause sets" --role button`, `$PC tap -t device --text-contains "My set" --role button`, then
  `$PC tap -t device --text-contains Apps --role button`.
- **Grant, open, select, save:** `$PC run -t device --scenario tools/posato-control/fixtures/scenarios/choose-app-ios.json`.
  It opens My set's Apps, taps Choose apps, answers the Screen Time consent
  sheets and the passcode when access is still undetermined (those steps are
  optional, so an allowed phone goes straight to the picker), searches
  `Calculator`, taps its switch, saves, and waits for `Apps, 1`. Consent asked
  from the Apps tab must stay in this one driver run; another run in between
  dismisses the pending sheet. `screen-time-consent.json` starts from the
  onboarding Screen Time step's **Continue** (`onboarding_permission_ios_action`),
  which the Apps tab does not show. Do not substitute a fixture or captured token file.
- **Save or cancel:** The app-owned toolbar is drivable with
  `$PC tap -t device --text Save --role button` or the same command for Cancel.
- **Read back:** Capture the app's count with `$PC snapshot -t device --format text --human`
  and `$PC screenshot -t device --name ios-mappings`. Confirm the Apps-tab
  count matches the private-selection row. A cancellation leaves it unchanged.
- **Persist:** Relaunch without fresh, re-enter Apps, and capture the same count.
  After a fresh launch or reset, run `first-install-skip.json` first (see
  [First install](./onboarding.md)).
  The device database is not readable through the driver.
- **Clear:** `$PC tap -t device --text "Clear selection" --role button`.
  Expect Make room beyond the browser and an Apps count of zero.
- **Unavailable:** On Simulator, open Apps and capture
  Choosing apps is not available in this version of Posato. The picker must
  not open; this is not proof of the device-only path.

## Gotchas

- A new XCUITest invocation can dismiss a system alert. Capture it in the same
  scenario as the action that presents it, then request the human step.
- An unchanged accessibility tree does not prove no consent alert appeared.
  Inspect the screenshot; system copy follows the device language.
- Reinstalling can reset authorization and application-container data.
  Do not reinstall or reset a user's device as routine cleanup.
- The maintained store is in the App Group container; the old private-container
  location is only a migration source. Historical captured-token restoration
  is not proof of current selection, automatic group creation, or enforcement.
- Category/web-domain selection is rejected with Choose individual applications
  only and must preserve prior application choices.
- A native selection saved before metadata failure stays on the phone; use
  Enable selected apps after resolving the real failure, not a second picker.
- Simulator runs cannot verify the Family Controls picker.
- A TestFlight build is driven after its installation from TestFlight: skip
  `build` and `install`, because `install -t device` would replace it with a
  development build, and `reset -t device` uninstalls whichever build is present.
