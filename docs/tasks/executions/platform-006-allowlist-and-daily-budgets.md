# Execution: `PLATFORM-006`

- **Brief:** [`../specifications/platform-006-allowlist-and-daily-budgets.md`](../specifications/platform-006-allowlist-and-daily-budgets.md)
- **Status:** `done` (the Linux leg ran in a follow-up once the disk
  freed; Wayland is not measurable on this host)
- **Review tier:** `standard`
- **Implementer:** Claude agent
- **Reviewer:** an independent Claude agent
- **Branch:** `platform-allowlist-spike` (PR #280), Linux follow-up `platform-006-linux`
- **Updated:** 2026-12-10

## Plan

1. Windows clone: a spike resolver as `SYSTEM` behind an NRPT rule;
   Chrome, Edge, and Firefox driven over their debugging protocols; secure
   DNS and URL policies written live and at restart; an unlock window
   closed under load; foreground sampling in the user session and as
   `SYSTEM`.
2. Linux clone: the same resolver behind a `systemd-resolved` drop-in,
   Chrome and Firefox policies, and `_NET_ACTIVE_WINDOW` on X11.
3. Mac and iOS by desk research; write the findings and the proposal.

## Result

- Results, the privacy and exact-domain analysis, and the proposal are in
  the wiki topic
  [allowlist pauses and daily budgets](../../wiki/topics/allowlist-and-daily-budgets.md).
- Summary by hypothesis:

| Hypothesis | Result | Provenance |
| --- | --- | --- |
| H1 Linux resolver behind a `systemd-resolved` drop-in | Works in Chrome and Firefox; no parallel query to the link's server; fails closed if the resolver stops, open after a reboot (`/run`); each change needs a resolved restart | `observed` |
| H2 Windows resolver behind NRPT `.` | Works in Chrome, Edge, Firefox; immediate apply and restore; the rule survives a restart and fails closed without the resolver | `observed` |
| H3 secure DNS bypass | An IP-literal DoH server bypasses the resolver in all three browsers; a named one cannot bootstrap in an allowlist pause; policy `off` closes it after a browser restart on Windows (not live in Chrome there); on Linux Chrome reads a changed policy file within 4 s, and secure DNS followed it live in 3 of 4 trials | `observed` |
| H4 URL policies | Path rule blocks `/shorts/` addresses but not a Shorts link clicked inside YouTube; `*` plus an allowlist works; the browser says it is managed by an organisation | `observed`; Mac and iOS `source-claim` |
| H5 foreground time | Windows: from the user's session, not from `SYSTEM`; Linux X11: measurable each second from the user's X session (root not tried); GNOME Wayland not measurable here (no GNOME golden) | `observed`; Wayland `source-claim` |

- Material deviation: the Linux leg could not run before PR #280, because
  `posato-control linux create` was refused with `DISK_SPACE_LOW` from 21:05
  to 21:36 (22.5 GiB free, 4.7 GiB claim, 20 GiB reserve). It ran at 22:14
  to 22:29 host time (21:14 to 21:29 on the guest clock) after the disk freed (55 GiB), on the Openbox (X11)
  golden, and its results joined the topic in a follow-up pull request. No
  GNOME golden exists on this host, so Wayland was not measured.
- An unlock window that closes leaves open connections open: YouTube kept
  loading for at least 92 s under continued use, and was blocked after 75 s
  idle, beyond the resolver's 60 s answer lifetime. On Linux a network
  probe still reached it 70 s after the close; after `ss -K` ended the
  TCP connections to port 443 it was still reachable at 40 s and failed at
  70 s (one trial per arm).
- Spike code (a Python resolver, debugging-protocol probes, and a
  foreground sampler) is kept in the run directory's `scripts/`, not in the
  repository. W1 and W2 have only a summary (`windows/notes-w1-w2.txt`);
  W3 to W8 keep each script and its output. The Linux refusal and the
  Linux runs L0 to L6 keep each script and its output in `linux/`, with a
  summary in `linux/notes-l0-l6.txt`; L4 (page-title probe) is superseded
  by L4b.

## Completed-change review

- **Verdict:** approved after corrections
- **Critical or Required findings:** four Required: the cause of the
  after-close reachability was stated as `observed`; the allowlist rule for
  applications contradicted ADR 0010 without saying so; NRPT coexistence
  with the person's DNS and VPN was overstated; the record claimed the
  spike code was kept and the roadmap stated the budget proposal as
  settled.
- **Resolution:** the cause is `inferred` with both candidates; the
  application rule is a `hypothesis` with an ADR 0010 question; upstream
  selection, VPN DNS, and the fail-closed restart are risks and open
  questions; the code is in the run directory; the roadmap and idea 78 call
  the budget a proposal. Recommended label and scope fixes applied.
- **Linux follow-up review:** six Required (the run time, the fail-closed
  wording, live secure DNS `off` in 1 of 2 trials, untested live Firefox
  policies, the after-close cause, and H5 as root) and one stale proposal
  sentence; all corrected.

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| Windows clone `posato-run-windows`, experiments W1 to W8 | pass (measured) | run directory `20261210-platform-006-spike/windows` |
| Chrome management notice screenshot | captured | `windows/chrome-management-notice.png` in the run directory |
| Linux clone `posato-run-linux`, experiments L0 to L6 | pass (measured) | run directory `20261210-platform-006-spike/linux` |

The run directory is under `posato-control artifacts`'s runs directory.

## Blockers and accepted risks

- GNOME on Wayland is not measured: this host has no GNOME golden. The
  first Linux delivery row for application limits measures it, or the
  maintainer accepts a budget of unlocks there.
- During one experiment the Windows guest agent stopped answering while
  another agent's Mac clone ran; a guest restart recovered it.

## Proposed delivery rows

Not started; the maintainer decides the open questions in the topic first.

- An allowlist pause in the shared model and interface, with allowed
  entries that cover subdomains.
- Allowlist enforcement per platform: the Windows service and Linux helper
  resolver, the Android VPN rule, the Mac proxy rule, and iOS Screen Time.
- A daily budget of unlocks for websites on every platform, on the
  `TARGETS-013` window machinery.
- Measured daily limits for applications on Windows, macOS, Android, and
  iOS, with Linux X11 measured and Wayland on a budget.

## Final

- **Status:** `done`
- **Outcome:** met on Windows and Linux X11, the analysis, and the
  proposal; GNOME Wayland is not measurable on this host.
