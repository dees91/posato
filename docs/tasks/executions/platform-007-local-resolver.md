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
   to every upstream in parallel from a fresh random-port socket, accepting
   only a reply from that server with the same id and question, preferring
   the first `NOERROR`, passing a truncated reply on so the client retries
   over TCP. Blocked names are never forwarded. Nothing is logged or cached.
2. Linux helper: binds the resolver at start; while a pause with websites is
   held writes `/run/systemd/resolved.conf.d/posato.conf`
   (`DNS=` reset, `DNS=127.0.0.153`, `Domains=~.`) and restarts
   `systemd-resolved`; removes it (and restarts) at clear, expiry, stop,
   start-up with a stale file, and `cleanup`. Upstreams: global servers read
   before the drop-in, plus the servers of links with `+DefaultRoute` or
   `~.`, from `resolvectl`, refreshed every 15 s and after a failed forward.
   Not installed when `systemd-resolved` is not active, a scope uses
   `+DNSOverTLS`, or no upstream exists. `HostsBlock` stays; a `www.` entry
   also writes its base name (the shared rule).
3. Windows service: binds the resolver at start; while a pause with
   websites is held writes the volatile NRPT key `PosatoResolver` (gone after
   a reboot), flushes the DNS client cache; removes it at clear, expiry,
   stop, start-up, and in `uninstall`. Upstreams: DNS servers of every
   adapter that is up (`GetAdaptersAddresses`), lowest metric first, without
   `127.0.0.153`. The address filters stay; their lookups go straight to
   those upstreams while the rule is in place (the system lookup would get
   the resolver's `0.0.0.0`). Not installed when an adapter uses DNS over
   HTTPS. `FilterPlan.names` gains the base of a `www.` entry.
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
boundaries; `www.` entries in `HostsBlock` and `FilterPlan`.

E2E in the clones: subdomain, sibling, and unlisted names; manual,
scheduled, early end, set edit during a pause, helper restart and reboot
while paused, routing absent after end and uninstall; Windows browsers with
DNS over HTTPS; Linux browsers compared with the baseline above.

## High-risk plan review

- **Verdict:** pending
- **Critical or Required findings:** pending
- **Resolution:** pending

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
