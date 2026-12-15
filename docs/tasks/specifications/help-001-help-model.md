# `HELP-001`: One source for help, and the structure of help on the site and in the application

- **Review tier:** `standard`
- **Tier reason:** The row defines a content format, lists, and an information architecture that `HELP-002`, `HELP-003`, `HELP-004`, and `QUALITY-029` consume, so a wrong choice is costly to undo across four rows; it touches no synchronized model, helper, authorization, or privacy boundary, and writes no product code, so no named High-risk reason applies.
- **Dependencies:** None. Feeds `QUALITY-029` (the screenshot list), `HELP-002` (site structure and source), `HELP-003` (in-app FAQ, "What's new", "?" entry points), and `HELP-004` (the content of the lists).
- **Integration group:** `PR-HELP-MODEL`
- **Authority:** [Release roadmap](../release-roadmap.md) row `HELP-001`, revision 65; the topic-first information architecture the maintainer accepted after a clickable mock-up kept outside the repository (`user-confirmed` 2026-12-15); [`DESIGN.md`](../../DESIGN.md) "posato.app website" and "About Posato and licenses"; [`website/README.md`](../../website/README.md); [localization](../../development/localization.md).
- **Record:** [`../executions/help-001-help-model.md`](../executions/help-001-help-model.md), created when the work starts after this brief.

## Outcome

A help product page (proposed as `docs/product/help.md`) that the maintainer accepts, and a source layout in the repository with one example FAQ entry and one example guide, from which `HELP-002` builds `/help` and `HELP-003` builds the in-app FAQ without a second copy of any text.

## Boundaries

- **One source format.** A guide is written once: shared text (what the feature is, how it works) plus one block per platform with its steps, the screens it shows, and the numbered tap markers on each screen. A FAQ entry is a question, a short answer, an optional guide link, and optional per-platform notes. "What's new" entries are per version: 2-3 features, each with the platforms it applies to and a target (a screen in the application or a guide). Translations sit in directories named by the language code of `PosatoLocales.SHIPPED`, so `verifyEnglishText` can accept them; extending that check lands with the first translated file (`HELP-004`). Paths and guide identifiers stay English in every language.
- **Screens and tap markers.** Each platform block names its screens as states `posato-control` can reach and its markers by the element they point at, not by coordinates, so `QUALITY-029` draws them in every language. This list is the interface `QUALITY-029` reads.
- **Site structure (accepted).** Topic-first. `/help/` has the topic categories in this order: Getting started; Pauses; Pause sets and limits; Schedules; Sync; Installation and permissions; Troubleshooting; FAQ. Below them a "Your system" row of five platform tiles (iPhone, Mac, Android, Linux, Windows) and a short "Popular" list; no search, because the site is script-free. A category page lists its guides, each with how many systems it covers and a "new in <version>" tag where it applies. A shared guide builds `/help/<guide>/`, platform-neutral, which explains the feature and asks the reader to choose a system, and `/help/<guide>/<platform>/` for each system it covers. A variant has a platform strip of plain links to the same guide on the other systems, a sidebar of topics, steps with screenshots and numbered tap markers, an "Only on <system>" note where a system differs, related links, and "Did this help? Yes / No, contact us" as plain links. Topics for one system only live in "Installation and permissions" with a single variant. `/help/<platform>/` lists that system's own topics first, then every shared guide linked to its variant for that system, in the home page's topic order. The FAQ is one shared list grouped by topic, short answers that link to guides, with platform notes where an answer differs. Every shipped language has the same structure under its prefix (`/pl/help/...`). Script-free and cookie-free; no video in 1.9.
- **In the application (proposal for `HELP-003`).** The FAQ is the same content bundled offline, reached from About Posato, grouped by the same topics, showing only its own platform's notes. Guides are web-only: a "?" entry point and a FAQ guide link open `/help/<guide>/<its platform>/` in the application's language, with no identifier, query, or device data in the link. The "What's new" sheet's state stays on the device.
- **Non-goals.** No site page, application screen, parser, or screenshot command (those are `HELP-002`, `HELP-003`, `QUALITY-029`); no translated copy beyond the examples (`HELP-004`); the blog belongs to `HELP-002`; no analytics or counting behind "Did this help?".

## FAQ questions (draft list, grouped by topic)

- **Getting started:** What does Posato do, and what does it not do? Which devices does it run on? Is it free, and does it need an account? What does Posato know about me?
- **Pauses:** Can I end a pause early? Why did a website open during a pause? What happens to apps that are open when a pause starts? What is a daily limit, and when does it renew? How is "Open briefly" different from a daily limit?
- **Pause sets and limits:** What is a pause set? Does a paused website cover its subdomains? Why are apps chosen on each device separately? Can I move my sets to another device without sync?
- **Schedules:** Does a schedule start when Posato is closed? What is a break, and how many can I take? Why does the history show blank days?
- **Sync:** iCloud or a folder: which should I choose? How fast does a pause reach my other devices? What if I lose the workspace key? How do I stop syncing with one device?
- **Installation and permissions:** Why does Posato need these permissions? How do I update Posato? How do I remove Posato completely?
- **Troubleshooting:** A website still opens during a pause. My other device did not start the pause. "Sync needs attention" appears. Restrictions need attention on my Mac.

## Guides (draft list; platforms: iPhone I, Mac M, Android A, Linux L, Windows W)

| Topic | Guide | Systems |
| --- | --- | --- |
| Getting started | Set up Posato after installing; Start your first pause | I M A L W |
| Pauses | Start a pause and end it early; Open a website briefly during a pause; Give a website a daily limit (new in 1.9); Notices when a pause starts or ends (the iPhone notice of a pause from another device new in 1.9) | I M A L W |
| Pauses | Keep Posato running with its window closed and open it at login | M L W |
| Pause sets and limits | Create and use pause sets; Add websites, with subdomains (new in 1.9); Choose apps to pause on this device; Export and import pause sets | I M A L W |
| Schedules | Schedule pauses; Take a break in a scheduled pause; Read the history of scheduled pauses | I M A L W |
| Sync | Sync through a folder; Add a device with a pairing code; Remove a workspace | I M A L W |
| Sync | Sync through iCloud | I M |
| Installation and permissions | Install Posato; Update Posato; Remove Posato | I M A L W |
| Troubleshooting | A website still opens during a pause; A pause did not reach another device; Sync needs attention | I M A L W |

Platform-only topics (one variant each, in "Installation and permissions"): iPhone, Screen Time consent and choosing apps; Mac, background helper approval and the one-time setup, the Automation permission for the pause page, and the Intel download; Linux, the system service and the status icon where the desktop shows none; Windows, the installer warning and Smart App Control; Android, the VPN consent, usage access, display over other apps and exact alarms, and installing without the store. Each system's coverage is confirmed against the running application before the list is accepted.

## `DESIGN.md` check

`DESIGN.md` describes the site as a product page, limits, privacy, support, and a not-found page, and has no help, blog, FAQ screen, "What's new" sheet, "?" entry point, or help icon in `PosatoIcons`. The row proposes additions, each needing maintainer acceptance before `HELP-002` or `HELP-003` builds it: the help pages in the site's existing tokens and 820-pixel column (sidebar placement within that column, platform strip, "Only on <system>" note, tap-marker style); the FAQ screen under About Posato; the "What's new" sheet; and the "?" icon and its placement.

## Acceptance

- `AC-01` — The help product page states the format, the FAQ list, the guide list with systems per guide, the platform-only topics, the "Popular" list, the site and in-app structure above, and the "?" entry points, and the maintainer accepts it.
- `AC-02` — The example FAQ entry and the example guide (with at least two platform blocks and one "Only on <system>" difference) follow the format, and a reader of `HELP-002` or `HELP-003` can map every page and screen above to a field of the source without asking.
- `AC-03` — Every screen named in the example guide is reachable by an existing `posato-control` flow or is listed as a gap for `QUALITY-029`.
- `AC-04` — The `DESIGN.md` proposals are recorded as proposals; nothing enters `DESIGN.md` without the maintainer's acceptance, and no page or text names another product.

## Verification

<!-- Unattended by default (AGENTS.md): macOS in a Tart VM with --vm, never on the host Mac; iOS on the test iPhone. -->

- No product code changes, so no application run is required. The documentation checks (`verifyEnglishText`, `verifyWikiLog`, `verifyRoadmapRevision`, `verifyMandateProvenance`) pass.
- Platform coverage of each guide is checked against the applications through existing `posato-control` screenshots or accessibility snapshots where the lists are uncertain, with the run directory cited in the record.

## Decisions or blockers

- Decided by the maintainer (`user-confirmed`, 2026-12-15): "Did this help? Yes" leads to the guide's related links and counts nothing. The "Popular" list is chosen by hand at each release: one or two guides for what the release adds (for 1.9, Give a website a daily limit) and three fixed ones (Start your first pause, Sync an iPhone and a Mac, Plan a pause with a schedule).
