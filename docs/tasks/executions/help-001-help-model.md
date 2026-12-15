# Execution: `HELP-001`

- **Brief:** [`help-001-help-model.md`](../specifications/help-001-help-model.md)
- **Status:** `active`
- **Review tier:** `standard`
- **Implementer:** implementing agent
- **Reviewer:** pending
- **Branch:** `help-001`
- **Updated:** 2026-12-15

## Plan

1. Publish the source format first, in [`docs/help/README.md`](../../help/README.md),
   with `help.yaml` and the topic names, so that `QUALITY-029` reads the
   screens and tap markers from it while it works in parallel.
2. Check the systems of each guide in the draft lists against the code,
   the feature map, and the running applications where the list is
   uncertain.
3. Write the help product page, `docs/product/help.md`, for the
   maintainer's acceptance: the lists, the site and in-app structure, the
   "?" entry points, and the `DESIGN.md` proposals.
4. Write one FAQ entry and one guide with two platform blocks and an "Only
   on" note, and drive every screen they name on the Mac in a Tart clone
   and on the test iPhone.
5. Independent completed-change review, then closeout.
