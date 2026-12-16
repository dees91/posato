# Execution: `QUALITY-031`

- **Brief:** [`../specifications/quality-031-guide-images.md`](../specifications/quality-031-guide-images.md)
- **Status:** `active`
- **Review tier:** `standard`
- **Implementer:** implementation agent
- **Reviewer:** pending
- **Branch:** `quality-031`
- **Updated:** 2026-12-16

## Plan

1. Capture every Android guide on the `posato-android` emulator and every iPhone guide on the test iPhone, one guide per fresh install, all six languages.
2. Capture the Linux and Windows guides, each in its own clone, destroyed before the next.
3. Show the Mac `scrollTo` fault in a clone, fix it, then capture the Mac guides and the blog screens.
4. Shrink the images without loss, look at each, commit them, and check the site build for placeholders.
5. Independent completed-change review, then the closeout.
