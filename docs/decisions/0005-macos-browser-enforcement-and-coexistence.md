# ADR 0005: Bound macOS Browser Enforcement and Coexistence

## Status

- **Status:** Accepted
- **Date:** 2026-08-26
- **Decision owner:** Project maintainer
- **Provenance:** `user-confirmed`

## TARGETS-015 daily limit page amendment

Proposed on 2026-12-12 (`TARGETS-015`), accepted with the
[ADR 0006 amendment](0006-apple-mvp-encrypted-operation-and-convergence.md#targets-015-daily-limit-amendment)
after its independent security review and the maintainer's acceptance in
the `TARGETS-015` pull request. The helper's data is in the
[ADR 0004 amendment](0004-macos-helper-ownership-and-lifecycle.md#targets-015-budget-window-amendment).

A blocked website with a daily limit says how much is left, or that the
limit is used up, and sends the person to Posato; the page still holds no
host and gains no control.

- **Fixed path forms.** The listener's internal exception also accepts
  `GET /blocked/left/N`, where `N` is one to three ASCII digits with no
  leading zero forming 1 to 120, and `GET /blocked/used`, with the same
  bounds as `GET /blocked`. Any other form under `/blocked/` stays rejected.
- **Who chooses it.** The Safari or Chrome adapter, after reducing the tab
  to its canonical host and checking that the host is blocked now: when the
  host's website has a remaining-minutes entry for every held entry that
  covers the host (the smallest of their values), it writes
  `/blocked/left/N` for a positive value and `/blocked/used` for 0;
  otherwise it chooses as the `TARGETS-013` amendment says. A cleartext
  request receives the same choice directly.
- **Page content.** The minutes or the used-up headline, and a line that
  sends the person to Posato's Session, rendered in the helper's locale; no
  host, button, or link. A later reload shows the same, possibly stale,
  value; it is presentation only.
- **Privacy.** Browser history can hold `/blocked/left/25` or
  `/blocked/used`, with no host. Posato stores nothing new.

## TARGETS-013 window page amendment

Accepted: proposed on 2026-11-01 (`TARGETS-013`), passed an independent
security review after fixes on 2026-11-01, decided on 2026-11-01 by the
owner's agent under the owner's delegation of 2026-10-31, and `user-confirmed` by the owner on 2026-11-03 in the `TARGETS-013` pull request (#221). The window rule
is in the
[ADR 0006 amendment](0006-apple-mvp-encrypted-operation-and-convergence.md#targets-013-set-domain-window-amendment),
the helper's evaluation in the
[ADR 0004 amendment](0004-macos-helper-ownership-and-lifecycle.md#targets-013-window-plan-amendment).

A blocked website with a window rule shows when it opens next, without the
page ever holding a host.

- **Fixed path form.** The listener's one internal exception (Fixed
  presentation) also accepts `GET /blocked/opens/HHMM`, where `HHMM` is
  exactly four ASCII digits forming a local time from `0000` to `2359`,
  with the same bounds as `GET /blocked`: bodyless, origin-form, no query or
  fragment, exact `Host: 127.0.0.1:<current-listener-port>`, on the IPv4
  loopback-bound listener. Any other path under `/blocked/`, a fifth digit,
  a sign, a separator, an out-of-range time, a query, or a fragment is
  rejected like any other origin-form request.
- **Membership is what is blocked now.** The adapter checks the tab's
  canonical host against the domains blocked at that instant
  (`blockedNow`), not the whole held set, so a blocked resource or
  preconnect inside a website that is open in its window never replaces that
  website's tab. The listener decides each request the same way.
- **Who chooses it.** Only the Safari or Chrome adapter chooses the form,
  after it has reduced the tab's URL to the canonical host and checked
  membership. It writes `/blocked/opens/HHMM` when that host's
  window plan (ADR 0004 amendment) has a next opening inside the held
  request, and `/blocked` otherwise. The time is computed in the helper from
  the plan and the local clock at that moment; the adapter's verification
  accepts exactly the destination it wrote.
- **Cleartext HTTP.** A blocked cleartext request receives the same page
  directly, with the next opening computed from the request's host. The
  served page still holds no host.
- **CONNECT stays generic.** A blocked HTTPS `CONNECT` is rejected exactly as
  today, with one host-free in-memory signal. No time, host, or plan detail
  enters the rejection response or the signal.
- **Page content.** The page holds the opening time only, rendered in the
  helper's locale, and no host, query, fragment, or plan detail; the headline
  and copy are in [`DESIGN.md`](../../DESIGN.md#macos-browser-pause-page).
  The page renders the time it was given and never re-derives a target, so
  a later reload shows the same, possibly passed, time; it is presentation
  only.
- **Privacy.** Browser history can now hold `/blocked/opens/1030`, a time
  with no host, beside the attempted URL that the browser already records.
  Posato stores nothing new. The base text "contains no selected or
  attempted target, query, fragment" holds unchanged.
- **Every open-to-blocked change ends tunnels.** Whenever a domain changes
  from open to blocked (a window's close, a segment `until`, an Apply that
  removes or narrows its rule, or an evaluation after wake), the helper ends
  the `CONNECT` tunnels and cleartext relays it is carrying for that domain
  (it already holds their authority in memory for their lifetime), so a
  long-lived connection does not keep the site open past its window. A new
  request is then denied as usual. No authority is kept after the
  connection ends.

## MACOS-024 loopback amendment

`user-confirmed`: proposed and accepted by the maintainer on 2026-09-30
(`MACOS-024`, `AC-04`). Exceptions ownership and restoration are specified in the
[ADR 0004 amendment](0004-macos-helper-ownership-and-lifecycle.md#macos-024-loopback-proxy-exceptions-amendment).

`user-confirmed` report (2026-09-30): during a session, a local Codex MCP
connection received an empty response. `observed`: Codex 0.159.2 reads only
the HTTP and HTTPS tuples of the system proxy settings and not the
exceptions list, and the listener forwards cleartext HTTP only to port 80
and tunnels `CONNECT` only to port 443, so a loopback server on any other
port is refused.

Two changes keep local traffic working during a session (D6):

- **Exceptions.** While Posato's proxy is applied, `localhost`, `127.0.0.1`,
  and `::1` are in the proxy exceptions, so clients that honor the list
  connect directly.
- **Loopback relay.** For clients that ignore the list, the listener relays
  an absolute-form HTTP request or a `CONNECT` whose destination is one of
  three exact hosts on any port other than its own listener port. The hosts
  match ASCII case-insensitively: `localhost` and `127.0.0.1`, each with
  one optional trailing dot, and `::1`, only as `[::1]`.
  `[0:0:0:0:0:0:0:1]`, `[::ffff:127.0.0.1]`, `127.1`, `127.0.0.2`,
  `0.0.0.0`, other private ranges, `*.localhost`, and `*.local` stay under
  the port 80 and 443 rule below. The relay connects to literal socket
  addresses only: `localhost` tries `127.0.0.1` and then `::1` and never
  reaches DNS or the hosts file. It sends the request-target authority as
  `Host`, unchanged by the literal-address connect, so `localhost` is never
  rewritten to an address.
- **Relay bounds.** Loopback relays have their own cap of 32 client and
  upstream pairs inside the listener's connection limit, so they cannot
  starve browser traffic. The header and connect timeouts still apply; the
  idle timeout is dropped only after the upstream's first response byte, or
  after `200 Connection Established` for `CONNECT`, and both sockets use TCP
  keepalive. The inherited request limits stay: one request per client
  connection with `Connection: close`, no pipelined bytes, a 64 KiB
  request, and refusal of request `Transfer-Encoding` and `Upgrade`.

For those three hosts only, this replaces three base-text statements: that
an unselected destination on any other port is rejected (Network denial and
its limits), that every other loopback authority and port is rejected
(Fixed presentation), and that only ports 80 and 443 are supported
(Consequences). The pause-page exception and the refusal of the listener's
own port are unchanged.

A selected website can never become an exception or a loopback relay:
`ExactDomain` accepts no IP literal or single-label host, selected-host
matching runs before the loopback rule, and Posato adds only the three
fixed entries. The pre-Apply chain check simulates the applied exceptions,
and the post-Apply check still requires that every selected exact domain
resolves to exactly the Posato loopback route, so a selected domain that
an exception would cover fails before mutation. `observed` (2026-09-30,
`MACOS-024`): CFNetwork applies the `localhost` entry to `localhost` only,
not to `*.localhost`, which still resolves to the Posato route.

Residual: relayed connections originate from the session helper, and any
local process can reach the listener. A loopback service that trusts its
peer by process identity sees Posato as that peer. Per-application bypass
remains out of scope.

## TARGETS-006 www-equivalence clarification

`user-confirmed` (2026-09-18): one stored exact host is what the person typed.
Matching treats `www.<host>` and `<host>` as one paused website. No other
subdomain, suffix, or wildcard coverage is added. The sync format is
unchanged. Accepted by the maintainer on 2026-09-18 in PR #72.
`superseded` in part by the `TARGETS-014` amendment below: other
subdomains are now covered.

## TARGETS-014 subdomain amendment

`user-confirmed` (2026-12-11): the maintainer decided that a blocked
website covers all its subdomains on every platform and confirmed this
text, its residuals, and that a stored `www` name covers the whole site in
the `TARGETS-014` pull request. It replaces "No other subdomain, suffix, or
wildcard coverage is added" above and the statement under "Exact-domain and
request boundary" that a selected `example.com` does not match
`mail.example.com`.

A stored host and its `www` name stay one paused website. The website's
base is the stored host without its leading `www` label when at least two
labels remain, and the stored host otherwise. After the existing case and
terminal-dot normalization, a name matches when it equals the base or ends
in a dot followed by the base. A stored `example.com` or `www.example.com`
matches `example.com`, `www.example.com`, `mail.example.com`, and
`a.b.example.com`. A stored `music.example.com` matches itself,
`www.music.example.com`, and the names below it, but not `example.com` or
`video.example.com`. Labels compare whole, so `badexample.com` and
`example.com.evil.net` never match, and an IP literal never matches. The
stored value, the `ExactDomain` input contract, and the sync format do not
change. The iPhone already behaves this way, because Screen Time's web
domain restriction covers subdomains (`observed` 2026-12-11). Android's
DNS-only VPN applies the same rule to each name it answers.

A window rule (`TARGETS-013`) stays with its stored entry. A name that
several entries cover is blocked while any of them is blocked, and its
window page shows the first time at which all of them are open together.
In "Required implementation evidence", the subdomain negative case and the
subdomain control of the physical matrix become positive cases; the
sibling cases stay negative.

Residuals:

- The pre-Apply and post-Apply chain checks resolve only the stored names.
  A proxy exception that the person set for one subdomain of a paused
  website lets that subdomain through.
- Screen Time on the iPhone restricts web content only. The Mac proxy and
  Android's VPN act for every application, so a stored parent such as
  `google.com` or `apple.com` also denies the names that applications use
  below it, such as push or account services.
- A stored host is what the person typed: a stored public suffix such as
  `co.uk` or `github.io` covers every site below it.

## Context

The macOS MVP needs to deny selected exact website domains without TLS
interception, record no browsing history, preserve unrelated network settings,
and explain a blocked navigation without claiming arbitrary-browser or bypass-
resistant enforcement.

[ADR 0004](0004-macos-helper-ownership-and-lifecycle.md) assigns the loopback
proxy and browser presentation to a normal-user Swift session helper and
assigns only atomic system-proxy ownership and recovery to a minimal root
daemon. It deliberately deferred browser coverage, proxy coexistence, exact-
domain request behavior, presentation, and network-transition policy.

`observed`: the final feasibility spike at revision
`bcdc8ce9b91ecb7569c2d98b568d5fd64c25455c` denied one exact synthetic host in
Safari and Chrome on one physical Mac, relayed an unselected control, presented
a fixed browser destination, restored the exact proxy baseline, and performed
no TLS interception. A later Firefox follow-up passed only in an isolated
disposable profile that was forced to use system proxy settings and changed
external-link behavior. A browser-independent presentation attempt could not
reliably replace the same visible tab, and generic focus or keyboard automation
was rejected as unsafe. Those results establish bounded mechanism feasibility,
not production support.

The product therefore needs a deliberately small contract whose positive
claims can be proved by [MACOS-004](../tasks/mvp-roadmap.md), whose privacy
costs are explicit, and whose unsupported environments fail truthfully.

## Decision

### Browser support and evidence

The positive macOS browser matrix is:

| Browser surface | Network-denial claim | Same-tab presentation claim |
| --- | --- | --- |
| Safari bundled with a supported macOS release | HTTP and HTTPS in regular and Private Browsing windows | Frontmost top-level tab in regular and Private Browsing windows |
| Google Chrome Stable | HTTP and HTTPS in regular and Incognito windows | Frontmost top-level tab in regular and Incognito windows |

Both claims require the browser to use the active network service's system
HTTP and HTTPS proxy settings. Same-tab presentation additionally requires the
browser to be running, Apple Automation permission to be available, and the
exact context to pass the physical matrix. Posato does not classify a Safari
window as regular or private because Safari exposes no accepted mode property;
both modes must pass separately before the Safari presentation claim ships.

Firefox is unsupported. Posato does not inspect or mutate an ordinary Firefox
profile to select system-proxy mode or change external-link behavior. Safari
Technology Preview, Chrome channels other than Stable, Chromium, Edge, Brave,
Arc, other browsers, WebViews, and in-app browsers are also unsupported.
Incidental compatibility is not a support claim.

Managed browser proxy policy, proxy-controlling extensions, browser launch
flags, or any client behavior that ignores or bypasses system proxy settings
is outside the claim. The MVP is not administrator-resistant and does not try
to discover or override every such path.

A release claim requires physical evidence on the latest available patch of
the current and immediately preceding supported macOS major versions, their
bundled Safari versions, and current Chrome Stable. The evidence records exact
operating-system and browser versions plus its date. A new macOS or Chrome
major version is `notYetVerified` until that matrix passes; a release or
support update cannot infer coverage from the feasibility spike or an older
major line.

### Network denial and its limits

Network denial is the enforcement guarantee. Friendly presentation is a
separate bounded operation and can never turn a denied route into an allowed
route.

The initial supported web-port surface is:

- cleartext HTTP on port 80; and
- HTTPS through `CONNECT` on port 443.

A selected exact host is denied before the supported-port check, so changing
the port cannot create a direct route. An unselected destination on any other
port is rejected rather than sent direct. The nonstandard-port limitation must
be disclosed before activation and in release support material.

Enforcement begins with the first request routed through the proxy after
activation. Posato does not erase an already rendered page, browser back-
forward cache, service-worker or offline response, completed download, or
media already resident in the browser. Product language describes network
denial rather than content erasure.

### Exact-domain and request boundary

[TARGETS-001](../tasks/mvp-roadmap.md) owns user-input validation and must
produce one canonical DNS `ExactDomain`: lowercase ASCII IDNA A-labels with no
terminal dot, wildcard, IP literal, single-label or local name, scheme,
userinfo, port, path, query, or fragment.

The proxy revalidates the untrusted network representation. DNS names compare
case-insensitively after accepting at most one terminal dot. A selected
`example.com` matches `www.example.com` and the reverse; it does not match
`badexample.com`, `mail.example.com`, or another suffix. The port does not
change a selected-host match. IPv4 and IPv6 literals can never match an
`ExactDomain`.

For proxied HTTP, the request target must be an absolute-form `http` URI and
there must be exactly one valid `Host` field. Canonical authority and effective
port must agree. For `CONNECT`, the request target must be one valid `host:port`
authority, there must be exactly one valid `Host` field, and the authorities
must agree.

Raw Unicode, userinfo, missing or duplicate `Host`, conflicting authority,
invalid ports, invalid or ambiguous labels, malformed framing, unexpected
request forms, and more than one terminal dot are rejected for that connection
with no direct fallback. Exact input, framing, header, body-chunk, connection,
and deadline bounds are selected by MACOS-004 and tested at their boundaries.

Allowed HTTPS is an opaque tunnel after `CONNECT`; Posato does not inspect SNI,
certificates, TLS plaintext, paths, or content. Allowed HTTP is relayed using
bounded parsing and streaming. Direct upstream sockets bypass system proxy
resolution so the helper cannot recurse through its own listener.

### Proxy resolution and coexistence

Supported activation begins on one stable primary Wi-Fi or Ethernet service.
The listener and daemon reconciler are ready first, and repeated reads must
identify the same primary service before mutation.

The following are incompatible with activation:

- any enabled manual HTTP, HTTPS, or SOCKS proxy;
- a managed or global proxy;
- PAC or automatic proxy discovery; and
- a detected active VPN, network relay or filter that changes routing, or
  iCloud Private Relay.

Posato neither changes nor disables those mechanisms. An override that the
accepted public boundaries cannot detect remains an explicit non-resistant
residual, not a positive protection claim.

Disabled proxy tuple values and every unrelated proxy dictionary key are
preserved under ADR 0004. Before Apply, the helper resolves the complete
candidate proxy chain for both supported schemes and every selected
`ExactDomain` without making a target request. The ordered result must contain
exactly the Posato loopback route and no `DIRECT`, PAC, alternate proxy, or
later fallback entry. After Apply, the helper repeats the check against the
effective system settings before reporting active enforcement. Any additional
route fails; a post-Apply failure immediately enters ADR 0004 restoration. An
environment whose unavoidable chain contains another route is unsupported.

Captive-portal coexistence is unsupported. The person completes network sign-
in before Apply. Posato adds no portal probe, exception, automatic sign-in, or
browser-history collection. A system-reported unsatisfied path or detected
portal condition fails before mutation; an undetected portal remains a stated
limitation and can require deliberate early end followed by Retry.

A transient upstream outage on an otherwise unchanged service fails only the
affected allowed connection. It does not broaden policy or claim that the
session ended.

### Fixed presentation

A blocked cleartext HTTP request receives the fixed local presentation
directly. A blocked HTTPS `CONNECT` is rejected before TLS and emits one host-
free, in-memory presentation signal.

The same loopback listener has one internal exception before general proxy
routing: a bounded, bodyless origin-form `GET /blocked` with no query or
fragment and exact `Host: 127.0.0.1:<current-listener-port>`, received on the
IPv4 loopback-bound listener. It serves the page locally and is never policy-
matched or forwarded. Every other origin-form request, loopback authority,
path, method, port, recursion attempt, or body is rejected.

The self-contained page contains no selected or attempted target, query,
fragment, third-party or network asset, or session-mutation endpoint. It uses
the accepted design language: the site is paused, the session end is shown
when available, and the person is routed to Posato. MACOS-004 owns the safe
fixed app-activation interaction; the page cannot end or change a session.

For Safari and Chrome, the adapter captures the narrowest browser, window, and
tab reference exposed by that browser, reads only that tab's current URL,
reduces it to scheme and canonical host, checks membership in the current
selected-domain set as close to mutation as the API permits, writes only the
fixed local destination, and verifies the result. A detectable mismatch,
permission failure, or race causes no further navigation.

Apple Events provides no compare-and-swap between URL validation and mutation.
A rare undetected change can therefore cause the captured tab to be replaced
after its URL is no longer selected. This time-of-check/time-of-use outcome is
an accepted presentation residual. Posato rate-limits attempts, never treats
presentation as enforcement, and never stores or restores the displaced URL.

There is no browser extension, profile mutation, TLS interception, certificate
installation, DNS or VPN enforcement, JavaScript injection, synthetic input,
generic browser automation, or arbitrary `NSWorkspace.open` fallback.

### Privacy and data lifetime

Kotlin owns policy. The normal-user session helper holds the canonical selected-
domain set only while enforcement needs it. The root daemon and its durable
ownership state never receive domains, browser events, URLs, or application
identities.

The mechanism has two explicit transient-processing boundaries:

- HTTP relay necessarily holds a bounded request line and headers plus bounded
  body chunks, including path, query, cookies, or other headers supplied by the
  browser, solely long enough to validate framing and authority and relay the
  request; and
- after a host-free blocked signal, the Safari or Chrome adapter necessarily
  holds one current top-level URL solely long enough to avoid replacing an
  unrelated tab and to write the fixed destination.

HTTPS handling holds the CONNECT authority and opaque tunnel chunks but never
TLS plaintext. Request, tunnel, and URL buffers are released promptly after
routing or presentation. Owned mutable sensitive buffers are cleared where the
runtime supports it; Posato does not claim complete erasure of browser,
framework, or managed-runtime copies.

These values are transit data, not product records. Posato retains no browsing-
history model, per-request record, allowed or blocked navigation event, request
or target counter, page title or content, cookie, header, path or query,
endpoint IP, or tab timeline. None enters OSLog, diagnostics, crash metadata,
support export, process arguments or environment, IPC outcomes, or durable
state. Only target-free current capability status and accepted stable failure
categories may leave the helper.

The host-free signal and a bounded monotonic presentation debounce exist only
in memory and are discarded at session end. Browser-owned history or cache may
contain the person's attempted URL and the fixed page; Posato neither reads
historical entries nor clears, reconstructs, or restores browser state.

### Failure, network transitions, and recovery

Settings are never applied until the listener is bound and self-tested and the
daemon reconciler is ready. Active enforcement is not reported until the
complete applied tuples, effective no-fallback route, and a target-free
synthetic listener route are independently verified.

Malformed, oversized, timed-out, unsafe-port, recursion, unexpected-method or
framing, and resource-exhaustion input fails closed for that client, never
`DIRECT`. An upstream failure affects only that allowed connection.
Presentation failure records only target-free current capability status and
keeps network denial intact.

Listener failure, lease or IPC invalidation, an owned-tuple mismatch, sleep,
wake, or primary-service change ends the active-enforcement claim and invokes
ADR 0004 reconciliation. Sleep begins restoration. Posato never silently
transfers or reapplies settings after wake or a service change. Restoration
remains tied to the recorded service; if session intent remains active, an
explicit Retry performs fresh preflight and a newly authorized Apply. A service
that cannot be reconciled uses ADR 0004 `recoveryRequired` behavior.

The loopback listener remains available until restoration is independently
verified. Normal expiry and early end restore before stopping it and cancel
presentation work and debounce state. Recovery never navigates back, restores
an attempted URL, closes a tab or window, modifies a profile, or clears browser
data. Persistent Apple Automation permission and release removal guidance stay
with [RELEASE-001](../tasks/mvp-roadmap.md).

## Required implementation evidence

MACOS-004 must automate the important parsing, policy, privacy, and recovery
boundaries, including:

- canonical equality, one-terminal-dot equivalence, and sibling, subdomain,
  IP-literal, raw-Unicode, authority, `Host`, port, framing, and origin-form
  negative cases;
- the one positive local `GET /blocked` route and negative method, body, host,
  path, query, port, and recursion cases;
- bounded request and connection resources, no-direct fallback, direct
  upstream no-recursion behavior, host-free events, redacted outcomes, and
  cleanup of transient state; and
- complete candidate and effective proxy-chain validation, including listener
  failure with a cache-busted selected target that never falls back direct.

The physical release matrix must cover, on every claimed exact version:

- Safari and Chrome regular plus private/incognito HTTP and HTTPS exact denial,
  fixed same-tab presentation, an allowed control, and sibling/subdomain
  controls;
- missing or denied Automation permission, a browser not running, and an
  adapter mismatch or failed verification without weakening denial;
- conflicting HTTP, HTTPS, SOCKS, managed proxy, PAC, and autodiscovery state;
- detected VPN, Private Relay, and not-ready network conditions;
- sleep, wake, primary-service change, listener failure, helper/daemon failure,
  complete no-fallback behavior, and exact cleanup; and
- synthetic privacy canaries proving that no target, full URL, path, query,
  header or body marker, browser event, or request count enters logs,
  diagnostics, IPC outcomes, or durable state.

## Consequences

- Safari and Chrome Stable are the only intended positive browser claims, and
  MACOS-004 physical evidence gates each exact release claim.
- Network denial remains truthful when presentation is unavailable, but
  friendly presentation requires Automation permission and has an accepted
  rare tab-replacement race.
- Only ports 80 and 443 are supported; nonstandard web traffic can fail during
  a session rather than bypass enforcement.
- Existing rendered, cached, offline, downloaded, or resident content is not
  erased.
- Cleartext HTTP transit bytes and one current-tab URL exist briefly in the
  normal-user helper, but never become product, diagnostic, or durable data.
- Existing proxy automation, detected routing overlays, captive portals, and
  undetectable browser overrides limit coexistence and bypass claims.
- Sleep and network changes favor restoration and explicit Retry over seamless
  background continuation.
- This decision adds no production code, dependency, browser component,
  telemetry, or production-readiness claim.

## Alternatives considered

### Claim every system-proxy-compatible browser

Rejected. Browser proxy adoption and presentation differ, and the feasibility
result did not establish arbitrary-browser support.

### Support Firefox by configuring its profile

Rejected for the MVP. The successful follow-up changed an isolated disposable
profile. Inspecting or mutating an ordinary profile would add private data,
compatibility, recovery, and ownership surfaces with no current requirement.

### Add a browser extension or intercept TLS

Rejected. Either choice adds distribution, permission, security, update, and
privacy surfaces that the loopback-denial contract does not need.

### Use generic URL opening or synthetic focus and keyboard input

Rejected. The spike could not guarantee the same visible tab, and synthetic
input can target the wrong application.

### Permit a direct fallback or silently resume on another network service

Rejected. Either behavior can make an active claim false. The contract instead
rejects every fallback route and restores before an explicit Retry.

### Treat denial and browser presentation as one success

Rejected. A presentation adapter can fail after the network route is already
denied. Combining them would either weaken enforcement or report its state
incorrectly.

## Downstream ownership

- TARGETS-001 implements the canonical `ExactDomain` input contract.
- MACOS-003 fixes the concrete helper/daemon protocol, identifiers, limits,
  build wiring, and recovery implementation required by ADR 0004.
- MACOS-004 implements this proxy and browser contract and supplies the
  automated and physical evidence above.
- SESSION-001 owns product session state, early end, action-required messaging,
  and Retry orchestration.
- RELEASE-001 rechecks exact supported versions, Automation and network
  disclosures, signing, notarization, distribution, removal, manual recovery,
  privacy notice, and public support language.

## Sources checked on 2026-08-26

- [Apple proxy settings](https://support.apple.com/en-gb/guide/mac-help/mchlp2591/mac)
- [Apple proxy resolution](https://developer.apple.com/documentation/cfnetwork/cfnetworkcopyproxiesforurl%28_%3A_%3A%29)
- [Apple system proxy settings](https://developer.apple.com/documentation/cfnetwork/cfnetworkcopysystemproxysettings%28%29)
- [Apple Private Relay compatibility](https://support.apple.com/en-ie/102022)
- [Apple network-service order](https://support.apple.com/en-ae/guide/mac-help/mchlp2711/mac)
- [Chromium proxy behavior](https://chromium.googlesource.com/chromium/src/+/main/net/docs/proxy.md)
- [Mozilla Firefox connection settings](https://support.mozilla.org/en-US/kb/connection-settings-firefox)
- [RFC 9110: HTTP semantics](https://www.rfc-editor.org/rfc/rfc9110.html)
- [RFC 9112: HTTP/1.1](https://www.rfc-editor.org/rfc/rfc9112.html)
- [RFC 3986: URI generic syntax](https://www.rfc-editor.org/rfc/rfc3986.html)
- [RFC 5890: IDNA definitions](https://www.rfc-editor.org/rfc/rfc5890.html)

## Related records

- [MVP scope](../product/mvp-scope.md)
- [Design contract](../../DESIGN.md)
- [Apple MVP threat model](../security/apple-mvp-threat-model.md)
- [Diagnostics and support-data policy](../security/diagnostics-and-support-data.md)
- [macOS helper ownership and lifecycle](0004-macos-helper-ownership-and-lifecycle.md)
- [macOS enforcement synthesis](../wiki/topics/macos-enforcement.md)
- [MACOS-002 brief](../tasks/specifications/macos-002-browser-enforcement-contract.md)
- [MACOS-002 execution](../tasks/executions/macos-002-browser-enforcement-contract.md)
