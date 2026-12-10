# `SYNC-028`: A pause started or ended on another Apple device alerts the iPhone by CloudKit push

- **Review tier:** high-risk
- **Tier reason:** account-level signing resources (Push capability on App
  IDs, profiles), a new CloudKit zone and record types that Apple can see,
  and a privacy boundary change: Apple learns which write is a pause start
  or end.
- **Dependencies:** `SYNC-027`
- **Integration group:** one pull request
- **Authority:** release roadmap revision 56 (`user-confirmed` 2026-12-10,
  PR #277); direction after the spike: a visible push on the iPhone for a
  pause start and end, the Mac stays on polling (`user-confirmed`
  2026-12-10)
- **Record:** [`../executions/sync-028-cloudkit-push.md`](../executions/sync-028-cloudkit-push.md)

## Outcome

When a pause starts or ends early on one Apple device, the person's iPhone
shows one generic notice within a minute even while Posato is suspended or
not running, and opening Posato, from the notice or otherwise, applies the
change. The Mac keeps the `SYNC-027` 10-second check.

## Boundaries

- The spike (2026-12-10, twice) showed that a silent push neither wakes a
  suspended iPhone (`dasd` refuses the launch, `pushDisallowed`) nor reaches
  a Mac in a Tart guest. Silent pushes, the Mac push listener, and the
  `aps-environment` of the Mac sync App ID leave this row.
- A separate, minimal CloudKit record outside the encrypted bundle and
  outside the workspace zone, with no workspace content (no set names,
  websites, applications, or device names), written only when a manual
  pause starts or ends early, so that a CloudKit subscription can alert for
  it. Apple then learns that a write is a pause start or end; that is the
  accepted privacy cost. Scheduled pauses start on each device by
  themselves and write no signal.
- The notice text is generic and localized in every shipped language. It
  does not duplicate the `NOTIFY-001` local notices on the same device, and
  the writer does not alert itself.
- A Notification Service Extension that fetches, decrypts, reduces, and
  applies the pause is used only if it fits the extension's limits;
  otherwise the notice brings the change when tapped and at the next
  foreground, and the limit is recorded.
- Polling, folder workspaces, and released clients are unchanged: a client
  that does not know the signal zones never reads them.
- PRIVACY.md, ADR 0006 and 0007 amendments, and the threat-model note are
  drafted `agent-delegated` for the maintainer to confirm in the pull
  request.

## Acceptance

- `AC-01` — A pause started on a Mac VM shows the notice on the unlocked
  test iPhone within a minute with Posato suspended, and again with Posato
  not running; measured.
- `AC-02` — A pause ended early on a Mac VM does the same; measured.
- `AC-03` — One pause shows one notice on the iPhone: the `NOTIFY-001`
  local notice is not added after a remote one, and a device that writes a
  signal gets no notice for it.
- `AC-04` — Opening Posato from the notice applies the change; measured.
- `AC-05` — The signal records carry no workspace content, and removing the
  workspace on the iPhone stops its notices.
- `AC-06` — Without push (notices denied or no subscription), both devices
  still converge through polling.

## Verification

- Spike on the test iPhone (`devicectl` launch, behind Safari; then
  terminated) with a primary Mac clone writing, timestamps from the iPhone
  system log and the guest.
- One representative run per acceptance item on the final build;
  `./gradlew quality` on the final tip.

## Decisions or blockers

- The privacy and ADR texts are `user-confirmed` (2026-12-10): the
  maintainer confirmed them in the pull request.
