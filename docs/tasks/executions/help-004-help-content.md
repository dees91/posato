# Execution: `HELP-004`

- **Brief:** [`help-004-help-content.md`](../specifications/help-004-help-content.md)
- **Status:** `active`
- **Review tier:** `standard`
- **Implementer:** implementing agent, with writing agents in their own worktrees
- **Reviewer:** pending
- **Branch:** `help-004`
- **Updated:** 2026-12-15

## Plan

1. Write the English sources by topic in three parallel worktrees, each
   checking its steps, labels, and element ids against the code and the
   feature maps: getting started and pauses (with the daily-limit
   corrections and its three missing blocks); pause sets, schedules, and
   sync; installation, troubleshooting, and the platform-only topics. Then
   "What's new" for 1.9.
2. Run `guide capture` from the `QUALITY-029` branch on the test iPhone and
   the `posato-android` emulator in English, and fix every screen that fails.
3. Translate into `pl`, `de`, `fr`, `es`, and `pt`, one writer per language,
   and add `docs/help/<code>/` to `verifyEnglishText`.
4. Capture again in Polish on both targets; an independent review of the
   whole change, with a back-translation of the four languages the
   maintainer does not read.
