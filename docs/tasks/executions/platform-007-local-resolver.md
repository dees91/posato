# Execution: `PLATFORM-007`

- **Brief:** [`../specifications/platform-007-local-resolver.md`](../specifications/platform-007-local-resolver.md)
- **Status:** `active`
- **Review tier:** `high-risk`
- **Implementer:** Claude agent
- **Reviewer:** an independent Claude agent (pending)
- **Branch:** `platform-007/local-resolver`
- **Updated:** 2026-12-11

## Plan

Pre-plan measurements (run directory `20261211-platform-007`):
on Ubuntu 24.04 with today's `/etc/hosts` block, Chrome 159 (secure and
automatic DNS over HTTPS to `1.1.1.1`) and Firefox 162 (TRR only and TRR
first) still could not open `www.youtube.com`; with the resolver alone and
no hosts lines all four loaded it (`observed`). On Windows 11 a volatile
registry key under `Dnscache\Parameters\DnsPolicyConfig` naming `.` and
`127.0.0.153` took effect at once without a cache flush, `www.youtube.com`
answered `0.0.0.0` and `::` while `m.youtube.com` and `example.com`
resolved, and deleting the key restored normal answers at once (`observed`).

1. `:helperDns`, a dependency-free JVM module both helpers use: query and
   answer handling (blocked `0.0.0.0`/`::`, empty for other types, 5 s
   lifetime, OPT echoed; 30 s cap for a held name open in its window), the
   cover rule, and `LocalResolver` (UDP and TCP on loopback, a bounded pool,
   upstream rounds 1 s apart from a fresh socket, only matching replies,
   first `NOERROR` wins, truncation passed on, nothing logged or cached).
2. Linux: the runtime drop-in `posato.conf` (`DNS=` reset,
   `DNS=127.0.0.153`, `Domains=~.`) while a pause holds websites, removed
   at clear, expiry, stop, start-up (before the global servers are read),
   and `cleanup`, and by an `ExecStopPost=` unit drop-in that `postinst`
   gives existing installs. Upstreams per default-route link from
   `resolvectl`, refreshed every 5 s (Windows 3 s) and after a failed lookup; gates for a `~.` link, DNS over TLS,
   `DNSSEC=yes`, a non-stub `resolv.conf`; caches flushed when the blocked
   set changes. `HostsBlock` also writes the base of a `www.` entry.
3. Windows: the volatile NRPT key `PosatoResolver`, removed first at start
   and at clear, expiry, stop, and `uninstall`; `DnsFlushResolverCache` on
   changes; upstreams from `GetAdaptersAddresses` by metric; gates for
   Group Policy NRPT, another `.` rule, and DNS over HTTPS; the filters'
   lookups go past the rule; `FilterPlan.names` gains the base of a `www.`
   entry.
4. `posato-control`: `linux check routing` and `windows check routing`
   (`--expect present|absent`); feature map and skill updates.
5. Documents: ADR 0010 amendment, `PRIVACY.md` and its five translations,
   threat model amendment, limits page and its five translations, wiki topic
   and log. Texts go to the maintainer before publication.

Isolated tests first (E2E cannot pick these inputs): malformed and hostile
packets, blocked answers, forged replies, upstream rounds, truncation,
`resolvectl` parsing, routing gates, the cover rule, and `www.` entries in
`HostsBlock` and `FilterPlan`. E2E in both clones covers every pause flow,
split DNS and catch-all links, browsers with DNS over HTTPS, and removal.

## High-risk plan review

- **Verdict:** changes-required, then approved on re-review after the
  corrections below.
- **Critical or Required findings:** seven Required. R1 upstreams did not
  match the system's own choice (full-tunnel VPN, adapter metric); R2 an
  existing catch-all route (a link with `~.`, Group Policy NRPT, another
  `.` rule) makes routing undefined; R3 a crash loop, a start failure, or a
  downgrade could leave the drop-in; R4 caches were not flushed when the
  blocked set changes or routing goes; R5 global servers after a helper
  restart; R6 `DNSOverTLS`, `DNSSEC=yes`, a non-stub `resolv.conf`, and
  EDNS in blocked answers; R7 the rule across several covering entries.
- **Resolution:** folded into steps 2 and 3 and the test lists: rounds of
  upstreams that follow each system's order; no routing (rechecked every
  15 s) with a `~.` link, Group Policy NRPT, or another `.` rule; an
  `ExecStopPost=` unit drop-in and `prerm` on upgrade remove the Linux
  drop-in, and the Windows service removes its key first at start; flushes
  on every change of the blocked set and on removal; the drop-in is always
  removed before the global servers are read; gates for `DNSOverTLS`,
  `DNSSEC=yes`, and the stub; blocked answers echo the OPT record; a name is
  blocked while any covering entry is blocked. Declined: Recommended 1
  (`busctl --json` needs a JSON parser in a dependency-free helper; the
  `resolvectl` lines are stable and tested); `SO_BINDTODEVICE` in R1 (no
  native access in the Linux helper; on-link and link-local servers are
  reached through their own link, a residual in the ADR amendment).

## Result

- `:helperDns` (resolver, forwarder, cover rule) is shared by both helpers;
  failing first: 26 tests, 23 red against stubs, then green; the Linux (6
  red) and Windows (3 red) additions likewise (`tests/` in the run).
- Deviations: Windows asks the first server of every working adapter in
  metric order at once, as Linux does per link, instead of the best
  adapter first; on a Linux upgrade `postinst` restarts the service, so its
  `ExecStopPost=` removes the drop-in and `prerm` touches it only on
  removal. A downgrade keeps the unit drop-in, which only deletes a file
  that the old helper never writes.
- Not as good as before in one case: a killed Windows service leaves names
  unanswered for about 6 s until the restart removes the rule (before, the
  filters alone vanished). Recorded in the threat model.
- `posato-control`: `linux check routing`, `windows check routing`.

## Completed-change review

- **Verdict:** pending

## Verification

Run directory `20261211-platform-007` (`linux/`, `windows/`).

| Check run | Result | Evidence |
| --- | --- | --- |
| Pre-plan: Linux DoH with hosts versus resolver; Windows NRPT key | measured | `e1`, `e1b`, `e3` |
| Subdomains blocked, `notyoutube.com` and others resolve | pass both | `f1`, `f15`, `g1`, `g10` |
| Blocked names never leave; others go to the link's server; split DNS keeps its link | pass Linux | `f8` |
| Early end; set edit during a pause; scheduled start; end time | pass | `f2`, `f4`, `f11`, `f12`, `f16`, `g3`, `g17` |
| Helper restart, crash, stop, reboot while paused | pass; Windows crash gap 6 s | `f6`, `f9`, `g7`, `g8`, `g12` |
| Catch-all link (Linux), `EnableAutoDoh` (Windows) keep routing away | pass | `f7`, `g6a` |
| Upgrade adds `ExecStopPost=`; uninstall during a pause | pass both | `f10`, `f13`, `g14`-`g16` |
| Linux browsers: listed names blocked in every arm; Chrome secure DoH reaches a subdomain | as stated in the limits | `f3`, `f5` |
| Windows browsers with DoH (Chrome, Edge, Firefox) | blocked (WFP) | `g4` |
| Windows early end, Firefox reload: 18 s versus 46 s with filters alone | not worse | `g5b`, `g6b` |

## Blockers and accepted risks

- Unifying the cover rule with Android and the Mac in shared code is a
  later follow-up (`TARGETS-014` owns those platforms).

## Final

- **Status:** `active`
