# Allowlist Pauses and Daily Budgets

Discovery `PLATFORM-006` (2026-12-10) asked whether two features can work on
every Posato platform: a pause that blocks everything except chosen websites
and applications (an allowlist pause), and a daily limit per website or
application. This page keeps the measured results and the proposal. The
[execution record](../../tasks/executions/platform-006-allowlist-and-daily-budgets.md)
keeps the task's checks and the run directory.

The proposal is not accepted. The maintainer's decisions for the resolver
base are listed near the end; the other questions stay open.

## The resolver base in production (`PLATFORM-007`)

`observed` (2026-12-11): both desktop helpers now run a resolver on
`127.0.0.153` and route names to it only while a pause holds websites (ADR
0010 local resolver amendment, `user-confirmed` 2026-12-12). It blocks a listed
website's subdomains; `/etc/hosts` and the WFP filters stay as the second
layer. In the Tart guests: blocked names never left the guest, other names
went to the link's own server, a split-DNS link kept its route, and a link
taking every name or DNS over HTTPS on Windows kept the routing away. On
Linux, Chrome with its own secure DNS over HTTPS reached a subdomain while
the listed name stayed blocked; Firefox with TRR stayed blocked. On Windows
the WFP filters stopped every browser with DNS over HTTPS for the tested
names, which shared addresses. After an early end Firefox on Windows loaded
the site again in 18 s against 46 s with the filters alone (one trial
each). Fail-open (`user-confirmed` 2026-12-12): with the system's servers
after the resolver in the rule and a failure action that deletes it, a
killed Windows service left no lookup unanswered, even with the rule kept
in place; nothing blocks until the service is back about 6 s later. The
allowlist rule itself is still to be decided.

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

### H1 Linux: a `systemd-resolved` drop-in routes every name without a leak

`observed` on Ubuntu 24.04.5 (arm64, X11 Openbox golden) in a Tart clone,
with the same spike resolver run by root on
`127.0.0.153`:

- A runtime drop-in `/run/systemd/resolved.conf.d/posato.conf` with
  `DNS=127.0.0.153` and `Domains=~.`, followed by a restart of
  `systemd-resolved`, sent every name to the resolver. The link kept its
  own server and `+DefaultRoute`, yet a packet capture on the link during
  12 lookups of blocked names, each after a cache flush, showed no query to
  the link's server: only the resolver's own forwards of allowed names. No
  parallel query, no leak.
- `getent` returns `0.0.0.0` for a blocked name (unlike Windows' lookup,
  which drops it, glibc returns it), so Chrome shows
  `ERR_CONNECTION_REFUSED` and Firefox `NS_ERROR_CONNECTION_REFUSED`; allowed names load.
- With the resolver stopped and the drop-in still in place, lookups failed
  within 2 ms and `systemd-resolved` did not fall back to the link's
  server: if the helper's resolver stops, lookups fail closed until the
  drop-in is removed or the computer restarts. A network reconfigure kept the
  routing. `systemd-resolved` has no reload, so each change of the drop-in
  needs a restart, which also flushes its cache. Removing the drop-in and
  restarting restored normal lookups at once.
- After a guest restart the drop-in in `/run` was gone and lookups were
  normal: unlike the Windows NRPT rule, a crash plus a reboot fails open
  until the helper applies the pause again at start.

### H3 secure DNS bypasses the resolver, and a policy closes it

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
- On Linux (`observed`) an IP-literal server set by policy bypassed the
  resolver in Chrome and Firefox too, and `off` closed it after a browser
  restart (live results below).
- `DnsOverHttpsMode` `off` (Chrome, Edge) and `DNSOverHTTPS` `Enabled:
  false, Locked: true` (Firefox) closed the bypass after a browser restart.
- Policies written to the registry did not reach a running Chrome within
  45 s, even after `RefreshPolicyEx`. Edge applied a change within 15 to
  20 s after `RefreshPolicyEx` in two of three trials. Firefox reads
  policies only at start-up (`source-claim`, Mozilla's policy
  documentation). So on Windows a policy written when a pause starts does
  not reliably apply until the browser restarts.
- On Linux Chrome watches `/etc/opt/chrome/policies/managed`: a changed
  file showed on `chrome://policy` by the first 4 s poll (`observed`).
  Turning secure DNS on applied live in 2 of 2 trials, off in 1 of 2 (in
  the other, a new name still loaded 31 s after `off`). A `URLBlocklist`
  written live blocked `/shorts/` from about 12 s. Firefox on Linux was
  tested only with policies applied at start (`source-claim` that it reads
  them only then, Mozilla's policy documentation).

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

### H5 foreground time: Windows and X11 yes, from the user session

`observed` on Windows: a process in the signed-in user's session that reads
the foreground window's process once a second (`GetForegroundWindow`,
`QueryFullProcessImageNameW`) and the idle time (`GetLastInputInfo`)
followed Edge and Notepad as each came to the front. The same code as
`SYSTEM` saw no foreground window (`inferred`: services run in session 0,
apart from the person's desktop). The
measurement belongs in the Posato application, which already runs in the
user's session, not in the service.

Linux on X11 (`observed`, Openbox): reading the root window's
`_NET_ACTIVE_WINDOW`, the window's `_NET_WM_PID`, and `/proc/<pid>/exe`
once a second followed Firefox and Chrome as each was brought forward,
within a second, from the person's session. Idle time on X11 comes from the
screen saver extension (`inferred`, not run).

GNOME on Wayland, Ubuntu 24.04's default, is not measurable here: there is
no GNOME golden on this host. `source-claim`/`inferred`: Wayland gives an
ordinary client no focus information and `org.gnome.Shell.Introspect` is
limited to privileged callers, so measuring needs a GNOME Shell extension
that Posato ships and the person enables.

### A site stays reachable after its unlock window closes

`observed` on Windows: YouTube was allowed, loaded, then removed from the
resolver's allowlist. A browser that kept navigating to it every 10 s kept
showing it for at least 92 s, in Chrome and Edge. A new name of the same
site (`music.youtube.com`) was blocked at once. With QUIC off, ending
Chrome's five IPv4 TCP connections did not change it within 20 s, and
YouTube's service worker was active. After 75 s without use (beyond the
resolver's 60 s answer lifetime) the site was blocked. The probe checked the
page title only, so the cause is `inferred`: connections the browser holds,
the service worker's cache, or both.

On Linux (`observed`, Chrome) a network probe (a `fetch` to YouTube from
another page, which bypasses YouTube's service worker) still reached
YouTube 70 s after the close. After `ss -K` ended the 11 established TCP
connections to port 443, it still reached it at 40 s and failed at 70 s,
past the resolver's 60 s answer lifetime (one trial per arm; the run
without ending connections stopped probing at 70 s). The spike ended
every established connection to port 443, not only YouTube's. `inferred`:
held TCP connections are one cause, and ending them bounded the leak to
between 40 and 70 s; QUIC sessions and the browser's DNS cache may cover
the rest. It extends the existing ADR 0010 limit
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
  drop-in on Linux), answers `0.0.0.0` and `::` for names
  outside the allowlist, forwards the rest to the person's own servers,
  removes the routing at the end, at start-up without a pause, and on
  uninstall, and applies it again at start-up while a pause is held (a
  reboot removes the Linux drop-in). Applications (`hypothesis`, not measured): end the desktop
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
  the Linux and Windows resolvers cap answer lifetimes during a window
  (shorter than the spike's 60 s), the Linux helper also ends the site's
  TCP connections with `ss -K` semantics (`SOCK_DESTROY`; matching only
  the site's connections is a `hypothesis`), and
  Windows address filters add the site's addresses back for new
  connections; the limits page names what stays reachable after the
  close.
- **Applications:** measured foreground time on Windows (from the
  application), macOS (frontmost application), and Android (usage access);
  iOS uses Screen Time thresholds (`DeviceActivityEvent`, `source-claim`);
  Linux measures on X11 (`_NET_ACTIVE_WINDOW`, observed) and falls back to
  a budget of unlocks on Wayland unless a GNOME Shell extension is
  accepted.

Browser policies are not part of the default design. They would close the
secure DNS bypass and add path rules, but they apply at a browser restart
on Windows and in Firefox; Chrome on Linux reads a changed file live, but
secure DNS `off` applied live in only 1 of 2 trials. They also
label the browser as managed by an organisation. They fit an opt-in
"strict mode" at most.

## Decisions for the resolver base

`user-confirmed` (2026-12-11), for `PLATFORM-007` and `TARGETS-014`:

- Linux and Windows move to the local resolver first, for today's pauses,
  which must work at least as well as with `/etc/hosts` and address
  filters. Allowlist pauses and daily budgets build on it later.
- The helper sees every name being looked up; it only compares each with
  the list, keeps and logs nothing, and sends nothing off the device.
  `PRIVACY.md`, ADR 0010, and the threat model say so.
- Names not blocked go to the servers the system used before, VPN names
  included. Posato changes no working network setting of the person and
  adds no DNS provider of its own.
- Windows keeps its address filters as a second layer, so a browser's
  secure DNS bypasses nothing, and no browser policy is written. A browser
  policy is considered only where nothing else keeps a pause as strong as
  today.
- A blocked website covers its subdomains on every platform. The iPhone
  already does: `observed` on the test iPhone (iOS 26.5.2, 2026-12-11)
  with only `wikipedia.org` listed, Screen Time blocked `en.wikipedia.org`
  (no redirect) and `pl.m.wikipedia.org`, and `en.wikipedia.org` loaded
  after the pause ended; Posato passes Screen Time only the host and its
  `www` name. The Mac and Android follow in `TARGETS-014`, Linux and
  Windows in `PLATFORM-007`.

## Decisions for the daily budget

`user-confirmed` (2026-12-12), for `TARGETS-015`, after the maintainer
accepted a clickable mock-up of the iPhone and the Mac:

- Release 1.9 carries the daily budget of unlocks for websites; the
  allowlist pause and budgets for applications wait.
- The budget is set from a website's menu in a pause set, beside "Open
  briefly". A website has one of the two, never both. Whether to retire
  "Open briefly" in favour of the budget is decided after 1.9.
- The person asks for a window from Posato's Session screen; the whole
  window leaves the allowance when it opens, even if the person closes it
  early.
- The allowance renews at midnight on the device's clock, like "Until end
  of day" and schedules.
- One allowance is shared by the person's devices, and an opened window
  applies on all of them, as `TARGETS-013` windows do.
- The Mac pause page shows what is left and sends the person to Posato; it
  gets no buttons of its own.
- `user-confirmed` (2026-12-12, answers to the `TARGETS-015` brief): when
  two running parts cover the website with different limits, the smallest
  applies; one counter per website, shared by all sets; **Close now**
  closes a window on every device; the close notice shows only on the
  device that opened the window and never names the website; the Linux
  helper may keep the addresses it answered during a window in memory only,
  erased at the close, to end the website's connections; the budget works
  only during a pause, and breaks never consume it.
- Delivered by `TARGETS-015` (PR #289): the rules are in the
  [pause set rules](../../product/pause-sets-decisions.md#daily-limits-targets-015).
  `observed` (2026-12-12): after a window closed, a page kept in use stopped
  loading within about 10 seconds on the Mac (tunnel ended), the test
  iPhone, an Android emulator, a Linux guest (connection ended), and a
  Windows guest (the address filters also cut the kept connection), with
  scripted clients on Linux and Windows rather than a browser.

## Open questions

- Which companion domains does Posato offer for common sites in an
  allowlist?
- Which programs does an allowlist pause never end on Linux, Windows, and
  macOS, and does ending unchosen programs fit ADR 0010 at all?
- Write browser policies for path rules (`FILTER-002`) or a strict mode at
  all, and if so permanently with consent or only during a pause?
- On Wayland, ship a GNOME Shell extension to measure application time, or
  use a budget of unlocks there?
