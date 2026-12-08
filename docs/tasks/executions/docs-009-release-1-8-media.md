# Execution: `DOCS-009`

- **Brief:** [Prepare the public packaging for Posato 1.8](../specifications/docs-009-release-1-8-media.md)
- **Status:** `done`
- **Review tier:** `standard`
- **Implementer:** Claude
- **Reviewer:** independent agent (completed-change review), independent
  agent (copy review)
- **Branch:** `docs-009-release-1-8-media`
- **Updated:** 2026-12-08

## Plan

1. Copy without devices: the limits page, the README, the site, the
   privacy policy and its translations, the App Store What's New, the
   Google Play release notes, the update feed notes, and the GitHub release
   notes, in every shipped language.
2. No media: decide from the 1.8 changes whether any still, walkthrough
   frame, or store screenshot shows a changed screen.
3. Independent completed-change review with back-translation, an
   independent copy review of the English public text, `quality`, and the
   site build.

## Decisions

All `agent-delegated` (2026-12-08), taken under the maintainer's release
mandate for 1.8. For the privacy policy and the device marker, the decision
is only to update the text; the facts come from the confirmed ADRs (see
"Provenance of the public text"):

- **Merge before the release.** The pull request goes to `babysit-pr` and
  merges when reviewed, before `RELEASE-012`; merging deploys `posato.app`
  early, which the maintainer accepted for this release. `releasing.md`
  step 6.1 still applies: if the publication date is not 9 December 2026,
  `RELEASE-012` moves the effective date in all six privacy policies in its
  own pull request.
- **Privacy policy changes.** Bounded join phase 3 (#265, ADR 0006 local
  compaction amendment) runs on every platform without a release gate:
  after a completed pass, a device can replace its stored synchronized
  changes older than 8 days with one authenticated summary, which leaves
  out the puts and websites of removed sets, the puts of removed schedules,
  and sessions and scheduled-pause facts older than its 30-day horizon
  (sessions a further 72 hours, occurrence facts a further 9 days). The
  policy said earlier entries were never erased, so `PRIVACY.md` and its
  five translations now describe the summary, with "can leave out" because
  the cut keeps the two latest sessions and runs only past 200 droppable
  rows. The iCloud zone and folders keep every change, so the iCloud and
  folder sections are unchanged. Effective date: 9 December 2026, the
  planned publication date.
- **No new media.** `DESIGN-006` adds progress, busy, and failure states,
  all transient; `SYNC-022` changes one failure message. No idle screen in
  the README and site stills, the walkthrough, or the App Store and Play
  screenshots changed, so the 1.7 media stay. The App Store About
  screenshot shows an older version, as it has since 1.4.
- **Descriptions unchanged.** The App Store and Google Play descriptions
  make no claim about sync timing or history size that 1.8 made untrue
  ("Sync can be delayed or fail to arrive" still holds), and German and
  French are within 60 characters of the App Store's 4,000. 1.8 appears in
  What's New and the Play release notes.
- **Claims.** The join claim is iCloud only and comes from paged fetches
  (#258) and local work that no longer reads the history (#260); nothing
  promises the checkpoint join, because 1.8 never writes a checkpoint. The
  one-press claim names the Mac link and the iPhone link and removal, the
  cases #256 measured in one press every time; one Mac removal of 4 took 2
  presses (cause `open`). The latency claim holds for a live receiver (an
  application in the front, or the resident desktop process), as
  `SYNC-027` defines it, and the limits page says so.
- **Provenance of the public text.** The privacy and limits wording
  restates behavior that the maintainer already confirmed: the ADR 0006
  local compaction amendment (`user-confirmed` 2026-12-08) and the
  `SYNC-027` timing (`user-confirmed` 2026-12-08, ADR 0009 and ADR 0010
  amendments). No `agent-delegated` decision of this record enters a
  product or security document; they decide wording, media, and merge
  timing only. The release mandate (`user-confirmed` 2026-12-08) asks for
  this packaging, including the privacy policy when it changes.
- **Device marker.** `SYNC-029` phase 2b (#263) stores, ungated in 1.8, the
  device's own author ids under a hash of the platform device identifier on
  Mac and iPhone. It stays on the device, but the policy already names the
  helper's hardware identifier, so it now names this hash too.
- **Action feedback** appears in What's New, the Play notes, the update
  feed notes, and the release notes. It is a quality of every screen, not a
  step, so the README and site do not describe it.

## Result

- **Limits:** the sync bullet qualifies latency (English page and the five
  translated limits pages); Availability names 1.8.
- **README and `posato.app`:** the iCloud step names the seconds-level
  pickup and quick joins on a long history, the folder step the pickup
  after the service delivers; the site's install sections name the 1.8.0
  files in six languages. The README uses `<version>` and needs no names.
- **Privacy:** the summary of older synchronized changes in `PRIVACY.md`
  and the five translations, effective 9 December 2026.
- **Store text:** `whats-new-1.8.0.txt` and `play/whats-new-1.8.0.txt` in
  every locale, and a What's New 1.8.0 section in each listing.
- **Notes:** the update feed notes
  [`1.8.0-appcast-notes.txt`](../../releases/1.8.0-appcast-notes.txt) and
  the GitHub release notes below.

## Review

- Independent copy review of the English public text, 2026-12-08: no
  Critical. Required fixed: the release notes' iPhone sentence contradicted
  itself, and the latency item dropped the folder condition; the privacy
  paragraph's "where they leave" and "the history stays" now read "add up
  to" and "including any summary". Recommended fixed: "right away", the
  summary's list, "usually" on the README and site, "Buttons now show" in
  place of "Every button", "need only one press", "if linking stops
  partway", the limits page's "otherwise", "joining a workspace with". Optional
  folded: the headline, the `.deb` labels, the placeholder note.
- Independent completed-change review with back-translation, 2026-12-08:
  no Critical. Required fixed: "sync no longer slows down as the history
  grows" also covered joins and sweeps, which still read the whole history
  in 1.8; every What's New, the Play notes, the feed notes, and the
  release notes now say a long history no longer slows saving or
  receiving changes. Required declined with reason: relabelling the
  decisions `mandate-accepted`, because no `agent-delegated` decision
  enters a product or security document (see Decisions). Recommended
  fixed: the names of deleted sets in the privacy summary, the device
  marker, the iPhone sentence, German "Schaltflächen", French "indiquent
  quand leur action est en cours", Polish "Przyciski". Optional folded:
  the Polish privacy wording. Declined: "about five weeks" (the cut differs
  for sessions and scheduled pauses, and "can leave out" already hedges)
  and holding the Google Play sentence in Availability, which the site
  does not render and DOCS-008 also wrote before approval.
  Back-translation of the site, limits, and privacy passages in all five
  languages matched the English.

## GitHub release notes for 1.8.0

For `RELEASE-012` to paste into the release. If `RELEASE-012` signs the
MSI packages, name the signing identity in the verification line and drop
the SmartScreen line under Installing; either way, remove the
"(or: ...)" placeholder in the last line. If the App Store or Google Play has
already approved 1.8 at publication, replace the second paragraph's last
sentence with the channel's availability.

> Posato 1.8 syncs faster, even with a long history, and every action now shows that it is working.
>
> Posato 1.8 for Mac, Linux, and Windows is available now, and for Android as the APK below. Posato 1.8 on the App Store and on Google Play arrives once Apple and Google have reviewed it.
>
> ## New
>
> - **Changes arrive within seconds.** A device with Posato open now checks for changes about every 10 seconds. So does a computer where Posato keeps running, such as a Mac with Posato in the menu bar. A change through iCloud usually arrives within seconds; a change through a sync folder usually arrives within seconds of the folder service delivering it. Before, a Mac with its window closed could wait up to 30 minutes, and an iPhone with Posato open did not see a change until you reopened Posato. Sync is still best effort, and a closed app or a sleeping device catches up later.
> - **A long history no longer slows everyday sync.** Saving a change and receiving one no longer take longer as the history grows, and each device keeps a compact summary of older changes instead of every one. A new device also joins an iCloud workspace with a long history much faster: in a test on an iPhone, joining a workspace with about 2,000 changes took under 30 seconds instead of more than 30 minutes.
> - **One press for a long history.** **Sync with iCloud** links a Mac or an iPhone in one press, and **Remove workspace** on an iPhone finishes in one press, even when the workspace has a long history. Before, either could take several presses. If linking stops partway, Posato now tells you to choose **Sync with iCloud** again.
> - **Every action shows progress.** On every platform, a button shows when its action is running and ignores a second press, and a failure says what went wrong and what to do next. **Sync now** reports when the sync finished or why it failed, and **Remove workspace** confirms when the workspace is removed.
>
> ## Installing
>
> - **Mac:** Posato 1.1 and later offer this update in the app, or choose **Check for Updates…** in the Posato menu. During a pause, Posato does not install the update; install it after the pause ends. From Posato 1.0, download `Posato-1.8.0.dmg` below, quit Posato, and replace the application in Applications. On an Intel Mac, download `Posato-1.8.0-intel.dmg`.
> - **Linux:** download `posato_1.8.0_arm64.deb` for arm64 or `posato_1.8.0_amd64.deb` for x86-64, run `sudo apt install ./posato_1.8.0_<arch>.deb`, then open Posato.
> - **Android:** Posato from Google Play updates there once Google has reviewed 1.8. Otherwise, on the phone, download `Posato-1.8.0.apk`, open it, and install it over the old version.
> - **Windows:** download `Posato-1.8.0-x64.msi`, or `Posato-1.8.0-arm64.msi` for an Arm computer, open it, and approve the installer as an administrator. The packages are not signed yet, so Windows SmartScreen may stop the installer: choose **More info**, then **Run anyway**.
>
> Read the [limits](https://posato.app/limits/) before you rely on Posato, including when a change reaches your other devices. The [privacy policy](https://posato.app/privacy/) now describes the summary of older changes.
>
> ## Requirements and verification
>
> - macOS 13 or later on Apple silicon or Intel; iOS 18 or later from the [App Store](https://apps.apple.com/app/posato/id6812237585); Ubuntu 24.04 or later; Android 13 or later from [Google Play](https://play.google.com/store/apps/details?id=app.posato.android) or the APK; Windows 11 on x64 or Arm.
> - Both DMGs are signed with Developer ID and notarized by Apple. The APK is release-signed. The MSI packages are not signed yet (or: are signed with `<identity>`). `SHA256SUMS` lists the checksums of every file below; `appcast.xml` (Apple silicon) and `appcast-intel.xml` (Intel) are the signed update feeds that Posato for Mac reads.

## Checks

| Check | Result |
| --- | --- |
| `./gradlew quality` | passed on `017652e3` and on the branch head after the review fixes |
| `website/` `npm run build` | passed after each correction: 30 pages, no em or en dash in the built pages; layout and media unchanged, so no renders |
| Store text limits | App Store What's New 405 to 563 characters; Play release notes 305 to 431 (limit 500) |
