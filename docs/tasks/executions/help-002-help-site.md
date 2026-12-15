# Execution: `HELP-002`

- **Brief:** [`help-002-help-site.md`](../specifications/help-002-help-site.md)
- **Status:** `active`
- **Review tier:** `standard`
- **Implementer:** implementing agent
- **Reviewer:** pending
- **Branch:** `help-002`
- **Updated:** 2026-12-15

## Plan

1. A build-time reader of `docs/help/` in `website/src/help/`: `help.yaml`
   and `topics.yaml` through `js-yaml`, the Markdown files through Astro's
   own Markdown import, the screenshots through a Vite glob, so new files
   need no change under `website/`.
2. Routes under `src/pages/[...lang]/help/` and `src/pages/[...lang]/blog/`,
   one set of files for every language, and the fixed labels in each
   `chrome.json`.
3. The 1.8 and 1.9 posts in English, then in every shipped language.
4. Build, preview, link check, screenshots, an independent completed-change
   review, and closeout.
