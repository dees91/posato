# Execution: `TARGETS-014`

- **Brief:** [targets-014-subdomains](../specifications/targets-014-subdomains.md)
- **Status:** `active`
- **Review tier:** `high-risk`
- **Implementer:** Claude Code agent
- **Reviewer:** pending
- **Branch:** `targets-014/subdomains`
- **Updated:** 2026-12-11

## Plan

1. Write failing boundary tests first: Swift `ExactHostPolicyTests` (the
   flipped subdomain cases, suffix siblings, a listed subdomain, a listed
   `www` name, trailing dot, A-labels, `www.com`), a `HostWindowPolicy`
   opening-time case for a subdomain under two covering entries, and
   `DnsPolicyTest` cases for subdomains, a listed `www` name, and window
   rules of covering entries; invert the router case in
   `BoundedProxyRequestParserTests` (a `CONNECT` to `mail.example.com`
   tunnelled) and add a subdomain tunnel ended when its parent's window
   closes in `WebsiteWindowProxyTests`.
2. Helper: rename `ExactHostPolicy` to `WebsiteHostPolicy` and match a host
   when it equals the listed website's base (the host without one leading
   `www.` label when at least two labels remain) or ends in `.` plus that
   base; `HostWindowPolicy.nextOpening` takes every covering entry.
3. Android: `DnsPolicy` holds every listed entry that covers the name under
   the same rule; blocked when any is blocked, open time the earliest close.
4. Copy: `targets_host_www` and `targets_add_hint` in all six catalogs.
5. Authorities: ADR 0005 amendment and `DESIGN.md` (`agent-delegated`
   until confirmed), `macos-enforcement` and `mvp-open-questions` wiki
   pages, feature map, log.
6. Verify on the Mac in a Tart VM and on Android with set A `badssl.com`
   and set B `foo.example.com` plus `ample.com`: during the pause
   `badssl.com`, `www.badssl.com`, `http.badssl.com`, `a.b.badssl.com`,
   `foo.example.com`, `bar.foo.example.com` blocked; `example.com` (parent
   of a listed subdomain and suffix sibling of `ample.com`) and
   `www.example.com` load; after the end `http.badssl.com` loads. Safari
   and Chrome show the pause page for `https://http.badssl.com/`.
   `./gradlew quality`; completed-change review including the translations.

## High-risk plan review

- **Verdict:** changes-required, resolved (independent agent, 2026-12-11).
- **Critical or Required findings:** `DESIGN.md` missing from the plan; the
  amendment needs the maintainer's confirmation before the pull request;
  shared hints would be false on Linux and Windows before `PLATFORM-007`;
  the device-wide reach of a listed parent was not recorded.
- **Resolution:** `DESIGN.md` added; both gates and the residuals are in the
  brief and the amendment. Accepted advisory items: the inverted router
  case, a subdomain relay-end test, concrete probe hosts, a public-suffix
  boundary test. Declined: probing a synthetic subdomain in the chain check.

## Result

- pending

## Completed-change review

- **Verdict:** pending

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |

## Blockers and accepted risks

- pending

## Final

- **Status:** pending
- **Outcome:** pending
