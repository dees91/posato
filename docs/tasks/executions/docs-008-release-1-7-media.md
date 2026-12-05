# Execution: `DOCS-008`

- **Brief:** [Prepare the public packaging for Posato 1.7](../specifications/docs-008-release-1-7-media.md)
- **Status:** `done`
- **Review tier:** `standard`
- **Implementer:** Claude
- **Reviewer:** independent agent (completed-change review), independent
  agent (copy review)
- **Branch:** `docs-008-release-1-7-media`
- **Updated:** 2026-12-05

## Plan

1. Copy without devices: the limits page, the README, the site, the
   `PRIVACY.md` translations, the App Store and Google Play text, the update
   feed notes, and the GitHub release notes, in every shipped language.
2. Media: History with recorded days on the Mac in a Tart VM and on
   Posato's Android emulator, the days made by moving each guest's clock
   past them with the app relaunched, and two pauses ended early for rings;
   a new still pairing the two.
3. Independent completed-change review with back-translation, an
   independent copy review of the English public text, `quality`, the site
   build, and `npm run media`.

## Decisions

All `agent-delegated` (2026-12-05), taken under the maintainer's overnight
delegation of release 1.7:

- The pull request goes to `babysit-pr` and merges when reviewed, before
  `RELEASE-011`, as the owner chose for 1.5 and 1.6; `releasing.md` step 1
  says the packaging row merges at publication, so the maintainer can hold
  it with `babysit-pr pause`. `PRIVACY.md` and its translations take
  6 December 2026 as their effective date, the expected merge date, because
  `HISTORY-002` already changed the English policy without a new date.
- The history still pairs the Mac with Android, as `StepBreak` did: the
  driver cannot move the test iPhone's clock, so an iPhone History with
  recorded days would need weeks of real time.
- Google Play release notes live beside each listing as
  `docs/store/<locale>/play/whats-new-1.7.0.txt`, the one place
  `verifyEnglishText` allows translated text; `RELEASE-011` copies them as
  `<locale>.txt` into the directory it passes to `play upload --notes-dir`.
- Only the history is a new step; the fixes appear in What's New, the
  release notes, and the update feed notes for the readers who meet them,
  and change no limit.

## Result

- **History** on the limits page (English and the five translated limits
  pages) and the 1.7 availability in `limits-and-platforms.md`, a History step with Mac and Android
  screenshots and a privacy line in the README and on `posato.app` in six
  languages, the history text in the five `PRIVACY.md` translations, and
  the 1.7 file names in every install section.
- **Store text**: the App Store description gains History in Schedules in
  every language; to keep every translation within the 4,000 characters it
  drops the sentence on reconsidering a habit and the language list, which
  the App Store shows anyway (`agent-delegated`). The Google Play
  description gains a History section. What's New for the iPhone names
  History and the **Take a break** fix (#236); the Play release notes name
  History and the About version.
- **Notes**: the update feed notes for the Mac and the GitHub release notes
  below, with the fixes of `SESSION-012`, `SESSION-011`, `SCHEDULE-008`,
  `MACOS-032` (#235), and `ANDROID-004`.
- **Media**: new captures `mac-history` and `android-history` and the new
  still `step-history.png`; the hero, walkthrough, social preview, and
  other stills are unchanged.

## Review

- Independent copy review of the English public text, 2026-12-05: no
  Critical. Required fixed: the privacy line said the history never leaves
  the device, but it can go into device backups; it now says each device
  keeps it to itself and never syncs or exports it. Recommended fixed: the
  fix wording (folder sync, "even when your browsers keep many
  connections"), the limits bullet's first sentence and the **Ran as
  planned** label, the release notes' opening and availability lines.
  Optional folded: "quietly" dropped from the store sentence.
- Independent completed-change review, 2026-12-05: no Critical. Required
  fixed: "ce iPhone" in the French What's New. Recommended fixed: What's
  New 1.7.0 sections in the six listings, which also name the Play release
  notes; the two capture rows in the storyboard; this closeout. Optional
  folded: the availability wording, the German and French store sentence,
  the Polish tense and What's New subject, the release notes' headline.
  Declined: a blank line in a capture script (cosmetic). The effective date
  stays 6 December 2026; whoever merges later moves it in all six
  languages. Back-translation of Polish, German, French, Spanish, and
  Portuguese matched the English.

## GitHub release notes for 1.7.0

For `RELEASE-011` to paste into the release. The update feed notes, which
the release commit signs, are
[`1.7.0-appcast-notes.txt`](../../releases/1.7.0-appcast-notes.txt). If
`RELEASE-011` signs the MSI packages, name the signing identity in the
verification line and drop the SmartScreen line under Installing.

> Posato 1.7 shows a calm history of your scheduled pauses and fixes problems on every platform.
>
> Posato 1.7 for Mac, Linux, Windows, and Android is available now, on Android from Google Play or as the APK below. Posato for iPhone 1.7 arrives on the App Store once Apple has reviewed it.
>
> ## New
>
> - **History.** Below the Schedules list, **History** shows recent weeks as a quiet calendar on every platform: a filled square for a day your scheduled pauses ran as planned, a ring for a day when one was ended early, and a dot for a day without a scheduled pause. There are no counts, streaks, or scores. Each device works out and keeps its own history, never syncs or exports it, and **Clear history** deletes it. It starts when Posato 1.7 first runs on a device.
>
> ## Fixes
>
> - **Mac:** during a pause, websites that are not paused keep loading even when your browsers keep many connections open; before, some could fail with an empty response ([#235](https://github.com/dees91/posato/issues/235)).
> - **iPhone:** **Take a break** answers at once; on some iPhones it froze Posato for about 30 seconds ([#236](https://github.com/dees91/posato/issues/236)).
> - **Mac, Linux, and Windows:** a pause received through folder sync now blocks right away instead of asking you to choose **Retry**, and **End early** on a scheduled pause reliably ends a session you started yourself beside it.
> - **Linux and Windows:** when a pause ended while Posato was closed, Posato now clears it from the pausing service the next time it opens; blocking was not affected.
> - **Android:** About Posato shows the installed version instead of "Version unavailable".
>
> ## Installing
>
> - **Mac:** Posato 1.1 and later offer this update in the app, or choose **Check for Updates…** in the Posato menu. During a pause, Posato does not install the update; install it after the pause ends. From Posato 1.0, download `Posato-1.7.0.dmg` below, quit Posato, and replace the application in Applications. On an Intel Mac, download `Posato-1.7.0-intel.dmg`.
> - **Linux:** download `posato_1.7.0_arm64.deb` or `posato_1.7.0_amd64.deb` for x86-64, run `sudo apt install ./posato_1.7.0_<arch>.deb`, then open Posato.
> - **Android:** Posato from Google Play updates there. Otherwise, on the phone, download `Posato-1.7.0.apk`, open it, and install it over the old version.
> - **Windows:** download `Posato-1.7.0-x64.msi`, or `Posato-1.7.0-arm64.msi` for an Arm computer, open it, and approve the installer as an administrator. The packages are not signed yet, so Windows SmartScreen may stop the installer: choose **More info**, then **Run anyway**.
>
> Read the [limits](https://posato.app/limits/) before you rely on Posato, including what the history does and does not show.
>
> ## Requirements and verification
>
> - macOS 13 or later on Apple silicon or Intel; iOS 18 or later from the [App Store](https://apps.apple.com/app/posato/id6812237585); Ubuntu 24.04 or later; Android 13 or later from [Google Play](https://play.google.com/store/apps/details?id=app.posato.android) or the APK; Windows 11 on x64 or Arm.
> - Both DMGs are signed with Developer ID and notarized by Apple. The APK is release-signed. The MSI packages are not signed yet (or: are signed with `<identity>`). `SHA256SUMS` lists the checksums of every file below; `appcast.xml` (Apple silicon) and `appcast-intel.xml` (Intel) are the signed update feeds that Posato for Mac reads.

## Checks

| Check | Result |
| --- | --- |
| Captures (`build/verification/runs/`), 2026-12-05 | Mac VM: History read with 63 recorded days and three ended early, `20261205-233208-8fcd`, captured `20261205-233431-a2f6`; Android emulator: the same days, `20261205-233219-d01d`, captured `20261205-233357-926d` |
| `video/` `npm run media` (check, renders, `verify`) | passed; only the new still and captures changed, so the re-rendered walkthrough was not kept |
| `./gradlew quality` | passed on `42293a2d` and on the branch head after the review fixes |
| `website/` `npm run build`; phone (390 px) and wide (1440 px) renders | passed: 30 pages, no overflow at 390 px in English, German, and French, nor at 1440 px on the limits pages; no em or en dash in the built pages |
| Store text limits | App Store descriptions 3,257 to 3,957 characters; Play release notes 245 to 305 |
| Privacy scan of new tracked PNGs | example domains and sample sets only; bars cropped; the Mac capture's EXIF block removed; no other metadata |
