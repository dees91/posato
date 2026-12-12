# `TARGETS-015`: A daily budget of unlocks for a website

- **Review tier:** `high-risk`
- **Tier reason:** New mandatory format-1 operations enter the synchronized model (ADR 0006), a window opened on one device lifts a block on every device of the workspace, a new time-stamped record is kept and synced, and each helper's plan, the Mac pause page, and the privacy text change (ADR 0004, ADR 0005, ADR 0010, `PRIVACY.md`, threat model).
- **Dependencies:** `TARGETS-013` (windows), `TARGETS-014` (subdomains), and `MACOS-025` (atomic replacement on the Mac) are done. The Linux and Windows phase depends on `PLATFORM-007` (local resolver, PR #286, in review).
- **Integration group:** `PR-DAILY-BUDGET`
- **Authority:** [Release roadmap](../release-roadmap.md) row `TARGETS-015`, revision 62; [daily budget decisions](../../wiki/topics/allowlist-and-daily-budgets.md#decisions-for-the-daily-budget) (`user-confirmed` 2026-12-12); a clickable mock-up the maintainer accepted on 2026-12-12, kept outside the repository; [website windows](../../product/pause-sets-decisions.md#website-windows-targets-013).
- **Record:** [`../executions/targets-015-daily-budget.md`](../executions/targets-015-daily-budget.md), created when implementation starts.

## Outcome

A website in a pause set can carry a daily limit (15, 30, 45 minutes, 1 or 2 hours). During a pause the person asks Posato for 5, 10, or 15 minutes of it; the website opens on every device of the workspace for that window, the whole window leaves the day's allowance when it opens, and the allowance renews at midnight.

## Boundaries

- **Decide first.** The product rules, the `DESIGN.md` screens and copy, the ADR amendments, `PRIVACY.md`, and the threat model pass an independent security review and are accepted by the maintainer before product code, as for `TARGETS-013`.
- **Accepted UX (mock-up, 2026-12-12).** "Daily limit…" (hourglass icon) beside "Open briefly…" in a website's row menu, and beside it under the row's swipe on iOS; every item of that menu has an icon, and "Open briefly…" gets its missing clock icon (`WebsiteBrowser.kt`). Session, during a pause, has a "Daily limit" section with one row per budgeted website: ask for 5, 10, or 15 minutes, or "the rest" when less is left; an open window shows "Open until HH:MM · N min left" with progress (a deliberate addition to `DESIGN.md`); the Mac adds "Close now". Used up: "Limit for today used up · renews at midnight". At a window's close a notification says the website is paused again and how much is left. The Mac pause page says what is left and sends the person to Posato, or that the limit is used up; it gets no buttons.
- **Decided rules** (`user-confirmed` 2026-12-12): a window leaves the allowance whole when it opens, even if closed early; renewal at midnight on the device's clock; one allowance shared by the person's devices; a window applies on all of them; a budget or an "Open briefly" rule, never both; the budget works only during a pause (manual or scheduled), with one daily counter, and breaks never consume it. The wiki decisions and the product page are brought into line with this list.
- A website is the listed entry with its `www` form and subdomains (`TARGETS-006`, `TARGETS-014`); a budget belongs to one website in one set.
- **Non-goals:** budgets for applications, the allowlist pause, usage measurement, browsing history, retiring "Open briefly" (after 1.9), a shield configuration extension on iOS.

## Synchronized model (proposal for the ADR 0006 amendment)

- **Supersedes:** "kinds 1-22 are mandatory, 23-127 rejected" becomes 1-25 and 26-127; the checkpoint entry list admits kind 23 beside 14, 15, 17, 18; checkpoint and replica-base states accept a `highestKind` at or below the reader's, so a 1.8 base (22) stays authentic after the upgrade instead of failing the open (`CheckpointStateRules`).
- **Kind 23 `set-domain-budget`**: set id, kind 2 domain payload, `u8` minutes from {15, 30, 45, 60, 120}, or 0 for none. **One register with kind 22** per `(set, domain)`: the greatest of the kind 22 and kind 23 operations wins, and a none of either kind projects nothing, so "never both" converges in any order without a companion none. A later kind 15 (or kind 3) clears it, as for kind 22. A rule from a 1.8 device that orders later replaces a budget. First link and import follow kind 22 (workspace wins; import order 15, 14, then 22 or 23).
- **Kind 24 `budget-window-open`**: kind 2 domain payload, `i32` local date (the author's epoch day), `u8` length 1-15, `u8` budget applied (the smallest budget of the parts covering the website on the author). The window starts at the operation's own clock time and ends `length` later; no separate start field. A writer refuses to open a window while its clock runs more than 60 s ahead of its wall clock (a fast author's clock already received), so a window never starts late; Session says to try again. Validation rejects (`invalid-operation`) a date outside the UTC days of `t - 12 h` to `t + 14 h` for clock time `t`, an applied budget outside the fixed choices, and a length above it. The operation identifier names the window. **Kind 25 `budget-window-close`**: a window's operation identifier; it ends the window everywhere and refunds nothing; a close for an unknown or pruned window does nothing.
- **Reduction and admission.** Summaries are order-insensitive: the register above, and grow-only sets of kinds 24 and 25. Admission is a pure function of those sets: for one website and one date, windows in total order are admitted while their sum stays within each window's applied budget. Every device therefore admits the same windows and counts them on the author's date, whatever its time zone or running parts; concurrent offline windows never exceed the budget once both are received, and one that does not fit is ignored, which only blocks more. Shown remaining = current budget minus admitted windows of the device's current date.
- **Evaluation.** A part covering a website is open for it while it has a budget for every entry of the website's class (nested entries such as `m.example.com` under `example.com` included) and an admitted, unclosed window covers `t`; a covering part without one, including a part holding the website only through retention, keeps it blocked. The website is open only while every covering part is open. Running parts gate opening at evaluation, never admission. `blockedNow = held - open(t)`; retention, limits, and capacity are unchanged.
- **Bound and security.** Per website and date at most 120 minutes, so at most about 360 minutes in any 24 hours across neighbouring dates, can open on a device that has received the windows; opening on demand is a new capability of a workspace-key holder (`R-01`), visible in Session. A window whose clock time is in the future opens at that time. Residuals as for kind 22: a closed iPhone, or a Linux or Windows device whose app is not running, applies a window or a close only when Posato runs there (blocks more until then, or keeps an already applied window until its end).
- **Pruning.** Checkpoints drop windows (and their closes) dated before the UTC day of `H` minus 2; the local base gives them their own cut at the UTC day of `N` minus 2, not `H`.
- **Older devices.** A 1.8 device rejects kinds 23-25, stops receiving with "Sync needs attention" once any device sets a budget or opens a window, still publishes, and keeps the website blocked; a 1.8 joiner passes over a newer checkpoint. A downgrade fails closed. Release notes: "Update Posato on your other devices to keep them in sync." No data migration.
- **Export and import (`TARGETS-007`).** An optional per-set budget field beside the window rules; windows are never exported.

## Enforcement per platform

- **Mac (ADR 0004, ADR 0005).** The Apply's window plans gain the budget windows that are open now or start later, under an explicit cap (over the cap the plan is ignored and the website stays blocked), and the remaining minutes per budgeted website (0-120) for the page. The helper evaluates them with its wall-clock deadline and ends the website's tunnels at each close. Changes go through the `MACOS-025` replacement. Two new fixed, host-free page forms for "N min left" and "used up", validated as strictly as `/blocked/opens/HHMM`.
- **iPhone and iPad.** The system shield stays. From Session the app registers the window's close activity first, then authors kind 24 and lifts the website; with no room under the 20-activity limit nothing is authored, so no allowance is lost. The close notification is scheduled at opening and withdrawn when a close arrives.
- **Android.** `DnsPolicy` evaluates the windows; an exact alarm closes them; answer lifetimes stay at the 30 s floor of ADR 0010 and PR #286.
- **Linux and Windows (after `PLATFORM-007`).** The helper's plan (ADR 0010) carries the windows with the same cap; the resolver keeps its 30 s lifetime cap during a window; Windows re-adds the website's addresses to its filters at the close. When routing is skipped or fails open, the Linux `/etc/hosts` block and Windows filters follow the windows as today. Ending a website's Linux connections at the close needs the addresses answered for it during the window held in memory, which `PLATFORM-007`'s "keeps nothing" excludes: an open question below.
- **Limits page.** A page already open can stay reachable up to about a minute after a window closes, longer on Linux without connection ending.

## Privacy

- Stored and synced, encrypted like set contents: each website's daily limit, and per window the website, local date, start, length, applied budget, the authoring device (the operation's author), and an optional close. A window records that the person asked Posato to open a website; Posato never sees whether a page loaded, which pages, or for how long. Nothing of it enters diagnostics or logs.
- Retention: on a device, rows stay at least 8 days, until compaction (rows older than 8 days, at least 200 of them), and the summary keeps no window older than two days; without compaction they stay until **Remove workspace**. The iCloud zone and folders keep every bundle. `PRIVACY.md` changes its "any other activity record" sentence to name these records, and the threat model adds an asset row for them, separate from `A-01`.

## Texts and tooling

- New copy in English and every shipped language (`PosatoLocales.SHIPPED`), reviewed per [localization](../../development/localization.md); `DESIGN.md` gains the section and the menu-icon rule.
- `posato-control`: `flow set --budget <website>=<minutes|off>` through "Daily limit…", a Session flow to ask for, close, and read a window, scenarios per target; `verify-posato` feature map and skill in the same PR.

## Acceptance

- `AC-01` — The rules are in the pause-set product page with provenance, `DESIGN.md` shows the menu, Session section, notification, and Mac page, and the ADR 0006, 0004, 0005, 0010 amendments, `PRIVACY.md`, and the threat model pass an independent security review and maintainer acceptance before product code.
- `AC-02` — Cross-target vectors, read by tests written failing first, pin: kinds 23-25 encoding and validation (date range, applied budget, length); the shared register with kind 22 in both orders and a later 1.8 rule; admission of concurrent over-budget windows; the writer's refusal when its clock runs ahead; dates across zones and midnight; nested entries; closes; pruning; a 1.8 base and checkpoint opening after the upgrade.
- `AC-03` — On every platform, during a pause, a budgeted website loads only inside a window asked for from Session and is blocked again after it, with Posato's window closed or the app closed where the platform allows (the iPhone closed at the window's end); the allowance drops by the whole window, shows used up when spent, and the close notification appears.
- `AC-04` — A window opened on the test iPhone applies on a Mac VM on the same account and its allowance drops there; "Close now" on the Mac closes it on the Mac and on the iPhone after it syncs; the Mac pause page shows what is left and used up and rejects any other path form.
- `AC-05` — A website without a budget behaves exactly as before; choosing a budget for a website with an "Open briefly" rule replaces the rule, and the reverse; a 1.8 Mac with a compacted replica opens and syncs after the upgrade.

## Verification

<!-- Unattended by default (AGENTS.md): macOS in a Tart VM with --vm, never on the host Mac; iOS on the test iPhone. -->

- One real-time run per target with a 5-minute window, fresh loads blocked before, open inside, blocked after, Posato's window closed (Mac), Posato closed at the close (iPhone), or the app's process terminated (Linux, Windows): Mac `--vm primary`; the test iPhone, always addressed by its `--udid`; Android on Posato's own emulator or the test phone; Linux and Windows Tart guests after `PLATFORM-007` merges.
- Cross-device on the test iPhone and the Mac VM on the test Apple Account: shared allowance, a window opened on one, "Close now" on the Mac.
- Midnight renewal once on a Mac VM with the guest clock moved; admission and dates by tests with an injected clock; no wall-clock waits.
- A 1.8.0 Mac in the workspace shows "Sync needs attention" and keeps the website blocked; a 1.8.0 Mac with a compacted replica, produced by a 1.8.0 seams package with `POSATO_VERIFICATION_COMPACTION=1`, upgrades and syncs.

## Proposed phases

1. **Decisions** (this PR): brief, product rules, `DESIGN.md`, ADR amendments, `PRIVACY.md` and threat model; security review; maintainer acceptance.
2. **Model and UI**: kinds 23-25 with vectors, checkpoint and base rules, the menu with icons, Session section, notification, texts, export and import, Android enforcement, tooling; the budget menu stays behind a build gate until phase 5.
3. **Mac**: helper windows, tunnels, pause page.
4. **iPhone**: extension table and transitions.
5. **Linux and Windows** after `PLATFORM-007`; the gate is removed.

## Decisions or blockers

- `agent-delegated` (2026-12-12), awaiting the maintainer: with two running parts that budget one website differently, the smallest applies.
- Open for the maintainer: one counter per website across sets rather than per set; "Close now" synchronized (kind 25); the close notification only on the opening device, without the website's name on the lock screen, like today's pause notices; ending Linux connections at the close by holding the addresses answered for an open window in memory only; the build gate across phases.
- Blocker for phase 5: `PLATFORM-007` (PR #286) must merge.
