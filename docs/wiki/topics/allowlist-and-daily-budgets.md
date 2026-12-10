# Allowlist Pauses and Daily Budgets

Discovery `PLATFORM-006` (2026-12-10) asked whether two features can work on
every Posato platform: a pause that blocks everything except chosen websites
and applications (an allowlist pause), and a daily limit per website or
application. This page keeps the measured results and the proposal. The
[execution record](../../tasks/executions/platform-006-allowlist-and-daily-budgets.md)
keeps the task's checks and the run directory.

Nothing here is accepted. The proposal waits for the maintainer's decisions
listed at the end.

## Why Linux and Windows are the hard part

Linux blocks a website with a marked block in `/etc/hosts`, and Windows with
Windows Filtering Platform filters for the addresses a blocked name resolves
to (ADR 0010). Both list what is blocked. Neither can say "every name except
these", because the set of names is unbounded. The Mac proxy already sees
each `CONNECT` host, and the Android `VpnService` already answers every DNS
query, so on those two an allowlist is a different rule in an existing
decision point.

## Results

### H2 Windows: a local resolver behind an NRPT rule works

`observed` on Windows 11 26H2 (build 26300, arm64) in a Tart clone, with a
spike resolver in Python run as `SYSTEM` that answers `0.0.0.0` and `::` for
every name outside an allowlist and forwards the rest:

- One Name Resolution Policy Table rule for the namespace `.` that points to
  `127.0.0.1` (`Add-DnsClientNrptRule -Namespace "." -NameServers
  127.0.0.1`) sent every name of the system to the resolver at once,
  Windows' own names too, without a cache flush. Removing the rule restored
  normal resolution at once.
- Chrome 159, Edge 156, and Firefox 162 with default settings showed
  `ERR_NAME_NOT_RESOLVED` (`NS_ERROR_UNKNOWN_HOST`) for names outside the
  allowlist and loaded allowed ones. The system lookup used by .NET
  (`GetHostAddresses`) drops the `0.0.0.0` and `::` answers and reports no
  data, and `curl` fails to resolve.
- The rule is stored in the registry (`DnsPolicyConfig`) and survives a
  restart. With the resolver stopped, every name failed in under 30 ms,
  allowed names too. The failure mode is closed, so the service must remove
  the rule at the pause end, at start-up when no pause is held, and on
  uninstall.
- The rule changes no adapter setting, but every name outside a more
  specific NRPT rule now goes to Posato's resolver, not to the adapter's
  servers. The spike forwarded to a fixed upstream. A product resolver has
  to find and follow the person's servers across network changes and a
  full-tunnel VPN's DNS, or allowed lookups leave outside the VPN. A VPN's
  own NRPT rules for its namespaces are more specific than `.` and keep
  precedence (`inferred` from the NRPT matching order; not run with a VPN).
- Unlike today's WFP filters, which vanish with the service's dynamic
  session, the rule outlives a crashed service and leaves the computer
  without name resolution until the service starts again (`inferred` from
  the restart result above).

### H1 Linux: not measured

`open`. The Linux clone could not be created: `posato-control linux create`
was refused with `DISK_SPACE_LOW` (22.5 GiB free, a 4.7 GiB claim, a 20 GiB
reserve) for the whole spike. The proposed mechanism is the Windows one in
Linux terms: the root helper runs the resolver on a loopback address and
routes all names to it with a runtime drop-in in
`/run/systemd/resolved.conf.d/` (`DNS=` with `Domains=~.`), which a restart
removes. Whether `systemd-resolved` still sends queries to the link's own
servers in parallel, and so leaks allowed answers, is the first thing to
measure.

### H3 secure DNS bypasses the resolver, and a policy closes it at restart

`observed` on Windows:

- With an IP-literal DNS-over-HTTPS server (`https://1.1.1.1/dns-query`)
  set by policy, Chrome, Edge, and Firefox resolved blocked names over DoH
  and loaded them. The local resolver is bypassed.
- With a named DoH server that is not allowed (`cloudflare-dns.com`,
  `mozilla.cloudflare-dns.com`), the browser could not look up the server
  itself, and blocked names stayed blocked. In an allowlist pause only an
  IP-literal server bypasses. In a resolver-based blocklist (Linux
  `/etc/hosts`, Android) any server would (`inferred`, not run); Windows
  blocklist pauses use address filters, which DoH does not avoid.
- `DnsOverHttpsMode` `off` (Chrome, Edge) and `DNSOverHTTPS` `Enabled:
  false, Locked: true` (Firefox) closed the bypass after a browser restart.
- Policies written to the registry did not reach a running Chrome within
  45 s, even after `RefreshPolicyEx`. Edge applied a change within 15 to
  20 s after `RefreshPolicyEx` in two of three trials. Firefox reads
  policies only at start-up (`source-claim`, Mozilla's policy
  documentation). So a policy written when a pause starts does not reliably
  apply until the browser restarts.

### H4 URL policies give path rules and an allowlist, with a visible cost

`observed` on Windows (Chrome and Edge `URLBlocklist` and `URLAllowlist`,
Firefox `WebsiteFilter`):

- `youtube.com/shorts` blocked `/shorts/` on `www` and `m` with "This page
  is blocked. Your organisation doesn't allow you to view this site", while
  the YouTube home page loaded.
- A Shorts link clicked inside YouTube still opened the Shorts player in
  Chrome and Edge, because YouTube changes the page without a navigation.
  A path rule blocks typed and linked addresses, not movement inside a
  single-page site. For `FILTER-002` it is a partial tool.
- `URLBlocklist` `*` with `URLAllowlist` entries works as an allowlist, and
  an entry covers its subdomains. Edge then also blocks `edge://settings`.
- A managed policy makes the browser say it is managed. Chrome's
  `chrome://management` reads "Your browser is managed by your
  organisation. Your administrator can make changes to your profile and
  browser remotely, analyse the browser through reporting…". For a personal
  tool this text is wrong about who controls the browser and alarming.
  Edge and Firefox show similar notices (`source-claim`; not captured).
- `source-claim`: the Mac equivalent for Chrome is a configuration profile with a
  `com.google.Chrome` payload that the person installs and approves in
  System Settings; Safari has no path policy outside Screen Time and MDM.
  iOS has no browser path policy for a third party (`source-claim`, Apple
  and Google documentation; not tried).

### H5 foreground time: Windows yes, from the user session

`observed` on Windows: a process in the signed-in user's session that reads
the foreground window's process once a second (`GetForegroundWindow`,
`QueryFullProcessImageNameW`) and the idle time (`GetLastInputInfo`)
followed Edge and Notepad as each came to the front. The same code as
`SYSTEM` saw no foreground window (`inferred`: services run in session 0,
apart from the person's desktop). The
measurement belongs in the Posato application, which already runs in the
user's session, not in the service.

Linux is `open` (no clone, see H1). `source-claim`/`inferred`: on X11 the
root window's `_NET_ACTIVE_WINDOW` gives the active window and its process,
so it is measurable there. GNOME on Wayland, Ubuntu 24.04's default, gives
an ordinary client no focus information; `org.gnome.Shell.Introspect` is
limited to privileged callers, so measuring needs a GNOME Shell extension
that Posato ships and the person enables. There is no GNOME golden on this
host either, so this was not tried.

### A site stays reachable after its unlock window closes

`observed` on Windows: YouTube was allowed, loaded, then removed from the
resolver's allowlist. A browser that kept navigating to it every 10 s kept
showing it for at least 92 s, in Chrome and Edge. A new name of the same
site (`music.youtube.com`) was blocked at once. With QUIC off, ending
Chrome's five IPv4 TCP connections did not change it within 20 s, and
YouTube's service worker was active. After 75 s without use (beyond the
resolver's 60 s answer lifetime) the site was blocked. The probe checked the
page title only, so the cause is `inferred`: connections the browser holds,
the service worker's cache, or both. It extends the existing ADR 0010 limit
("connections already open stay open"), and a daily budget makes it
visible every day.

## Privacy and the exact-domain rule

- A resolver decides on every name the computer looks up. ADR 0010 promises
  that the Linux helper never reads browsing and the Windows service never
  reads traffic, and that neither logs hosts.
  A resolver that holds the allowlist, answers in memory, and keeps and logs
  nothing keeps the second promise. The first becomes "reads only the names
  being looked up", which is what Android's `VpnService` already does.
  `PRIVACY.md` and ADR 0010 would need that sentence.
- ADR 0005 and `TARGETS-006` match one exact host and its `www` name. For an
  allowlist that breaks real sites: with `wikipedia.org` allowed,
  `en.wikipedia.org` did not resolve and `www.wikipedia.org` loaded 1 of 7
  images, because they come from `upload.wikimedia.org`; YouTube needs
  `googlevideo.com`, `ytimg.com`, and `ggpht.com`. An allowed entry has to
  cover its subdomains, and popular sites need companion domains. The
  browsers' own `URLAllowlist` already covers subdomains.

## Proposal

Allowlist pause:

- **Linux and Windows:** the privileged helper runs a local resolver and
  routes all names to it (NRPT on Windows, a `systemd-resolved` runtime
  drop-in on Linux once measured), answers `0.0.0.0` and `::` for names
  outside the allowlist, forwards the rest to the person's own servers,
  and removes the routing at the end, at start-up without a pause, and on
  uninstall. Applications (`hypothesis`, not measured): end the desktop
  programs the person starts except the chosen ones and a set Posato never
  ends. Today the helpers end only programs the person chose and refuse
  interpreters and launchers (ADR 0010), so this needs an ADR 0010
  amendment and a careful never-ended set: shells, terminals, file
  managers, input methods, password managers, and screen readers.
- **Android:** the existing `VpnService` inverts its rule. Applications: the
  block screen covers every launchable application except the chosen ones,
  with the launcher, Settings, the phone, and Posato never blocked, as
  today.
- **macOS:** the proxy denies every `CONNECT` host except the allowed ones
  (`inferred` from ADR 0005); applications as on Linux, with the same
  caveat.
- **iOS:** Screen Time's `.all(except:)` forms for web domains and
  application categories (`source-claim`).
- Allowed entries cover their subdomains on every platform; Posato offers
  companion domains for common sites.

Daily budget:

- **Websites, everywhere:** a budget of unlocks. The person asks for N
  minutes; Posato opens the website for that window, as a `TARGETS-013`
  window opened on demand, and subtracts it from the day's allowance. At
  the close, the Mac proxy ends the site's tunnels (ADR 0005), Android and
  the Linux and Windows resolvers cap answer lifetimes during a window, and
  Windows address filters add the site's addresses back for new
  connections; the limits page names what stays reachable after the
  close.
- **Applications:** measured foreground time on Windows (from the
  application), macOS (frontmost application), and Android (usage access);
  iOS uses Screen Time thresholds (`DeviceActivityEvent`, `source-claim`);
  Linux measures on X11 and falls back to a budget of unlocks on Wayland
  unless a GNOME Shell extension is accepted.

Browser policies are not part of the default design. They would close the
secure DNS bypass and add path rules, but they apply at a browser restart
and label the browser as managed by an organisation. They fit an opt-in
"strict mode" at most.

## Open questions

- Accept that allowlist entries cover subdomains, unlike blocked websites?
- How does the resolver choose upstream servers, and follow network changes
  and a full-tunnel VPN's DNS?
- Which programs does an allowlist pause never end on Linux, Windows, and
  macOS, and does ending unchosen programs fit ADR 0010 at all?
- Write browser policies (secure DNS off, path rules) at all, and if so
  permanently with consent or only during a pause?
- Accept "reads the names being looked up" for the Linux and Windows
  helpers in ADR 0010 and `PRIVACY.md`?
- On Wayland, ship a GNOME Shell extension to measure application time, or
  use a budget of unlocks there?
- Deduct a whole unlock window when it opens, or only the minutes used if
  the person ends it early?
