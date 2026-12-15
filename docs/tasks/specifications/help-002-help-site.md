# `HELP-002`: Help and a blog on posato.app

- **Review tier:** `standard`
- **Tier reason:** New public pages built from the `HELP-001` source in every shipped language, with a new build-time reader of that source; the site stays static, script-free, and cookie-free, and no synchronized model, helper, privacy boundary, or security header changes, so no named High-risk reason applies.
- **Dependencies:** `HELP-001` (merged, #293). `QUALITY-029` (#295) and `HELP-004` are still open, so the build takes whatever screenshots, guides, FAQ entries, and translations exist.
- **Integration group:** `PR-HELP-SITE`
- **Authority:** [Release roadmap](../release-roadmap.md) row `HELP-002`; [help product page](../../product/help.md); [help source format](../../help/README.md); [`DESIGN.md`](../../../DESIGN.md) "posato.app website" and "Help and what's new"; [`website/README.md`](../../../website/README.md).
- **Record:** [`../executions/help-002-help-site.md`](../executions/help-002-help-site.md)

## Outcome

`npm run build` in `website/` turns `docs/help/` into the help pages of the help product page, in English and in every shipped language whose help directory exists, and adds `/blog/` with a post for 1.8 and one for 1.9 in every shipped language.

## Boundaries

- Pages: `/help/` (topic cards and FAQ, "Your system" tiles, Popular), `/help/<topic>/`, `/help/<guide>/`, `/help/<guide>/<platform>/`, `/help/<platform>/`, `/help/faq/`, each under `/<code>/` for a translated language. The site detects no platform.
- The source is read, never copied. A screenshot missing from `docs/help/screenshots/<code>/<guide>/<platform>/` shows a labelled placeholder, and the next build shows the file once `QUALITY-029` adds it.
- A link to a guide that does not exist yet becomes plain text, and the build names it. A language without `docs/help/<code>/` gets no help pages yet, and its pages link to the English help. A translated file that misses or changes a reference stops the build, as the format requires.
- No scripts, cookies, inline styles, or new asset types: `public/_headers` stays as it is. "Did this help?" counts nothing.
- Fixed labels go in each language's `chrome.json`. The blog posts describe only behaviour that the README, the limits page, `PRIVACY.md`, the 1.8 and 1.9 roadmap sections, or merged pull requests verify, and name no other product.
- Non-goals: help content (`HELP-004`), screenshots (`QUALITY-029`), the in-app FAQ (`HELP-003`), video, search.

## Acceptance

- `AC-01` Every page type of the help product page builds from the current source, with the platform strip, topic sidebar, steps, tap-marker badges, "Only on <system>" notes, related links, and "Did this help?".
- `AC-02` Adding a guide, a platform file, a FAQ entry, a translation, or a screenshot to `docs/help/` changes the built site with no edit under `website/`.
- `AC-03` `/blog/` and both posts exist in English and every shipped language, and their guide links resolve.
- `AC-04` Every internal link of the built site resolves, the built pages hold no script, inline style, em dash, or en dash, and `_headers` is unchanged.

## Verification

- `npm ci && npm run build`, then `npm run preview`: fetch every built page, check its internal links, and take headless-browser screenshots at 375 and 1440 pixels in light and dark.
- A build with a temporary screenshot, guide, and translation in `docs/help/` shows that each is picked up, then the files are removed.
- No application code changes, so no `posato-control` run.

## Decisions or blockers

- None.
