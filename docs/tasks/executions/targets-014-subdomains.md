# Execution: `TARGETS-014`

- **Brief:** [targets-014-subdomains](../specifications/targets-014-subdomains.md)
- **Status:** `done`
- **Review tier:** `high-risk`
- **Implementer:** Claude Code agent
- **Reviewer:** independent agents (plan and completed-change reviews, 2026-12-11)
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
5. Authorities: ADR 0005 amendment and `DESIGN.md` (`user-confirmed`
   2026-12-11), `macos-enforcement` and `mvp-open-questions` wiki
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

- The macOS helper's `ExactHostPolicy` became `WebsiteHostPolicy`: a
  listed entry covers its website base (one leading `www` label dropped
  when two labels remain) and every name below it; `nextOpening` waits for
  every covering entry. Android's `DnsPolicy` holds every covering entry.
- Failing first: 14 Swift expectations in five tests (matching, the
  inverted router case, two covering entries, the subdomain relay end) and
  4 of 8 `DnsPolicyTest` cases. One was a latent Android defect: a listed
  `www.example.com` never blocked `example.com`, while the Mac did.
- The Swift-only `wwwCounterpart` lost its last production caller; the
  shared vector now checks that each pair covers the other through
  `matches`.
- Hints changed in all six catalogs; the row caption stays.

## Completed-change review

- **Verdict:** approved (independent agent, 2026-12-11), with an English
  back-translation of the de, fr, es, and pt hints.
- **Critical or Required findings:** none.
- **Advisory findings:** declined `www.com` cases for `DnsPolicyTest`
  (tests after the implementation, testing policy); reported for the
  maintainer: ADR 0010 still says "exact-name DNS denial" for Android
  (`PLATFORM-007` amends ADR 0010), `docs/product/pause-sets-decisions.md`
  speaks of "one exact website and its `www` form", and the limits page
  could name the reach of a listed parent.

## Verification

| Check run | Result | Evidence |
| --- | --- | --- |
| `:macosHelper:swiftTest`, `DnsPolicyTest` (failing first) | fail, then pass | 14 Swift expectations and 4 Android cases red before the change; 268 Swift and 8 Android tests green after |
| `./gradlew quality` at `3fd64557` | pass | 11 min 35 s |
| Android emulator (`posato-android` AVD), set `badssl.com`, `foo.example.com`, `ample.com` | pass | during the pause the six covered names answered `127.0.0.1`; `example.com` and `www.example.com` resolved to the site (the emulator's forwarder read `unreachable` on some tries, never paused); after End early `http.badssl.com` and `badssl.com` resolved |
| Mac, Tart `primary` clone, same set | pass | `observe`: the six covered names `paused`, `example.com` and `www.example.com` `loaded` during the pause, `http.badssl.com` `loaded` after End early; Safari and Chrome showed "This site is paused until 10:51" for `https://http.badssl.com/` |

## Blockers and accepted risks

- The wired XCover7 was behind its credential lock screen, so the Android
  leg ran on the Posato emulator.
- The maintainer confirmed every authority text and the copy on
  2026-12-11 (`user-confirmed`).
- Release 1.9 must ship `TARGETS-014` and `PLATFORM-007` together: the
  hints are shared, so Linux and Windows would otherwise describe subdomain
  coverage they lack (`user-confirmed`, 2026-12-11).

## Final

- **Status:** `done`
- **Outcome:** a paused website covers its `www` name and every subdomain
  on the Mac and Android, while suffix siblings and a listed subdomain's
  parent stay open; AC-01 to AC-05 met on a Tart `primary` clone and the
  `posato-android` emulator at `3fd64557`, whose product tree equals the
  head; ADR 0005 amendment, `DESIGN.md`, and copy `user-confirmed`
  (2026-12-11). Release 1.9 ships it together with `PLATFORM-007`.
