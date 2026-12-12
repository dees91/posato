# Execution: `PLATFORM-007`

- **Brief:** [`../specifications/platform-007-local-resolver.md`](../specifications/platform-007-local-resolver.md)
- **Status:** `active`
- **Review tier:** `high-risk`
- **Implementer:** Claude agent
- **Reviewer:** independent Claude agents (plan and completed change)
- **Branch:** `platform-007/local-resolver`
- **Updated:** 2026-12-12

## Plan

Pre-plan (`observed`): on Ubuntu 24.04 the `/etc/hosts` block kept Chrome
and Firefox with DNS over HTTPS off `www.youtube.com`, the resolver alone
did not, so both stay; on Windows 11 a volatile NRPT key for `.` and
`127.0.0.153` took effect and went away at once without a cache flush.

1. `:helperDns`, a dependency-free JVM module both helpers use: query and
   answer handling (blocked `0.0.0.0`/`::`, empty for other types, 5 s
   lifetime, OPT echoed; 30 s cap for a held name open in its window), the
   cover rule, and `LocalResolver` (UDP and TCP on loopback, a bounded pool,
   upstream rounds 1 s apart from a fresh socket, only matching replies,
   first `NOERROR` wins, truncation passed on, nothing logged or cached).
2. Linux: the runtime drop-in `zz-posato.conf` (`DNS=` reset,
   `DNS=127.0.0.153`, `Domains=~.`) while a pause holds websites, removed
   at clear, expiry, stop, start-up (before the global servers are read),
   and `cleanup`, and by an `ExecStopPost=` unit drop-in that `postinst`
   gives existing installs. Upstreams per default-route link from
   `resolvectl`, read again every 5 s (Windows 3 s) and after a failed
   lookup; gates for a `~.` link, DNS over TLS, `DNSSEC=yes`, a non-stub
   `resolv.conf`; caches flushed when the blocked
   set changes. `HostsBlock` also writes the base of a `www.` entry.
3. Windows: the volatile NRPT key `PosatoResolver`, removed first at start
   and at clear, expiry, stop, and `uninstall`; `DnsFlushResolverCache` on
   changes; upstreams from `GetAdaptersAddresses` by metric; gates for
   Group Policy NRPT, another `.` rule, and DNS over HTTPS; the filters'
   lookups go past the rule; `FilterPlan.names` gains the base of a `www.`
   entry.
4. `posato-control`: `linux check routing` and `windows check routing`
   (`--expect present|absent`); feature map and skill updates.
5. Documents: ADR 0010, `PRIVACY.md`, threat model, limits page (both
   with five translations), wiki; texts confirmed before publication.

Isolated tests first (E2E cannot pick these inputs): malformed and hostile
packets, blocked answers, forged replies, upstream rounds, truncation,
`resolvectl` parsing, routing gates, the cover rule, and `www.` entries in
`HostsBlock` and `FilterPlan`. E2E in both clones covers every pause flow,
split DNS and catch-all links, browsers with DNS over HTTPS, and removal.

## High-risk plan review

- **Verdict:** changes-required, then approved on re-review.
- **Required, all resolved in steps 2 and 3:** upstreams that follow each
  system's order; no routing with a catch-all route; removal after a crash,
  a failed start, or a downgrade; cache flushes; global servers read before
  the drop-in; gates for DNS over TLS, `DNSSEC=yes`, the stub, and the OPT
  echo; a name blocked while any covering entry is. Declined: `busctl
  --json` (no JSON parser in the helper) and `SO_BINDTODEVICE` (residual
  in the ADR amendment).

## Result

- `:helperDns` (resolver, forwarder, cover rule) is shared by both helpers;
  failing first: 26 tests, 23 red against stubs, then green; the Linux (6
  red) and Windows (3 red) additions likewise (`tests/` in the run).
- Deviations: Windows asks every adapter's first server at once; on a
  Linux upgrade `ExecStopPost=`, not `prerm`, removes the drop-in.
- Fail-open (maintainer, 2026-12-12): the Windows rule lists the system's
  servers after the resolver, and the failure action deletes it.
- `posato-control`: `linux check routing`, `windows check routing`.
- Failing first, then green: review corrections (3 helperDns, 1 Windows
  test) and the fail-open rule list (1 Windows test), under `tests/`.

## Completed-change review

- **Verdict:** changes-required; four Required findings corrected, then
  the affected checks run again (rows marked "after review").
- **Required:** servers up to 15 s stale after a network change (now read
  every 5 s on Linux, 3 s on Windows, and at once after a lookup no server
  answered); root questions dropped (now forwarded); a volatile NRPT parent
  key would refuse later persistent rules (the parent is created
  persistent); docs claimed routing where Linux skips it and subdomain
  blocking against browser DNS over HTTPS on Windows (corrected, with
  translations).
- **Recommended taken:** a separate TCP cap and lifetime, real command
  timeouts and a removal check on Linux, no routing behind a loopback DNS
  proxy on Windows, listeners that survive any failure. Declined:
  `DisableSmartNameResolution` handling and change notifications (the
  short re-read covers both); Optional items except the socket leak, the
  start-up overflow, and numeric server parsing.

- **Pull request review:** eight findings corrected, five with a regression
  seen failing first: `www.com` covered every `.com` name; global servers
  that take every name or one domain shared names with a link's servers; the
  global servers were read once per service start; `%0` in the Windows rule;
  one server that drops TCP used the whole deadline; a tick could write the
  rule after a stop; a failed removal was not retried after the pause; the
  drop-in did not sort last (now `zz-posato.conf`). The guest checks on that
  revision are in the pull request's `Verified` comment. A second pass
  added the one-domain global servers to the limits page (six languages)
  and `T-11`; the maintainer confirmed that text and the ADR points of the
  first pass on 2026-12-12.

## Verification

Run directory `20261211-platform-007` (`linux/`, `windows/`).

| Check run | Result | Evidence |
| --- | --- | --- |
| Pre-plan: Linux DoH with hosts versus resolver; Windows NRPT key | measured | `e1`, `e1b`, `e3` |
| Subdomains blocked, `notyoutube.com` and others resolve | pass both | `f1`, `f15`, `g1`, `g10` |
| Blocked names never leave; others go to the link's server; split DNS keeps its link | pass Linux | `f8` |
| Early end; set edit during a pause; scheduled start; end time | pass | `f2`, `f4`, `f11`, `f12`, `f16`, `g3`, `g17` |
| Helper restart, crash, stop, reboot while paused | pass | `f6`, `f9`, `g7`, `g8`, `g12` |
| Catch-all link (Linux), `EnableAutoDoh` (Windows) keep routing away | pass | `f7`, `g6a` |
| Upgrade adds `ExecStopPost=`; uninstall during a pause | pass both | `f10`, `f13`, `g14`-`g16` |
| Linux browsers: listed names blocked in every arm; Chrome secure DoH reaches a subdomain | as stated in the limits | `f3`, `f5` |
| Windows browsers with DoH (Chrome, Edge, Firefox) | blocked (WFP) | `g4` |
| Windows early end, Firefox reload: 18 s versus 46 s with filters alone | not worse | `g5b`, `g6b` |
| After review: root questions answered; a changed server used at once; restart; end | pass both | `r1`-`r5` (both) |
| Fail-open, Windows kill: names answered from the first probe (30 ms); rule gone within 0.5 s; blocking back with the service at 5.7 s | pass | `windows/h1` |
| Fail-open, Linux `kill -9`: names answered throughout (one host-name lookup by `sudo` failed while `systemd-resolved` restarted); drop-in gone at 0.3 s, back at 1.3 s; `/etc/hosts` kept the listed name blocked | pass | `linux/h1` |
| Fail-open, Windows kill with the rule kept (no failure action): 141 new names in 10 s, none unanswered; a start restores blocking | pass | `windows/h2` |
| After review: NRPT parent recreated persistent, a persistent rule added during a pause | pass | `windows/r4`, `r5` |

## Blockers and accepted risks

- One cover rule in shared code for every platform is a later follow-up.

## Final

- **Status:** `active`
