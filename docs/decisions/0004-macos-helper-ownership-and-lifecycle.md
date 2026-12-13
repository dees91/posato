# ADR 0004: Define macOS Helper Ownership and Lifecycle

## Status

- **Status:** Accepted
- **Date:** 2026-08-26
- **Decision owner:** Project maintainer
- **Provenance:** `user-confirmed`

## TARGETS-015 budget window amendment

Proposed on 2026-12-12 (`TARGETS-015`), accepted with the
[ADR 0006 amendment](0006-apple-mvp-encrypted-operation-and-convergence.md#targets-015-daily-limit-amendment)
after its independent security review and the maintainer's acceptance in
the `TARGETS-015` pull request. The page is in the
[ADR 0005 amendment](0005-macos-browser-enforcement-and-coexistence.md#targets-015-daily-limit-page-amendment).

- **Open segments.** A `DomainWindowPlan` segment may carry the pair
  period 1, length 1, which means **open for the whole segment** (an
  admitted, unclosed budget window). The application cuts a segment at each
  window's start and end, in addition to part ends; in a segment the state is
  the intersection over the covering parts: blocked when any is blocked, a
  window rule when any has one (an open segment intersected with a rule is
  the rule), and open only when all are open. Other validation is unchanged.
- **Cap.** The application sends, per website, the open intervals that end
  after the request is composed, merged where they touch, at most 8, earliest
  first; later ones wait for the next recomposition, which happens at every
  window boundary while Posato runs (Evaluation triggers). A plan then has at
  most 22 + 2 × 8 = 38 segments, and a valid request never overflows; a plan
  over 38 segments is ignored as before, so its website stays blocked.
- **Remaining minutes.** The Apply gains an optional section after the
  window section: per budgeted held website, its remaining minutes (0 to 120)
  on this Mac's date, sent only while a window could be asked for it (no
  other part keeps it blocked and no break runs). The helper uses it only for the page (ADR 0005
  amendment); it never opens anything. A value out of range drops the entry.
- **Older helpers.** The session helper advertises capability bit `32`, in
  the required parent-helper set as for Replace, so an application never
  pairs with a helper that lacks it. A helper without this amendment would
  reject the pair 1/1 as outside the fixed choices and ignore the plan, which
  keeps the website blocked.
- **Evaluation.** Unchanged: the helper arms its wall-clock deadline at the
  nearest boundary, open segments included, and ends a website's tunnels at
  each change from open to blocked. A window opened, closed, or ignored
  during a pause reaches the helper through Replace, with its clear-and-apply
  fallback (`MACOS-025`).
- **Evaluation triggers.** Superseding "It adds no trigger" of the
  `MACOS-025` amendment for this purpose, the list gains the start and end
  of every budget window and midnight, to refresh Session, the remaining minutes, and the
  plans beyond the cap.
- **Privacy.** As for windows: the plans and the remaining minutes live only
  in the helper's memory while enforcement needs them and never reach the
  root daemon, logs, diagnostics, process arguments, or outcomes.

## MACOS-025 in-place replacement amendment

`user-confirmed` (2026-12-10): proposed in `MACOS-025` after an
independent plan review and a security review, and confirmed by the
maintainer. Until 1.8, a change during a running pause cleared the helper and
applied again, because the helper refuses a configure while it owns an
Apply; the `SCHEDULE-004` probe saw the system proxy off for about
0.2-0.25 s at each change, long enough for a blocked page to load
([wiki](../wiki/topics/macos-enforcement.md#clear-then-apply-gap-schedule-004-measurement)).

- **Replace.** A new helper-only pipe operation, **Replace** (operation
  `17`, capability bit `16` in the required parent-helper set), carries the
  configure payload under the configure deadline and the configure
  validation. The helper takes it only while it owns an applied Apply and
  runs a domain session. The new websites must pass the network
  compatibility check, except that the helper's own proxy is not counted as
  an overlay, and the proxy-chain check against the live settings, which
  already point at the helper's listener. Then, in one step on the
  proxy queue, the listener's held websites, end, and window plans are
  swapped, and every relay to a website the new policy blocks is ended. The
  port stays the same. In every other case, and when a check fails, it
  answers failure without a port and changes nothing, so the earlier
  websites stay blocked.
- **Not an Apply.** Replace sends nothing to the daemon, carries no
  authorization material, and reads no grant. The system proxy tuples, the
  ownership record, the request and session identities, the lease, and its
  renewal stay as they are. Configure stays refused while an Apply is
  owned, and both Apply forms are unchanged. The daemon rejects operation
  `17` before payload handling, as it rejects every helper-only operation.
- **Who requests it.** The application sends Replace only where it would
  otherwise clear and apply a running pause: a set edit during a manual
  pause, a schedule's update, a hand-over between the manual pause and the
  running occurrences, and a release that leaves the other claim. It adds no
  trigger. Retry, recovery after lost status reads, and reconcile still
  clear first, because they start from an uncertain state. A refusal or an
  unreachable helper falls back to the clear and apply, with the outcomes
  of today. A Replace that times out ends the running pause first, as any
  helper request that times out does: the helper restores the proxy and
  exits, and the pause stays off until the fallback or a later status read
  applies it again. When the applications fail after the websites changed, both
  are cleared and the change fails, as a failed Apply does; applications
  that could not be lifted stay held instead, and the change is reported as
  not taken. Application
  blocking keeps its configure, which already replaces without a gap.
- **Why no grant.** The grant authorizes pointing the system proxy at the
  helper's own listener, and Replace does not change where it points.
  Requiring the grant would keep a person without one on the clear and
  apply, with the gap and an administrator prompt at every set edit, and
  would end a running pause at its next change after the grant is revoked.
  Without it, a person without a grant no longer sees that prompt during a
  running pause, and a revoked grant keeps a running pause until it ends,
  as it already does when nothing changes. Code that controls the
  application during an applied pause can change which websites that pause
  blocks, including fewer websites or websites opened through window
  plans, and the end its pause page shows, without a new authorization,
  while the helper still reports the pause applied. It can already end the
  pause, since Restore needs none, so this reach is no wider than
  Restore's, only less visible; the application's clear and the lease
  still end the pause.
- **Correction.** In the TARGETS-013 amendment below, a replacement that
  fails no longer leaves the helper holding its plans in every case: a
  refused Replace keeps them, and the application then clears and applies,
  so a failed re-apply shows the existing attention as before.

## TARGETS-013 window plan amendment

Accepted under delegation: proposed on 2026-11-01 (`TARGETS-013`), passed an
independent security review after fixes on 2026-11-01, and decided on
2026-11-01 by the owner's agent under the owner's explicit delegation of
2026-10-31, as the owner's exception to the `agent-delegated` rule, and
`user-confirmed` by the owner on 2026-11-03 in the `TARGETS-013` pull
request (#221). The rule and its
bound are in the
[ADR 0006 amendment](0006-apple-mvp-encrypted-operation-and-convergence.md#targets-013-set-domain-window-amendment);
the page in the
[ADR 0005 amendment](0005-macos-browser-enforcement-and-coexistence.md#targets-013-window-page-amendment).

- **Apply carries window plans.** The Apply request keeps its domains as
  the full **held** set and gains a list of `DomainWindowPlan`s. A plan
  names one domain of the request and its ordered **segments** up to the
  request's end. Each segment has an `until` instant (epoch milliseconds)
  and an optional rule (period 30, 60, or 120 minutes; length 5, 10, or 15
  minutes).
  - The application cuts a segment at every end of a running part that
    covers the domain. A segment's rule is the intersection
    `(max period, min length)` of the rules of the covering parts still
    running in it; a segment in which any covering part has no rule has no
    rule.
  - Equal cut instants are merged, so segments are strictly increasing.
  - In a segment with a rule the domain is open while
    `wall(t) mod period < length`, where `wall(t)` is the local wall-clock
    `hour * 60 + minute` in the system's current time zone (ADR 0006
    amendment), read at each evaluation; otherwise, after the last `until`, and for a domain
    with no plan, it is blocked until the request ends. This keeps today's
    behavior that the helper holds the union until the latest end.
- **Validation fails closed for invalid data only.** The existing frame
  bounds and the rest of the request are validated exactly as today. Inside
  the window list, a plan is ignored, so its domain stays blocked for the
  whole request, when: its domain is not in the request; another plan names
  the same domain; its segments are not strictly increasing; its last
  `until` is after the request's end; a rule is outside the fixed pairs; or
  it has more segments than the cap. A plan whose segments have merely
  passed is valid. The helper records only a target-free failure category,
  never the domain. The cap is derived from the code's bound on concurrently
  running parts: `ScheduleOccurrences.active` evaluates at most two dates
  (yesterday and today) per enabled schedule, schedules are capped at
  `ScheduleLimits.MAX_SCHEDULES = 10` (in `SchedulePlan.kt`), and one manual
  session can run, so at most 21 parts can cover a domain (a safe over-bound:
  two occurrences of one schedule do not run at once) and a plan has at most
  21 cuts; the cap is 22 segments, so a valid request never overflows.
- **Evaluation in the helper.** The proxy decides each new request and
  `CONNECT` with `blockedNow` at that instant, from the wall clock. The
  helper also arms a wall-clock deadline (`DispatchWallTime`, which keeps
  counting through sleep) at the nearest window boundary or segment `until`,
  and evaluates again on every fire, on wake, and on a clock or time-zone
  change, to end the tunnels of every domain that changed from open to
  blocked (ADR 0005 amendment) and to refresh the presentation decision. A
  monotonic deadline alone is not used, because it stops during sleep. A part's end inside a held request
  therefore changes the domain's state with no new request. The proxy
  settings, ownership lease, and daemon state are unchanged by a window; no
  Apply, clear, or authorization happens at a boundary, so the
  `MACOS-025` clear-and-apply gap does not recur at boundaries.
- **Hidden window versus terminated process.** These are two states.
  - With the window closed, Posato keeps running in the menu bar
    (ADR 0009). The resident evaluator recomposes at part ends, at window
    boundaries (to refresh Session), and on rule changes, as today; a rule
    change during a running part is applied through the existing union
    request path, under the automatic Apply of the `MACOS-029` and
    `SCHEDULE-001` amendments when the request must be replaced. If that
    replacement fails, the helper keeps the plans it holds, the Mac shows
    the existing attention for a pause that is not fully applied, and the
    application retries as for any failed Apply; a removed rule can keep
    opening its website on this Mac until a replacement succeeds or the
    pause ends.
  - With the process terminated (quit, Cmd-Q, crash, or kill), blocking
    stops on this Mac as it does today ("Quitting Posato ends the helper",
    `observed`, ADR 0009 "Blocking stops on quit"). Windows do not change
    that limit. The **closed-app enforcer on the Mac is the session helper of
    a running, windowless Posato**; Mac verification of windows with the app
    closed uses the hidden-window state.
  - `inferred`: because the helper follows segments by itself, a part that
    ends while the evaluator is busy or late still opens a surviving part's
    window on time.
- **Evaluation triggers.** The SCHEDULE-001 list (launch, wake, clock and
  time-zone change, every minute, break end) gains a window boundary of any
  held domain, used only to refresh Session; enforcement does not depend on
  it, and the menu is unchanged.
- **Privacy.** The helper holds window plans only while enforcement needs
  them, beside the selected-domain set, and discards them at clear, restore,
  and session end. Plans never reach the root daemon, logs, diagnostics,
  process arguments, or outcomes.

## MACOS-029 automatic re-apply amendment

`user-confirmed`: accepted by the maintainer on 2026-10-26
([`MACOS-029` execution record](../tasks/executions/macos-029-self-recovery.md)),
after a lost helper left a pause unenforced until the person pressed
**Retry**.

The resident application may also request Apply with grant without a
person's action to restore a pause that is already active in this Mac's
record (started here, received from a linked device, or found at launch or
wake), under the same conditions as a scheduled start: a Status confirms the
grant, the automatic-start consent is valid, and this account has the
console. Each loss gets at most three attempts, spaced over about a minute;
when they fail, or the conditions do not hold, the Mac shows Resume
restrictions as before. This replaces the SCHEDULE-001 "Received sessions"
rule and the sentence that a login launch or relaunch never re-applies
without a foreground Apply. The reach is that of a schedule: Posato's own
proxy, for a pause the person or a linked device started, with End early
always available.

## MACOS-031 lease renewal amendment

`user-confirmed`: accepted by the maintainer on 2026-10-25 after a busy Mac
delayed the daemon for 5.4 s and one late renewal ended a pause
([`MACOS-031` execution record](../tasks/executions/macos-031-helper-resilience.md)).
A renewal that only times out is retried on the next period, and the helper
gives up only when no renewal has succeeded for the daemon's 15 s lease; a
rejected, malformed, or failed renewal still ends it at once. The daemon's
lease, connection invalidation, and Restore are unchanged. The renewal
paragraph in the [MACOS-003 implementation amendment](#macos-003-implementation-amendment)
carries the wording.

## MACOS-024 loopback proxy exceptions amendment

`user-confirmed`: proposed and accepted by the maintainer on 2026-09-30
(`MACOS-024`, `AC-04`), with decisions D1 to D7 recorded in the
[`MACOS-024` execution record](../tasks/executions/macos-024-loopback-exceptions.md). The listener
change that serves clients which ignore the exceptions list is in the
[ADR 0005 amendment](0005-macos-browser-enforcement-and-coexistence.md#macos-024-loopback-amendment).

### What changes

Posato owns a third atomic group in the recorded service's proxy
configuration: the presence and value of `ExceptionsList`.

- **Apply.** The applied list is the baseline list with each of `localhost`,
  `127.0.0.1`, and `::1` that is not already present appended in that order.
  "Present" means an exact, case-sensitive string match; `127.0.0.0/8` or
  `[::1]` does not count. Existing entries and their order are kept and no
  duplicate is added. When the baseline already holds all three, Posato
  writes no change to the list, but the list is still compared like any
  owned group. `ExcludeSimpleHostnames` and every other key stay untouched.
- **Compare-and-swap.** The locked re-read, comparison, single resulting
  dictionary, commit, apply, and full verification described under
  [Durable ownership and atomic proxy mutation](#durable-ownership-and-atomic-proxy-mutation)
  cover the exceptions group together with both tuples.
- **Restore (D1).** A list that equals the applied list returns to its
  baseline presence and value. A list that already equals the baseline is
  kept and is not a conflict, as for the tuples; this covers a crash after
  the restoring commit and a person who removed the entries themselves. Any
  other list, including one Posato cannot read or represent, is an
  out-of-band change: its key is left untouched, the state becomes durably
  `recoveryRequired`, and each tuple is still restored only if it remains
  exactly Posato-owned. No hybrid list is written. A preserved list may still
  contain the loopback entries.
- **Active ownership check (D2).** Every version 2 record compares the list.
  A list that no longer equals the applied list, including a changed list
  when nothing was appended, is an owned-group mismatch, like a tuple
  mismatch: it ends the active-enforcement claim and starts restoration.
- **Durable state (D3, D5).** The state schema becomes version 2. The list
  itself is never stored. Version 2 adds only the baseline presence of the
  key, a SHA-256 digest of the baseline list, a SHA-256 digest of the applied
  list, and which of the three fixed entries Posato appended. Restore
  recognizes the applied and baseline lists by digest and removes exactly the
  appended suffix, or the whole key when the baseline had none. A version 1
  record remains readable and means that Posato owns no exceptions change;
  every rewrite of it keeps that meaning. An older daemon treats a version 2
  record as an unknown schema, which is `recoveryRequired`, never empty. The
  state file path is unchanged.
- **Digest and validity rules.** A list digest is SHA-256 over the entry
  count and, for each entry in order, a length prefix and the entry's raw
  UTF-8 bytes, without Unicode normalization; lists are compared by these
  bytes, never by string equivalence. An absent key has no baseline digest.
  Before writing a restore, the daemon recomputes the digest of the locked,
  re-read current list without the appended suffix and requires it to equal
  the baseline digest; otherwise the outcome is `recoveryRequired`. A
  version 2 record is valid only when both present digests are 32 bytes,
  the appended entries are an ordered subsequence of `localhost`,
  `127.0.0.1`, `::1`, an absent baseline key means all three were appended,
  and no appended entries means equal digests. A version 1 record has none
  of these fields. The resulting dictionary, including a leave-untouched
  exceptions target, is always built from the locked re-read.
- **Bounds (D4).** A baseline list with more than 256 entries, an entry
  longer than 2,048 UTF-8 bytes, a non-string entry, or a non-array value
  fails Apply before any record or system change, with the same
  incompatible-network outcome as an enabled proxy.
- A confirmed-absent service (`MACOS-020`) still holds nothing Posato-owned,
  including the exceptions group.

The privacy rule above is unchanged: the digests are derived values of a
list that stays in SystemConfiguration, and no domain from the list enters
Posato state. Update and maintenance readiness still depend only on the
ownership phase, which reaches Idle only when no owned group remains.

## SCHEDULE-001 automatic scheduled Apply amendment

Accepted: `user-confirmed`: accepted by the maintainer on 2026-09-27 (proposed 2026-09-26, `SCHEDULE-001`, delegated night mandate). An
independent security review passed after its Required findings were folded
(2026-09-27). `SCHEDULE-002`
implements it.

- **Supersedes.** This amendment rewrites the sentences that
  limit the grant to the person's own start and Resume: "Who may request it"
  in the MACOS-014 amendment and the PR #92 note above (both already carry
  the conditional wording), and the ADR 0009 sentences named in its own
  amendment.
- **What changes.** The resident application may request **Apply with
  grant** without a person's action, but only when all of these hold:
  - an occurrence of an enabled, synchronized schedule is due;
  - its skip and end facts, and the local terminal marker, do not cover it;
  - the local automatic-start consent is valid.
- **Consent.**
  - It is recorded only when the person actively chooses the unified setup
    action, or actively accepts the one-time upgrade offer after a grant made
    through `MACOS-014`. Dismissing or deferring the offer never counts.
  - The wording names automatic starts "including schedules added on your
    other devices".
  - It is valid only while a flagged Status confirms the caller's grant
    entry. Revoke, Disable, Remove, and any Status that reads the grant as
    absent or unknown clear it, so a later grant needs the consent again.
- **What stays.**
  - The daemon's checks are unchanged: the peer user, account, and Mac; the
    console user; both exact rules; the fixed proxy host; and the helper's own
    listener port.
  - The helper still refuses the grant paths when a Java option variable was
    in the application's launch environment.
  - The prompted Apply is never used for a schedule. A refused or missing
    grant leaves the Mac in "setup required", with no dialog.
- **No new root authority.** No reason code is added to the wire. It would
  record only what the application claims. The daemon's authority stays as
  narrow as for a person's start: Posato's own proxy values, cleaned up by
  the lease and Restore.
- **Console user.** Before requesting Apply, the application checks that its
  user owns the console. While another account is in front, the occurrence
  waits, and this is never shown as "Setup required" or notified as a
  failure. A console refusal from the daemon is classified the same way. A
  locked screen keeps the same console user.
- **Received sessions.** `superseded` by the MACOS-029 amendment above.
  `RESUME_REQUIRED` for a session received from
  another device stays, as a user-experience rule, not a security control:
  the grant already lets schedules apply without a person. A received manual
  session is not enforced by a running occurrence. When the occurrence ends
  while that session is still active, the Mac returns to `RESUME_REQUIRED`
  for it.
- **Threat-model delta.**
  - **Linked devices.** Schedule operations come from the person's own
    linked devices (ADR 0002 trust). Any linked device, or anyone using one,
    can now make this Mac block on a schedule without local action. The reach
    is bounded: Posato's own blocking, **End early** always available
    locally, and a notification naming the schedule.
  - **Code running as the grantee.** It could already start a session
    (`T-07`). Automatic starts add timing, not reach.
  - **No prompt at due time.** No administrator dialog can appear at a due
    time, so a scheduled start cannot be used to train people into
    approving unexpected prompts.
- **On acceptance.** The threat model rows `TB-04` and `T-07` name
  schedule-driven Apply and the linked-device residual.

## Unified Mac setup note (PR #92)

`user-confirmed` (2026-09-26, PR #92): the opt-in below becomes one effect of
the guided **Set up Posato on this Mac** action that `ONBOARDING-004`
delivers, instead of a separate switch the person has to find. The grant, its
binding, its revocation, and its fail-closed rules are unchanged. The action
still asks a fresh administrator for the standing right, and This Mac keeps a
control to revoke it without a password. The grant authorizes the person's own
start and **Resume restrictions**. Once the `SCHEDULE-001` amendment is
accepted, it also authorizes due scheduled occurrences under the recorded
automatic-start consent. No other automatic Apply exists.

## MACOS-014 standing Apply grant amendment

`user-confirmed` (2026-09-26). The maintainer chose the mechanism and the
opt-in, recorded in the
[`MACOS-014` brief](../tasks/specifications/macos-014-authorization.md). An
independent security review passed after its Required findings were
resolved. The maintainer accepted this amendment, with the JVM hardening
below made part of it rather than optional. `MACOS-014` implements it.
[Authorization of Apply and cleanup](#authorization-of-apply-and-cleanup)
states the resulting rule.

### What changes

A person can opt in once, with a fresh administrator authentication, so that
later Apply requests from their own Posato need no administrator prompt. The
daemon records that decision as a root-only standing grant. A grant
authorizes Apply with the fixed proxy host and the port of the helper's own
running listener only.

It changes nothing else:

- the daemon's operation allowlist and fixed proxy values;
- durable ownership, the lease, reconciliation, and Restore;
- Enable, Repair, Disable, and Remove, except for the grant duties below;
- the rule that Restore and cleanup accept no bearer material.

### Opt-in right

The opt-in uses a second custom right:

```text
app.posato.macos.proxy.standing-apply
```

Its compiled definition equals the Apply right: class `user`, group `admin`,
`authenticate-user`, not `session-owner`, not `shared`, no `allow-root`, the
30-second transfer bound, and version 1. A separate name keeps one prompted
Apply from ever becoming a standing grant, and lets the prompt name what the
administrator allows.

The daemon owns this definition as it owns the Apply right:

- Enable and Repair install or converge both rights. Status verifies the
  Apply right as today and reports separately whether the standing right is
  present and exact.
- A daemon enabled by an earlier version has no standing right and stays
  `ready`. The opt-in first sends **Prepare grant**, which installs the
  standing right only when it is absent. A mismatched rule fails closed;
  only Repair replaces it.
- Remove removes and verifies the absence of both rights. An older daemon
  after a downgrade removes only the Apply right and leaves the standing
  right in the authorization database. The rule alone authorizes nothing,
  and a later Enable deletes any record because the Apply right is absent.

### Operation support

**Prepare grant**, **Grant**, **Revoke grant**, and **Apply with grant** are
four new operations in the fixed operation set. Protocol major version 1
stays. Status reports a capability flag for them. The application and helper
send them only when Status from the running daemon shows that flag. An older
daemon is never sent an operation it cannot decode. The daemon returns the
flag and the caller's grant state only when the Status request asks for them,
so an older helper still decodes the fixed-length Status reply it expects. A
version-skew test covers both directions.

### Opt-in operation

1. The helper sends **Prepare grant** (no administrator).
2. The helper obtains the standing right with interaction allowed and sends
   only its external form with **Grant**, over the authenticated connection.
3. The daemon validates and destroys the form under the same one-use rules as
   the Apply form. The form is bound to the connection, request, and session;
   it is never persisted, logged, or replayed, and every owned copy is zeroed.
4. The daemon takes the grantee from the connection, never from the payload:
   - the effective user ID of the XPC peer;
   - that account's generated UID, resolved with `mbr_uid_to_uuid`;
   - the Mac's platform UUID.

   It requires the peer to be the current console user, then writes the
   grant entry atomically. When all 8 entries are in use and none is stale,
   **Grant** fails closed and writes nothing.

The daemon reads the effective user ID from the connection that delivered
the current message (`NSXPCConnection.current()`). It never caches the value
per connection and never resolves a user ID through a process ID. The code
signing requirement is already checked on every message against the sender's
audit token. There is no console user, the console user is `loginwindow`, or
the console user has another user ID: each fails closed. The console check
keeps other accounts out, including SSH sessions and accounts switched to the
background. It does not prove that the screen is unlocked.

**Grant** neither reads nor changes proxy ownership.

**Prepare grant**, **Grant**, and **Revoke grant** are idempotent by value
and are not part of `reconcile`. The helper settles an unknown outcome by
reading Status back. The switch shows the grant as on or off only as Status
confirms. When the daemon cannot be reached, the switch shows that the state
is unknown.

### Grant record

The record is `/Library/Application
Support/Posato/ProxySettings/apply-grant-v1.plist`. It is kept apart from
`ownership-v1.plist` so that the ownership schema stays unchanged. It uses
the same file protections:

- root owner, mode `0600`, and one link;
- no symbolic-link following;
- atomic replacement with `fsync`;
- exclusion from backup.

It contains only:

- a schema version;
- at most 8 entries, each holding a user ID, the account's generated UID, the
  platform UUID, and the grant time.

It holds no names, no authorization material, and no secret. Nothing in it
works as a bearer token.

### Grant-authorized Apply

**Apply with grant** carries only the port and no authorization material.
It is an Apply everywhere except in how it is authorized:

- its canonical input digest is Apply's digest over the port, not a digest
  of its own operation code, so one intent keeps one identity however it was
  authorized;
- the connection that sent it owns cleanup;
- the lease starts, and the helper renews it as for Apply;
- the fail-closed Apply response applies;
- an unknown outcome reconciles with the original operation `apply` and
  Apply's digest.

The helper refuses **Apply with grant** when the application's launch
environment could have loaded foreign code into it (see "JVM hardening"). It
returns `standingGrantUnavailable`, and the prompted path stays available.

The helper rejects both Apply forms unless the port equals the port of its
own running loopback listener. It checks this before it obtains
authorization or forwards anything. Without that check, code that controls
the application could point the system proxy at a listener of its own for
the moment before the helper's chain validation restores it. With a grant,
that would need no administrator and could repeat.

The daemon checks, in order:

1. the ownership preflight, as for Apply;
2. the exact Apply right;
3. the grant record: it must pass the file and schema checks;
4. an entry for the peer's effective user ID;
5. that the entry's generated UID equals the account's current one;
6. that the entry's platform UUID equals this Mac's;
7. that the peer is the current console user;
8. the exact standing right.

Only then does it mutate, and it starts the lease as today.

Any failed check returns a new stable category, `standingGrantUnavailable`,
before any durable claim or side effect. The application may then retry the
same request identity through the prompted Apply. That is allowed because it
requests grant-authorized Apply only after the person acts (next section).

### JVM hardening

The Posato application runs on a Java virtual machine. Without hardening,
any code running as the same user could load itself into the signed
application and request **Apply with grant** directly. Two measures close
the launch and runtime routes:

- The packaged application starts its virtual machine with
  `-XX:+DisableAttachMechanism`, so the Java attach mechanism (`jcmd`, agent
  loading into a running process) is off. Packaging verification checks the
  option.
- At startup, the helper reads the launch environment of its parent (the
  environment the parent was started with, through `KERN_PROCARGS2`). When
  it contains `JAVA_TOOL_OPTIONS`, `_JAVA_OPTIONS`, or `JDK_JAVA_OPTIONS`,
  the helper refuses **Apply with grant** and **Grant**. The check runs in
  the helper, outside the virtual machine, because the virtual machine reads
  those variables and loads any agent before Posato's own code runs. Other
  operations, including the prompted Apply, are unchanged, so a person who
  sets these variables for other reasons can still use Posato with the
  administrator prompt.

The hardened runtime already blocks `DYLD_` variables and debugger
attachment in release builds. The application keeps `allow-jit` for the JVM.
The application and its unprivileged helper also carry
`com.apple.security.automation.apple-events` for the existing ADR 0005 browser
presentation role (`MACOS-022`); the privileged daemon carries no entitlement.
Automation still requires a separate user decision for each browser.

### Who may request it

The daemon cannot tell whether a person acted. The application therefore
keeps the ADR 0009 rule. It requests grant-authorized Apply only for:

- the person's own start of a session;
- the person's own **Resume restrictions**: after a relaunch, a wake, a login
  launch, or adopting a session from another device;
- once the `SCHEDULE-001` amendment is accepted: a due occurrence of an
  enabled schedule under the recorded automatic-start consent. At most one
  attempt runs per trigger (launch, wake, clock change, minute tick, the end
  of a break) per occurrence, and a failed attempt waits for the next
  trigger. The break-end trigger is `user-confirmed` (2026-10-30,
  `SCHEDULE-007`): it adds a time at which the same condition is evaluated,
  not a new condition, privilege, or prompt.

The menu, a login launch, and synchronization never request any Apply by
themselves, and there are no other automatic retries.

### Revocation

- **Switch off.** **Revoke grant** needs no administrator. It deletes only the
  entry for the peer's own user ID, is idempotent, and leaves other accounts'
  entries in place.
- **Remove from this Mac.** After `Idle`, the daemon deletes the whole grant
  record and verifies it is gone before removing the rights. Reconciling a
  Remove verifies that too.
- **Disable.** Deletes the whole record, so enabling again asks for a new
  opt-in. Only Disable does this, never the Restore that ends a session,
  although the daemon runs both on one path today. Disable verifies that the
  record is gone, and a reconciled Disable repeats the deletion and the
  check. Turning the background item off in System Settings does not run
  Disable, so the record stays.
- **Rule lifecycle.** The daemon deletes the whole record first when either
  of these happens:
  - Enable finds the Apply right absent and installs it;
  - Repair replaces either right.

  A missing or mismatched right means a Remove or tampering took place.
- **Unusable record.** A record that fails the file or schema checks is never
  used. Revoke, Disable, Remove, and Repair delete it.
- **Stale entries.** An entry whose generated UID or platform UUID no longer
  matches is ignored and dropped at the next write.

An update keeps the grant because the signed identity and daemon label stay
the same. That is intended. Moving the application to the Trash without
Remove leaves the record and rules, as it already leaves the Apply rule. A
reinstall of the same signed Posato for the same account then finds the grant
again. Status reports the grant for the peer, so the switch shows the true
state and the person can turn it off.

### Threats

| Threat | Handling | Residual |
| --- | --- | --- |
| Another local user | The grantee comes from the XPC peer's effective user ID, never the payload. Entries are per account and bound to the generated UID. Apply requires the console user. Revoke deletes only the caller's own entry. The record is root-only. | The proxy is system-wide. While the grantee's session is active, fast user switching leaves it in place for other accounts. That already happens with prompted Apply; the grant only removes the administrator step before each session. |
| Compromised non-admin process under another account | It cannot match the peer user ID. Without the helper's signature it cannot open the XPC connection. | None new. |
| Compromised non-admin process under the grantee's account | Only the signed helper passes the XPC requirement. The helper accepts only a signed Posato parent and only the port of its own listener. The daemon applies only the fixed proxy values, and the lease and Restore clean them up. | `T-07`: code running as the grantee that the person has given Accessibility access can drive Posato's interface and start a session without an administrator. The JVM hardening above closes loading code into the application through the attach mechanism or the Java option variables. Such code can still copy the bundle, edit the copy's `Posato.cfg`, launch the copy, and restore the file before the helper starts, so the helper's static signature check passes. `KERN_PROCARGS2` also reads the parent's live copy of its launch environment, so an agent that is already running could erase its own variable before the helper starts. Its reach stays applying Posato's own proxy without a prompt. |
| Replay | **Apply with grant** carries no bearer material. The opt-in form keeps the one-use rules. Durable identities reconcile duplicates. | None. |
| Grant theft | The record has no secret and is root-only. Its entries are bound to the account's generated UID and this Mac's platform UUID. Copying or editing it needs root. | `R-02`: an administrator or root can create a grant. |
| Stale grants after removal, reinstallation, or account deletion | The revocation rules above, the generated UID binding, and deletion when a rule goes missing or changes. | Trash without Remove followed by a reinstall keeps the grant. Status shows it, and the switch or Remove clears it. |
| Rule tampering | Only root changes the authorization database. A missing or mismatched right deletes the grants. | `R-02`. |
| Silent apply | The application rule in "Who may request it", protected by the JVM hardening. A check in the daemon cannot see whether a person acted. Automatic Apply restores only a pause already active in this Mac's record, under the scheduled-start gate (MACOS-029 amendment). | `T-07`: code with Accessibility access, as in the row above. A linked device can make this Mac apply a manual pause again, not only a schedule. A break adds its end as an Apply trigger. A grant revoked during a break keeps this Mac released until the occurrence ends, which **Quit Posato** and **End early** already allow (`SCHEDULE-007`, `user-confirmed` 2026-10-30). |
| Version skew | The new operations are sent only when Status reports the capability flag; otherwise the application uses the prompted path. An older helper never requests a grant. | After a downgrade, Remove leaves the standing right in place. It authorizes nothing by itself. |
| Lost reply | Grant, Revoke, and Prepare are idempotent. Status settles them, and the switch shows only what Status confirms. | None. |

### Verification

Written failing first, isolated tests cover:

- record parsing, including the schema, size, and file checks;
- binding to the user ID, generated UID, platform UUID, and console user;
- every revocation path, including Revoke deleting only the caller's own
  entry;
- deleting the record when a rule changes, and only on Disable, never on
  Restore;
- that a rejected grant-authorized Apply leaves no durable claim;
- **Apply with grant** counting as Apply for the lease, cleanup ownership,
  the fail-closed response, and reconciliation;
- the helper rejecting a port other than its own listener's;
- the helper refusing **Apply with grant** and **Grant** when the parent's
  launch environment contains a Java option variable;
- a lost Revoke reply leaving the switch on until Status confirms;
- a wrong peer or user, and no console user or `loginwindow`;
- a full record.

End-to-end verification follows the brief.

End-to-end verification also shows that `jcmd` cannot attach to the
packaged application, and that a launch with a Java option variable falls
back to the prompted path.

### Applied on acceptance

- [Authorization of Apply and cleanup](#authorization-of-apply-and-cleanup)
  now authorizes Apply by either the one-use form or a standing grant.
- The fixed operation set in the
  [MACOS-003 implementation amendment](#macos-003-implementation-amendment)
  includes the four operations.
- The threat model rows `TB-04`, `T-07`, and `T-08` name the grant and its
  residual.
- [`PRIVACY.md`](../../PRIVACY.md) is checked for the local, root-only user
  ID and generated UID. Neither leaves the Mac.

## MACOS-011 in-app update amendment

`user-confirmed` (2026-09-22, [ADR 0008](0008-macos-update-delivery.md));
applied on 2026-09-25 by `MACOS-011` after the verified delivery recorded in
its execution record.

The in-app update path uses Sparkle as specified by ADR 0008. Before passing
an Install continuation that can begin downloading, extracting, or installing,
Posato atomically acquires maintenance admission with the no-active-session
check. It rejects every new Apply or Resume, including synchronization-driven
attempts and retries. It reconciles unknown helper outcomes, confirms that
both proxy tuples are no longer Posato-owned, reaches Idle, and completes the
old helper and companion shutdown needed for replacement. Best-effort close,
process disappearance, and absent registration alone do not prove cleanup.

Maintenance admission remains closed while bundle replacement is possible,
including after cancellation, ordinary quit, crash, or relaunch. A Sparkle
dismissal, aborted cycle, or relaunch callback is not sufficient evidence to
admit enforcement. Reopening admission requires positive evidence of either
successful replacement, or termination of the exact installer with no pending
replacement, followed by native ownership and compatibility revalidation.
An enabled service must be ready and Idle before another Apply. A previously
disabled or never-enabled service remains disabled; updating does not grant
permission or silently enable it. Any uncertain outcome retains the gate and
an action-required recovery state.

The 2026-09-15 registration exception remains valid for an unchanged daemon
label, BundleProgram, and compatible executable set. Changes to those values
or an incompatible protocol require a separately verified re-registration
path after cleanup; they cannot use that exception. Unknown state schemas,
mismatched signatures, or incomplete restoration never permit replacement or
silent reset. No active session is ended by the updater. A session arriving
while an admitted update is running does not bypass maintenance admission;
after relaunch, existing administrator-approved Resume rules still apply.

MACOS-011 must prove safe installation, cancellation, and restart recovery
before release. If supported Sparkle mechanisms and exact owned-process
observation cannot establish the required facts, delivery is blocked pending
a maintainer decision. This does not authorize private Sparkle APIs, a fork,
a custom installer, or a weaker fallback. Manual quit, replace, and open
remains the route from version 1.0 to the first updater-capable build.

## SYNC-003 amendment

`user-confirmed` (2026-08-28):
[ADR 0007](0007-apple-workspace-bootstrap-and-native-sync-boundary.md) assigns
CloudKit and synchronizable-Keychain access to the distinct
`app.posato.macos.sync` companion. The enforcement helper and root daemon retain
no synchronization entitlement, workspace key, secure store, or mailbox
responsibility.

## MACOS-002 amendment

`user-confirmed` (2026-08-26):
[ADR 0005](0005-macos-browser-enforcement-and-coexistence.md) resolves the
deferred macOS browser matrix, exact-domain proxy behavior, fixed presentation,
proxy and network coexistence, transient-data, failure, and network-transition
contract. This amendment changes no process, privilege, IPC, authorization, or
durable ownership boundary accepted here. MACOS-004 owns implementation and
physical evidence for ADR 0005.

## MACOS-003 implementation amendment

`observed` (2026-08-28): MACOS-003 fixes the launch daemon identifier, launchd
label, and Mach service name to `app.posato.macos.proxy-settings`. The nested
provider is
`Posato.app/Contents/Helpers/PosatoMacOSHelper.app`, and its daemon executable
is `Contents/Resources/PosatoProxySettingsDaemon` relative to that provider.
The daemon uses `BundleProgram`, a background process type, umask `0077`, and
`KeepAlive` only when the previous exit was unsuccessful.

The private pipe and XPC representations share binary protocol major version
1. Pipe frames are limited to 512 KiB, XPC messages to 64 KiB, deadlines to 120
seconds, identifiers to 16 bytes, and one connection to 256 operations. The
fixed operation set is status, enable, repair, apply, restore, disable, remove,
reconcile, and lease renewal. The MACOS-014 amendment adds prepare grant,
grant, revoke grant, and apply with grant. Version 1 requires its fixed capability bit,
strictly increasing sequences, elapsed deadline propagation, and bounded
cancellation followed by exact helper-process termination when the transport
cannot acknowledge it. Unknown outcomes reconcile the original operation and
SHA-256 canonical input digest under the same request and session identities.
The root ownership record is fixed at `/Library/Application
Support/Posato/ProxySettings/ownership-v1.plist`.

The daemon installs or verifies the exact Apply right during Enable before
reporting ready, verifies it during Status, and removes it only after successful
Idle cleanup; only explicit Repair may replace a mismatched existing rule. The
XPC listener installs its exact helper signing requirement before a delegate can
accept a connection. Failed cleanup keeps connection ownership and service
registration intact. Renewal requires the durable session and request owner.
Periodic renewal uses a separate authenticated XPC connection that never owns
cleanup. The helper rotates that connection before its 257th operation while
keeping the original Apply connection open as the cleanup owner. A rejected,
malformed, or failed renewal invalidates the ownership connection and
terminates the helper nonzero. A renewal that only times out is retried on
the next period; the helper gives up the same way only when no renewal has
succeeded for the daemon's lease length (15 s). The daemon's lease is
unchanged, so restrictions still end within the same bound when the helper is
gone (`MACOS-031`, `user-confirmed` 2026-10-25).
When the daemon is unavailable, registration or rule absence alone never proves
cleanup. Apply preflights the exact durable session, request, and canonical
input digest before authorization so a rejected peer cannot acquire another
request's cleanup ownership. The daemon passes that verified fact explicitly
to per-connection lifecycle state; a reported global phase alone never grants
ownership. Durable records are validated semantically before use, and proxy
mutation verifies the complete resulting dictionary rather than only the owned
tuples.

`observed`: a zero-second Authorization Services credential timeout could not
carry the freshly granted right across the helper-to-daemon process boundary;
`authd` treated it as expired before the daemon could validate it. The concrete
rule therefore has a 30-second maximum credential-validity window solely for
that transfer. It remains non-shared, the helper obtains it immediately before
one Apply, the daemon cannot present authorization UI or extend the rights,
and both processes release the reference after the reply while the daemon
destroys the right and both processes zero every owned copy of the external
form and encoded request material. This corrects the earlier zero-timeout
implementation detail without changing the one-Apply authorization boundary.

## TARGETS-003 implementation amendment

`observed` (2026-08-31): application selection is operation `10` on the
authenticated parent-to-normal-user-helper pipe only. That pipe requires
protocol capability bits `1|2`; the existing lifecycle capability remains bit
`1`. Selection may use a 30-minute deadline for a person-controlled AppKit
panel. Every lifecycle frame and helper-to-daemon XPC frame retains the
120-second maximum.

The normal-user helper verifies every selected bundle across all architectures,
rejects ad-hoc signatures and Posato itself, and returns bounded display names
plus binary designated requirements as one atomic batch. The JVM stores only
SHA-256 identifiers, display names, and exact requirement bytes in a separate
owner-only local SQLDelight database. These identities never enter semantic
policy, synchronization, diagnostics, or the root daemon. Daemon decoding
rejects operation `10` before payload handling. Helper-to-daemon XPC has no
capability handshake; it retains the existing protocol version, 120-second
deadline maximum, and lifecycle operation allowlist.

## Context

The arm64 macOS 15-or-later MVP runs its product UI, policy, and orchestration
in the Compose Desktop JVM application. Native enforcement still needs Apple
application observation, a loopback proxy, privileged SystemConfiguration
mutation, authenticated local IPC, and recovery after the foreground
application or one of its native processes fails.

[ADR 0003](0003-mvp-application-architecture-baseline.md) accepted a separate
signed native-helper boundary but deliberately deferred its language,
privilege split, installation, update, recovery, and removal lifecycle. The
[Apple MVP threat model](../security/apple-mvp-threat-model.md) additionally
requires least privilege, authorization for every privileged operation,
bounded authenticated IPC, exact ownership of system mutations, repeatable
cleanup, and redacted outcomes. The accepted
[diagnostics policy](../security/diagnostics-and-support-data.md) excludes
browsing history, domains, application identities, process identifiers,
authorization material, paths, and raw native errors from routine records.

`observed`: the final feasibility spike at enforcement revision
`bcdc8ce9b91ecb7569c2d98b568d5fd64c25455c` demonstrated a Swift child helper,
a loopback proxy, SystemConfiguration apply and exact cleanup, code-signing
relationship checks, bounded request identity, repeated application
termination, and crash-oriented lease recovery on one physical Mac. It also
used a temporary root command and narrow `sudoers` grant that were explicitly
not production installation mechanisms. The current read-only research
checkout does not change those enforcement files after that revision.

The product needs the smallest production boundary that preserves those safety
properties without copying the spike runtime or placing parsing and product
policy in a root process.

## Decision

### Process and language ownership

macOS enforcement uses the existing JVM application and two narrow Swift
executables:

```text
Compose Desktop JVM application
    product policy and session intent
        |
        | private inherited pipes
        v
app.posato.macos.helper
    short-lived, normal-user session helper
    loopback proxy, application observation, native presentation
        |
        | authenticated NSXPC Mach service
        v
Posato proxy-settings launch daemon
    root, Service Management owned
    SystemConfiguration ownership and recovery only
```

The JVM application and shared Kotlin remain the only owners of product policy,
selected targets, session meaning, and user-visible orchestration.

The signed session helper `app.posato.macos.helper` runs with normal user
privilege only while an enforcement session or its required cleanup is active.
It owns the loopback proxy, native application observation and termination, and
later browser-presentation mechanisms. It has no durable security store and no
authority to mutate system proxy settings directly.

The signed launch daemon runs as root and owns only these operations:

- install, verify, and remove the fixed Posato Authorization Services rule;
- prepare, apply, inspect, reconcile, and restore Posato-owned proxy settings;
- read and write the minimum durable proxy-ownership state; and
- report bounded status and redacted outcome categories.

It does not receive domains, application identities, browser events, arbitrary
paths, executables, commands, or shell text. It has no network listener and
owns no synchronization, product policy, proxy forwarding, application
observation, or presentation behavior.

Swift is selected for both executables because Service Management, XPC peer
requirements, Authorization Services, SystemConfiguration, and AppKit are
native Apple boundaries with direct Swift support, and the spike verified the
relevant mechanisms in Swift. A Kotlin/Native implementation would add a
second Kotlin runtime and build, interop, packaging, and debugging surface
without moving shared product policy out of Kotlin. This is a Kotlin-first
ownership decision, not a language-count goal.

### Installation and service states

The application embeds the signed launch daemon and manages it with
`SMAppService`. Registration happens only after an explicit foreground
**Enable macOS enforcement** action. Enforcement does not start until the
service is registered, any required System Settings approval is complete, the
exact signed peers and supported protocol are verified, and the authorization
rule is ready.

The product exposes at least these stable service states:

- `notRegistered`;
- `approvalRequired`;
- `ready`;
- `unavailableOrIncompatible`; and
- `recoveryRequired`.

Unknown helper identity, protocol major version, capability set, durable-state
schema, registration status, or authorization-rule definition fails before a
new mutation. Registration is not repeated for each session. This decision
adds no `sudoers` rule, `SMJobBless` path, shell command, custom installer,
custom updater, or custom watchdog.

Authorization Services plus a root launch daemon select a non-sandboxed macOS
architecture. [RELEASE-001](../tasks/mvp-roadmap.md) owns the eventual
distribution verdict, but an incompatible distribution channel cannot be
selected without revisiting this decision.

The exact daemon bundle identifier, Mach service name, launchd property-list
policy, build wiring, and embedded path are fixed and reviewed by
[MACOS-003](../tasks/mvp-roadmap.md) before implementation. Each must remain
inside the `app.posato.macos` namespace and must not be caller-selectable.

### JVM-to-session-helper boundary

For enforcement, the application launches only `app.posato.macos.helper` from
its signed bundle at a fixed embedded path. The application verifies the
expected helper identity
before use; the helper verifies the expected signed parent identity and package
relationship before accepting a frame.

The processes communicate over private inherited pipes rather than a named
socket or network port. The contract is bounded and versioned and includes:

- an exact protocol major version and capability negotiation;
- one stable session identity and one stable request identity per intent;
- bounded frame, collection, string, and operation sizes;
- explicit operation allowlists and state preconditions;
- ordering or freshness checks, deadlines, cancellation, and timeouts; and
- structured success, conflict, action-required, unknown-outcome, and redacted
  failure categories.

Malformed, oversized, stale, unauthorized, unknown-version, out-of-state, or
non-identical replay input is rejected before a side effect. An exact duplicate
of `(session identity, request identity, canonical input)` is idempotent: it is
never executed again and instead reconciles or returns the already recorded
state and outcome. Reusing one session and request identity with different
canonical input is a conflict.

A timeout means the effect is unknown, not failed. The caller reconciles the
same request identity and canonical input before issuing another intent. It
never creates a new identity merely because the earlier result was lost.

No custom transport encryption is added to inherited pipes. The security
boundary is the fixed signed process relationship, private process-owned file
descriptors, bounded validation, and minimum data exposure. Sensitive values
remain absent from arguments, environment, logs, and structured outcomes.
The concrete frame schema belongs to MACOS-003.

### Session-helper-to-daemon boundary

The session helper connects to one fixed NSXPC Mach service. Both sides enforce
compiled code-signing requirements for the exact Posato identities and signing
relationship. An authenticated connection is not blanket authorization: the
daemon validates the operation, bounded schema, protocol compatibility,
request and session identity, current durable state, and operation-specific
authorization on every call.

XPC inputs are allowlisted data. The daemon accepts no caller-selected path,
executable, process, shell text, service label, proxy dictionary, or arbitrary
SystemConfiguration key. Native errors are mapped to the accepted stable
redacted categories before crossing either IPC boundary.

The daemon durably claims the session identity, request identity, and canonical
intent discriminator before mutation. An exact duplicate, including one on a
new authenticated connection after an unknown outcome, reconciles that durable
operation and does not execute it again. A duplicate Apply does not reuse or
accept the prior external authorization form. The same identities with
different input conflict; stale, unauthorized, or non-identical replay is
rejected.

### Authorization of Apply and cleanup

The only custom privileged apply right is:

```text
app.posato.macos.proxy.apply
```

Its compiled accepted definition requires a freshly authenticated
administrator, is non-shared, has the 30-second transfer bound recorded in the
MACOS-003 amendment, and represents one Apply attempt. The
[MACOS-014 amendment](#macos-014-standing-apply-grant-amendment) adds the
opt-in right `app.posato.macos.proxy.standing-apply` with the same
definition. The root daemon is the
only component that installs, reads back, verifies, explicitly repairs, and
removes that definition.

Installation occurs only during an explicit in-app Enable operation over the
authenticated connection while proxy ownership is idle. Repair occurs only
during an explicit in-app Repair operation. Direct and reconciled Repair first
verify the exact rule and replace it only when it is absent or semantically
mismatched. Apply never installs or silently repairs the rule: absence or
semantic mismatch fails closed as `recoveryRequired`. Supported removal deletes
only this exact right and verifies its absence before unregistering the daemon.

For one foreground Apply intent, the user-session helper obtains the right
immediately before the operation. Only its external form crosses the already
authenticated XPC connection. The daemon binds the external form to that exact
connection, request identity, and session identity; accepts it once; checks the
right immediately before mutation without presenting UI; and destroys and
zeroes the material after the attempt. It is never persisted, logged, replayed,
or accepted on another connection.

Alternatively, after a person has opted in once with a fresh administrator
authentication, Apply is authorized by a standing grant that the daemon
records for that account on this Mac. **Apply with grant** carries no
authorization material. The daemon verifies the grant against the peer's
effective user ID, the account's generated UID, this Mac's platform UUID,
the console user, and both exact rights before mutation. The grant covers
Apply with the fixed proxy host and the helper's own listener port only. The
[MACOS-014 amendment](#macos-014-standing-apply-grant-amendment) defines its
storage, revocation, JVM hardening, and failure rules.

Restore and reconciliation accept no Apply bearer material. They are internally
authorized only for the exact Posato-owned mutation described by durable state.
This permits cleanup after the foreground authorization or application is gone
without granting a general privileged operation.

### Durable ownership and atomic proxy mutation

Absent durable state means `Idle`. The root-only, restrictive, no-backup local
state may contain only:

- a state-schema version;
- the stable request and session identities plus the minimum canonical intent
  discriminator needed to detect identity reuse;
- the exact SystemConfiguration network-service identity;
- the current ownership phase;
- the baseline presence and values of the HTTP and HTTPS proxy tuples; and
- the values Posato applied for those tuples.

It never contains domains, URLs, browser events, selected applications,
process identifiers, authorization material, raw errors, browsing history, or
an unrelated proxy dictionary.

The phases are:

```text
Idle -> Prepared -> Applied -> RestorePending -> Idle
                              \-> RecoveryRequired -> RestorePending
```

`Prepared` is written atomically and durably before system mutation. Every
later transition is written atomically. State is deleted only after independent
verification that no Posato-owned tuple remains. Unknown or corrupt schemas are
`recoveryRequired`; they are never treated as empty or deleted to make progress.

`user-confirmed` clarification (2026-09-30, `MACOS-020`): a recorded service
that the SystemConfiguration preferences, read under their exclusive lock,
confirm absent, with no set link and no proxy entity left for it in the
dynamic store, holds no Posato-owned tuple. Its state is deleted without
restoring a baseline to any other service. A service that exists but cannot
be read keeps its state.

Posato owns two atomic groups rather than six independent fields:

```text
(HTTPEnable,  HTTPProxy,  HTTPPort)
(HTTPSEnable, HTTPSProxy, HTTPSPort)
```

Apply and restore obtain the exclusive `SCPreferences` lock, re-read the full
proxy configuration, compare the owned tuples, construct one resulting
dictionary, commit and apply it, and then verify the complete result. PAC,
autodiscovery, and every unrelated key are preserved. Whether their presence
is supported or requires a fail-before-mutation outcome is decided by
[MACOS-002](../tasks/mvp-roadmap.md).

During restore, a tuple that exactly equals the Posato-applied tuple is restored
atomically to its baseline presence and values. If any tuple member differs,
the complete current tuple is preserved and verified, the conflict remains
durably `recoveryRequired`, and the other tuple is restored only if it remains
exactly Posato-owned. Posato never creates a hybrid tuple or overwrites an
out-of-band tuple change. A normal UI keeps cleanup active and asks the person
to resolve or retry rather than claiming completion.

### Lifecycle and recovery

launchd owns daemon lifetime; Posato adds no watchdog process. Before Apply,
the session helper's loopback listener and the daemon's reconciler are ready.
The daemon combines authenticated-connection invalidation with a short,
monotonic, renewable ownership lease. The loopback listener is not
intentionally stopped until restoration is independently verified.

The daemon reconciles durable state after:

- normal expiry or deliberate early end;
- application-helper or helper-daemon IPC invalidation;
- lease expiry;
- application, session-helper, or daemon crash and restart;
- logout or reboot;
- supported in-app disable, repair, update, or removal; and
- sleep, wake, or primary-network-service change.

The desktop application may remain resident with no window (ADR 0009,
applied by `MACOS-013`). Window visibility is not a lifecycle event for the
helper or daemon. A login launch or any relaunch re-applies ownership for an
active session found at launch only under the MACOS-029 amendment above;
otherwise the session waits in the Resume state.

Sleep, wake, and network-service changes trigger revalidation. Posato never
silently transfers an applied mutation to another network service. Cleanup
remains tied to the recorded service; the support and coexistence behavior for
service changes belongs to MACOS-002.

Automatic restoration is guaranteed only while the exact registered daemon
can run. System Settings disablement, **Stop running in background**, forced
termination that prevents launchd restart, a damaged or missing application
bundle, or other out-of-band removal can prevent the daemon from executing.
Those cases are `recoveryRequired`, not successful automatic cleanup. Recovery
re-enables or re-registers the exact signed compatible daemon and reconciles
its durable state before new enforcement. If that path cannot run, the product
provides truthful manual Apple proxy-recovery instructions.

### Update, repair, disablement, and removal

A supported in-app disable, update, or removal performs these steps in order:

1. reject new Apply intents;
2. request restoration and reconcile any unknown outcome;
3. verify that both atomic tuples are no longer Posato-owned;
4. reach `Idle` and delete the exact owned state;
5. for removal, remove and verify absence of the exact custom authorization
   right;
6. unregister the daemon with `SMAppService` and await completion; and
7. for update, replace only the exact owned component, re-register the exact
   signed compatible daemon, and verify `ready` before allowing another Apply.

Repair is desired-state convergence rather than an unconditional daemon
restart. It rejects new Apply intents, reconciles durable proxy ownership to
`Idle`, and then:

- retains an already enabled daemon only when the fixed mutually authenticated
  connection accepts the current protocol and the exact authorization rule is
  present or repaired;
- registers the current exact embedded daemon once when Service Management
  reports it as not registered or not found; and
- fails closed without unregistering when cleanup, compatibility, or the final
  `ready` and `Idle` state cannot be confirmed.

Direct Repair and same-request reconciliation use this one convergent path. An
exact duplicate that finds the daemon `ready`, ownership `Idle`, and the exact
rule performs no Service Management transition and does not rewrite the rule.

Same-request reconciliation for Disable or Remove does not treat an absent
service as proof that cleanup completed. When the service became unregistered
before its successful response reached the application, the fresh helper
registers the exact embedded daemon once, authenticates it, and reconciles the
original request to `Idle`. Remove also verifies that the exact authorization
right is absent. Only then does the helper unregister the daemon again and
return `notRegistered`; any uncertainty remains action-required or an unknown
outcome.

Disable and removal leave the daemon unregistered. Removal also leaves the
custom right absent. Update and repair may resume service only after the
registered executable set, IPC contract, durable state, and authorization rule
all pass their compatibility checks.

An application or native executable is not updated while proxy ownership is
active. A supported protocol major version and required capabilities must match
before enforcement resumes. Unknown state schemas, incompatible executable
sets, signature mismatch, interrupted unregister, or incomplete cleanup remain
action-required or `recoveryRequired`; they are not reset silently.

This decision does not invent an updater or claim an uninstall hook when the
application is dragged to Trash or damaged. Release packaging and update
delivery belong to MACOS-008.

`user-confirmed` clarification (2026-09-15, MACOS-008): a new notarized build
is delivered as a manual download. Updating is to quit Posato, replace the
application bundle, and open it again, with no stop action in the interface.
That path meets the steps above:

- Quitting Posato ends the helper. That covers **Quit Posato**, Cmd-Q, a
  logout or restart, a supported update relaunch, or a crash. Closing the
  main window does not quit Posato and leaves the helper and its lease
  untouched (ADR 0009, applied by `MACOS-013`). The helper restores any Apply
  it owns when its input closes. If that restore fails, the daemon restores on
  disconnect or when the lease expires.
- The daemon exits successfully only at `Idle` with no connection or lease.
  While restore is unconfirmed the old daemon stays running, and Repair applies.
- Replacing the bundle needs no unregister or re-register while the daemon
  label and `BundleProgram` stay unchanged. launchd starts the replaced
  executable on the next helper connection.
- `ready` is still verified before a session's restrictions resume.

A future change to the daemon label, `BundleProgram`, or an incompatible
protocol requires explicit re-registration. In-app Disable and Remove remain
owned by MACOS-009.

### Required implementation verification

MACOS-003 must automate important state, policy, validation, parsing, and
boundary behavior, including:

- every durable-state crash window and repeatable restore;
- wrong peer, wrong path, wrong signature, wrong version, malformed and
  oversized input, stale sequence, rejected non-identical replay, idempotent
  exact duplicate, and same identity with different input;
- one-use authorization-form binding and replay rejection;
- missing, mismatched, repaired, and removed authorization-rule states;
- timeout with unknown Apply or Restore outcome;
- HTTP and HTTPS tuple conflict without a hybrid write;
- daemon or background-service disablement;
- reboot, logout, sleep, wake, and primary-network-service change; and
- supported update, disable, repair, removal, and manual-recovery routing.

Physical verification must additionally prove signed-peer validation,
Service Management approval states, root-only state protection, complete proxy
dictionary preservation, exact restore, and no sensitive value in arguments,
logs, diagnostic output, or public evidence.

## Alternatives considered

### Run all native enforcement as root

Rejected. Proxy parsing, domain decisions, browser presentation, and
application observation do not need root. Moving them into the daemon would
turn a narrow system-settings capability into a broad privileged attack
surface.

### Reuse the spike's root command and temporary sudoers grant

Rejected. It has no production installation, update, peer-lifecycle, or
durable recovery contract and would expose a command-shaped privilege surface.

### Use only an unprivileged helper

Rejected. It cannot own privileged SystemConfiguration changes or reliably
reconcile durable proxy ownership after the user-session process has gone.

### Implement the native executables in Kotlin/Native

Rejected for this boundary. It adds runtime and interop complexity without
sharing product policy and has no demonstrated safety or maintenance advantage
over the narrow Swift leaves.

### Add encryption to the inherited pipes

Rejected. It would add key establishment and recovery state without replacing
signed peer authentication or boundary validation. The private inherited
descriptors do not expose a generally connectable transport.

### Restore six proxy fields independently or replace the whole dictionary

Rejected. Independent fields can create incoherent HTTP or HTTPS tuples, while
whole-dictionary replacement can overwrite PAC, autodiscovery, VPN, or another
actor's settings. Locked tuple-level compare-and-swap is the minimum safe
ownership model.

### Add a custom watchdog or automatic Trash uninstall hook

Rejected. launchd and durable reconciliation own supported recovery. A custom
watchdog adds another privileged lifecycle, and macOS provides no reliable hook
that can make an already removed or disabled service execute cleanup.

## Consequences

- ADR 0003's single native-helper placeholder becomes two independently
  privileged Swift executables behind narrow interfaces; no product policy
  moves out of Kotlin.
- Root code has one small SystemConfiguration and authorization-rule surface.
- The build and signed application bundle must add one launch-daemon target and
  enforce two signed peer relationships.
- A root daemon and Authorization Services exclude an App Sandbox architecture
  unless a later accepted decision replaces this mechanism.
- [ADR 0005](0005-macos-browser-enforcement-and-coexistence.md) now governs
  exact browser coverage, proxy/VPN/PAC coexistence, exact-domain behavior, and
  presentation; selected-application identity remains open.
- Out-of-band daemon disablement or application removal can require repair or
  manual proxy recovery; the product must state that limit before enabling the
  mechanism.
- No source, protocol, script, identifier, signing value, dependency, or
  machine-specific configuration is copied from the research checkout.

## Open implementation decisions

- concrete browser, proxy, captive-portal, network-transition, and presentation
  implementation plus physical verification in MACOS-004 under ADR 0005;
- selected-application identity and termination behavior in TARGETS-003 and
  MACOS-005; and
- signing, notarization, update delivery, distribution eligibility, manual
  recovery documentation, and release audit in RELEASE-001.

## Sources checked on 2026-08-26

- [Apple SMAppService](https://developer.apple.com/documentation/servicemanagement/smappservice)
- [Apple SMAppService registration](https://developer.apple.com/documentation/servicemanagement/smappservice/register%28%29)
- [Apple SMAppService unregistration](https://developer.apple.com/documentation/servicemanagement/smappservice/unregister%28%29)
- [Apple background-process management](https://developer.apple.com/documentation/appkit/managing-ongoing-background-processes-in-your-mac)
- [Apple Authorization Services concepts](https://developer.apple.com/library/archive/documentation/Security/Conceptual/authorization_concepts/02authconcepts/authconcepts.html)
- [Apple AuthorizationExternalForm](https://developer.apple.com/documentation/security/authorizationexternalform)
- [Apple AuthorizationRightSet](https://developer.apple.com/documentation/security/authorizationrightset%28_%3A_%3A_%3A_%3A_%3A_%3A%29)
- [Apple AuthorizationCopyRights](https://developer.apple.com/documentation/security/authorizationcopyrights%28_%3A_%3A_%3A_%3A_%3A%29)
- [Apple XPC connection code-signing requirement](https://developer.apple.com/documentation/foundation/nsxpcconnection/setcodesigningrequirement%28_%3A%29)
- [Apple code-signing requirements](https://developer.apple.com/documentation/technotes/tn3127-inside-code-signing-requirements)
- [Apple SCPreferencesLock](https://developer.apple.com/documentation/systemconfiguration/scpreferenceslock%28_%3A_%3A%29)
- [Apple SCNetworkProtocolSetConfiguration](https://developer.apple.com/documentation/systemconfiguration/scnetworkprotocolsetconfiguration%28_%3A_%3A%29)
