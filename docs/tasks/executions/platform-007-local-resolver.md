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

1. New JVM module `:helperDns` (no dependencies), used by both helpers
   instead of a second copy of a parser: DNS query and answer handling
   (one question, blocked answers `0.0.0.0`/`::` and empty for other types
   with a 5 s time to live, answer time to live capped at 30 s for a held
   name open in its window, A and AAAA extraction), the cover rule
   (`base = host without one leading www.`; a name is covered when it is
   `base` or ends in `.base`), and `LocalResolver`: UDP and TCP on a
   loopback address, a bounded worker pool, forwarding the client's bytes
   to upstreams in rounds (the first round at once, the next after 1 s
   without an answer) from a fresh random-port socket, accepting only a
   reply from that server with the same id and question, preferring the
   first `NOERROR`, passing a truncated reply on so the client retries over
   TCP. Blocked answers echo the query's OPT record. A name covered by
   several entries is blocked while any of them is blocked. Blocked names
   are never forwarded; a full queue drops the query. Nothing is logged or
   cached.
2. Linux helper: binds the resolver at start; while a pause with websites is
   held writes `/run/systemd/resolved.conf.d/posato.conf`
   (`DNS=` reset, `DNS=127.0.0.153`, `Domains=~.`) and restarts
   `systemd-resolved`; removes it (and restarts) at clear, expiry, stop,
   start-up (always before the global servers are read), and `cleanup`; an
   `ExecStopPost=` unit drop-in, which `postinst` also gives existing
   installs, and `prerm` on upgrade remove it after any stop or crash.
   Global servers come only from the read at start-up, before the drop-in,
   and stay until the next start-up; link servers come from `resolvectl`,
   refreshed every 15 s. First round the
   current server of each `+DefaultRoute` link and the global one, then the
   rest; never `127.0.0.53`, `.54`, or `.153`; link-local servers carry
   their link's scope. Not installed, and removed on the next refresh, when
   `systemd-resolved` is not active, `/etc/resolv.conf` is not the stub, a
   link has `~.`, any scope uses DNS over TLS or `DNSSEC=yes`, or no
   upstream exists. `resolvectl flush-caches` when the blocked set changes.
   `HostsBlock` stays; a `www.` entry also writes its base name (the shared
   rule, confirmed with `TARGETS-014`'s texts).
3. Windows service: binds the resolver at start; while a pause with
   websites is held writes the volatile NRPT key `PosatoResolver` (gone after
   a reboot); removes it first thing at start, and at clear, expiry, stop,
   and in `uninstall`. `DnsFlushResolverCache` when the key is written or
   removed and when the blocked set changes. Upstreams from
   `GetAdaptersAddresses`: adapters that are up and not loopback, by
   metric; first round the first server of the best adapter, then every
   server. Not installed, rechecked every 15 s, when Group Policy NRPT rules
   exist, another rule names `.`, an adapter uses DNS over HTTPS
   (`DohInterfaceSettings`, the `EnableAutoDoh` policy), or no upstream
   exists. The address filters stay; their lookups go through a small A and
   AAAA client that follows CNAME answers, straight to those upstreams,
   while the rule is in place. `FilterPlan.names` gains the base of a `www.`
   entry.
4. `posato-control`: `linux check routing` and `windows check routing`
   (`--expect present|absent`); feature map and skill updates.
5. Documents: ADR 0010 amendment, `PRIVACY.md` and its five translations,
   threat model amendment, limits page and its five translations, wiki topic
   and log. Texts go to the maintainer before publication.

Isolated tests first (E2E cannot pick these inputs): malformed, oversized,
compressed, multi-question, and response packets are refused; blocked
answers keep id, flags, and question; a blocked name never reaches an
upstream; a spoofed or mismatched reply is ignored; `NOERROR` beats an
earlier `NXDOMAIN`; truncated replies pass to TCP; `resolvectl` output with
ports, SNI names, scope ids, and wrapped lines; the cover rule's label
boundaries, case, and a trailing dot; several covering entries with
windows; OPT echo; A and AAAA extraction through CNAME answers; `www.`
entries in `HostsBlock` and `FilterPlan`.

E2E in the clones: subdomain, sibling, and unlisted names; manual,
scheduled, early end, set edit during a pause, helper restart and reboot
while paused, a crash loop and a downgrade, routing absent after end and
uninstall; a split-DNS link and a `~.` link made with `resolvectl` on a
dummy interface; Windows early-end and window latency compared with today;
Windows browsers with DNS over HTTPS; Linux browsers compared with the
baseline above.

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

- pending

## Completed-change review

- **Verdict:** pending

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| Linux DoH baseline, hosts block versus resolver alone | measured | run directory `20261211-platform-007/linux` (`e1`, `e1b`) |
| Windows volatile NRPT key at `127.0.0.153` | measured | run directory `20261211-platform-007/windows` (`e3`) |

## Blockers and accepted risks

- Unifying the cover rule with Android and the Mac in shared code is a
  later follow-up (`TARGETS-014` owns those platforms).

## Final

- **Status:** `active`
