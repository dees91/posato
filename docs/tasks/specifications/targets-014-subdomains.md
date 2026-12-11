# `TARGETS-014`: A paused website covers its subdomains on the Mac and Android

- **Review tier:** `high-risk`
- **Tier reason:** it changes what the macOS helper's proxy and Android's VPN
  deny, a security and enforcement boundary, and amends accepted ADR 0005.
- **Dependencies:** roadmap revision 60 (PR #283); runs beside
  `PLATFORM-007`, which brings the same rule to Linux and Windows.
- **Integration group:** its own pull request.
- **Authority:** [release roadmap](../release-roadmap.md) row `TARGETS-014`;
  maintainer decision of 2026-12-11 (`user-confirmed`): a blocked website
  covers all its subdomains on every platform.
- **Record:** [execution record](../executions/targets-014-subdomains.md)

## Outcome

During a pause on the Mac and on Android, a listed website is blocked under
its own name, its `www` name, and every subdomain, as the iPhone's Screen
Time already blocks it.

## Boundaries

- One rule for both: a listed host and its `www` name are one website (as
  `TARGETS-006` made them); the website covers that pair and every name that
  ends in `.` plus the host without its `www.` label. A listed
  `music.youtube.com` covers itself and names below it, never
  `youtube.com` or `www.youtube.com`. Labels compare whole, so
  `notyoutube.com` and `youtube.com.evil.net` stay open.
- Changes the macOS helper's matching (proxy denial, window opening time,
  relay ends, same-tab presentation) and Android's `DnsPolicy`. A window
  rule still belongs to the listed entry: a name covered by several entries
  is blocked while any of them is blocked.
- Not changed: the stored and synchronized data, the input contract, the
  duplicate check (a listed subdomain under a listed site stays a separate
  row, so it can keep a stricter window), iOS (Screen Time already covers
  subdomains), Linux and Windows (`PLATFORM-007`), ADR 0010, `PRIVACY.md`.
- Copy that says other subdomains are separate entries changes in every
  shipped language.

## Acceptance

- `AC-01` — On the Mac in a Tart VM, during a pause the listed host, its
  `www` name, and a subdomain return the pause page through the proxy, and
  Safari and Chrome show the pause page for a subdomain; a suffix sibling
  and the parent and siblings of a listed subdomain load.
- `AC-02` — After the pause ends, the subdomain loads on the Mac.
- `AC-03` — On Android the same names answer `0.0.0.0` or load in the same
  way, during and after a pause.
- `AC-04` — Boundary tests, failing first, pin the rule in the helper and in
  `DnsPolicy`, including window rules of covering entries.
- `AC-05` — ADR 0005, `DESIGN.md`, the wiki, the verification feature map,
  and the editor and add-field hints describe the new rule.

## Verification

- Swift helper tests and Android unit tests; `./gradlew quality`.
- `posato-control observe -t desktop --vm primary` with several `--website`
  probes during and after a pause, and Safari and Chrome pause pages in the
  guest; `observe -t android` with the same names on the Posato emulator or
  the test phone.

## Decisions or blockers

- Gate before the pull request: the maintainer confirms the ADR 0005
  amendment, the `DESIGN.md` line, and the new copy, which are
  `agent-delegated` until then: that a listed `www` name covers the whole
  site, how windows of several covering entries combine, and the residuals.
- Gate before release 1.9: the hints are shared by every platform, so
  Linux and Windows describe subdomain coverage they lack until
  `PLATFORM-007` merges; 1.9 ships both rows or neither.
- Residuals recorded in the amendment, not checked in code: a proxy
  exception the person set for one subdomain lets it through; the Mac proxy
  and Android's VPN act for every app, not only browsers, so a listed
  parent such as `google.com` also blocks the names apps use under it; a
  listed public suffix such as `co.uk` covers every site below it.
