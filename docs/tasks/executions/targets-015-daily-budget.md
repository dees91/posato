# Execution: `TARGETS-015`

- **Brief:** [`targets-015-daily-budget.md`](../specifications/targets-015-daily-budget.md)
- **Status:** `done`
- **Review tier:** `high-risk`
- **Implementer:** coordinating agent with implementation subagents
- **Reviewer:** independent agents (plan review, security review, completed-change review)
- **Branch:** `targets-015/daily-budget`
- **Updated:** 2026-12-12

## Plan

1. Decisions first: product rules, `DESIGN.md`, ADR 0006, 0004, 0005, and
   0010 amendments, `PRIVACY.md`, and threat-model asset `A-11`, with an
   independent security review.
2. Shared model and sync (kinds 23-25, checkpoints, compaction, local-only
   storage, export and import, plans with open segments), then shared UI,
   texts, close notice, and tooling.
3. Platforms: Mac helper and page, iPhone extension, Android, then Linux and
   Windows after `PLATFORM-007` (#286) merged and the branch was rebased.
4. Device verification per target, cross-device, and the 1.8 checks.

## High-risk plan review

- **Verdict:** approved after two rounds and a fresh review of the final
  brief.
- **Critical or Required findings:** first round 3 Critical and 7 Required
  (1.8 compacted base upgrade, retention, the "no activity record" promise,
  cross-zone admission, order-insensitive summaries, exclusivity with kind
  22, window start and date bounds, superseded wording, helper caps and
  DNS lifetimes, acceptance gaps), 2 more Required on re-check; the fresh
  review 6 Required (window start against a pushed sync clock, website key,
  checkpoint entries for kinds 24 and 25, close notice per platform,
  reachability claim, windows that stop counting).
- **Resolution:** all folded into the brief before implementation.

## Security review of the amendments

- **Findings:** 1 Critical (admission could revive an ignored window while
  checkpoints dropped ignored windows, so replicas diverged), 3 Required
  (close by clock time, the 24-hour bound, window times in helper files),
  then 1 Required (two-day deletion without sync had no rule).
- **Resolution:** every earlier window counts and ignored ones are carried;
  any held close closes; 375 minutes; helper files named in `A-11` and
  `PRIVACY.md`; the local deletion rule added to ADR 0006 and the product
  page.

## Result

- Delivered as specified on all five platforms. Deviations:
  - A window can be asked for only when no running part is on a break,
    narrower than "no covering part", which only blocks more.
  - The Mac page shows minutes only when every held entry covering the host
    has a value (ADR 0005 wording updated).
  - The close notice is posted on the Mac (with the minutes left) and the
    iPhone (without an amount); Android, Linux, and Windows have no
    notification platform and show the state in Session.
  - Windows: the address filters also cut a kept connection at its next
    request (`observed`; ADR 0010 updated).
- Defects found and fixed during verification: the Mac and Android
  resident hosts did not re-apply a manual pause on window changes; the
  iPhone re-blocked an open website after a second apply (`www` names read
  back); `flow set --budget` on the iPhone needed the keyboard closed and
  the swipe on the row button.

## Completed-change review

- **Verdict:** approved after corrections.
- **Critical or Required findings:** "Close now" on a window received from
  another device never synced; Session offered a window for a subdomain a
  parent entry without a limit kept blocked; windows were never deleted
  without sync; closeout records missing.
- **Resolution:** corrected with failing tests first, re-reviewed with no
  new finding; records added here.
- **Later pull request findings, corrected with failing tests first:** a
  manual session and a schedule together offered a window for a subdomain
  whose parent the other part kept blocked, although a budget or a break on it
  was counted as openable; a relaunch lost a close notice that another
  device's overlapping window had moved past the local window's own end.
- **Advisory findings:** bound-variable limit on older SQLite (fixed); the
  iPhone `www` fix has device proof only; a Session hint when a parent and
  a subdomain both have limits (not taken).

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| `qualityLint`, `:shared:jvmTest`, `:desktopApp:test`, helpers, Android unit tests, `:macosHelper:swiftTest`, `iosSwiftTest`, `iosHostBuildCheck` | pass | new codec, reducer, checkpoint, compaction, plan, status, protocol, path, extension, and address tests written failing first |
| Mac (`--vm primary`, window hidden) | pass | window opened from Session, closed on time without input (blocked 1.8 s after), page "N min left" and "used up", Close now, midnight renewal with the guest clock moved |
| Test iPhone (Posato terminated) | pass | loaded inside the window, blocked from +15 s after the close; used up after three windows |
| Android (own emulator, UI closed) | pass | blocked 2.6 s after the close; exact alarm at the window end |
| Linux and Windows Tart guests (app process terminated) | pass | loads inside the window, blocked after; Linux kept connection ended by `ss -K` |
| Page kept in use after the close | pass | Mac tunnel ended within about 5 s; iPhone, Android, Linux, Windows failed at the first reload, within 10 s (scripted clients on Linux and Windows) |
| iPhone and Mac VM on iCloud | pass | a window opened on the iPhone opened the website on the Mac; Close now on the Mac reached the iPhone with the whole window spent |
| 1.8.0 Mac (tag build, Development) | pass | "Sync needs attention", website kept blocked during a window |
| Compacted 1.8.0 replica upgraded | pass | opened and synced after the upgrade |
| After the pull request's review corrections: Mac VM, test iPhone, Linux and Windows guests | pass | open and reblock on each; on the iPhone also no window offered during a break, and a window opened there, then closed from the Mac after a relaunch: closed with its minutes spent, no close notice |

Run directories are kept in the shared verification directory outside the
checkout.

## Blockers and accepted risks

- Linux and Windows reachability was measured with scripted clients; a
  browser that cached the website's address can reach it longer, as the
  limits page says.
- The close notice of a window ignored or closed elsewhere is withdrawn once
  Posato runs again on the device that scheduled it, also after a relaunch.
- On the iPhone with Posato closed, a monitor callback in the last 60 s of a
  window, such as a schedule's start, closes the window then: the monitor's
  existing closing lead, which only blocks more.
- The pull request's verification comment cites, per target, the runs on the
  final revision, or names a target that could not run.

## Final

- **Status:** `done`
- **Outcome:** met; the ADR amendments await the maintainer's acceptance
  with the pull request.
