# Execution: `DOCS-010`

- **Brief:** [Prepare the public packaging for Posato 1.9](../specifications/docs-010-release-1-9-media.md)
- **Status:** `blocked`
- **Review tier:** `standard`
- **Implementer:** Claude
- **Reviewer:** independent agent (completed-change review)
- **Branch:** `docs-010`
- **Updated:** 2026-12-17

## Plan

1. English first, checked against the merged rows' records and the 1.9
   blog post: the README, the site, the limits page, the App Store What's
   New, the Google Play release notes, the update feed notes, and the
   GitHub release notes below.
2. The five translations of the site, the limits page, the privacy policy,
   and the store notes, from the app's catalogs and the translated 1.9 blog
   posts.
3. Independent completed-change review with back-translation, `quality`,
   and the site build with renders of the new step.

## Decisions

All `agent-delegated` (2026-12-16), under the coordinator's brief for
release 1.9. They decide wording, media, and merge timing only; no
product or security document changes.

- **Merge at publication.** `releasing.md` step 1 holds the packaging pull
  request until `RELEASE-013` merges it in step 6. Merging deploys
  `posato.app` and changes the repository's front page at once, and the
  site has no version gate for the home page, the limits page, or the
  README (only blog posts wait for `Version.xcconfig`). 1.5 to 1.8 merged
  early with the maintainer's consent for each release; 1.9 has no such
  consent yet, so the pull request waits for the maintainer.
- **Checkpoint join.** Not claimed. A new device of 1.9 joins from a
  checkpoint in seconds (`SYNC-030`: 5.8 s and 6.0 s), but 1.8 already
  joined a long history quickly, so a person cannot tell the difference.
  What a person can notice is the update limit: a device on 1.7 or earlier
  that syncs with iCloud can stop receiving once a 1.9 device writes
  (design section 4.3). The limits page says so, and every What's New and
  the feed notes carry the sentence `releasing.md` step 2 requires.
- **Media.** The new daily-limit step on the README and the site shows
  the 1.9 blog's guide screenshots (`QUALITY-031`), in each page's language
  on the site.
- **Store media and descriptions (`user-confirmed`, 2026-12-17).** The
  first iPhone and iPad App Store screenshots are retaken in all six
  languages so that they show the ⋯ button of each row; the other
  screenshots stay. The App Store and Play descriptions gain one sentence on
  the daily limit. To stay within 4,000 characters, German and French drop
  their second opening sentence and the QR code sentence, French also
  rewords the brief-visit sentence and the Mac download line, and Spanish
  and Portuguese drop the news example.
- **Rule panels (`user-confirmed`, 2026-12-17).** The App Store What's New
  says that the **Open briefly** and **Daily limit** panels slide up from
  the bottom of the screen, instead of "sheet" and its translations
  ("Blatt", "feuille", "hoja", "arkusz", "painel").
- **Privacy.** `SYNC-028` left the translated privacy pages to this row;
  they gain its three changes. The effective date stays for `RELEASE-013`
  (`releasing.md` step 6.1), because the English policy changed after 9
  December 2026 too.
- **What appears where.** The row menu button and the iOS rule sheet
  appear in the App Store What's New and the release notes; the README and
  site name the ⋯ menu only where they say where **Daily limit…** is. The
  Play notes leave out the iPhone notice and the sheet.

## Result

- **Limits:** Availability names the 1.9.0 files; new bullets for the
  update limit of devices on 1.7 or earlier and for the iPhone's notice.
  The five translated limits pages gain these and the two `TARGETS-015`
  bullets, 34 items each, like the English section.
- **README and `posato.app`:** a paused website covers its subdomains; the
  iPhone's notice while Posato is closed; a new step, "Give a website a
  daily limit", with the blog's guide screenshots and links to the guide
  and the blog post; a Help section; the Linux, Windows, daily-limit, and
  sync limits; the 1.9.0 file names on the site. Six languages.
- **Privacy:** the five translated privacy pages carry the `SYNC-028`
  changes.
- **Store text:** `whats-new-1.9.0.txt` and `play/whats-new-1.9.0.txt` in
  every locale, and a What's New 1.9.0 section in each listing.
- **Notes:** the update feed notes
  [`1.9.0-appcast-notes.txt`](../../releases/1.9.0-appcast-notes.txt) and
  the GitHub release notes below.

## Completed-change review

- **Verdict:** approved after corrections; no Critical.
- **Required, fixed:** the Windows limit line dropped the setups where
  subdomains stay open (Windows' own DNS over HTTPS or a local DNS proxy),
  and read as if the resolver caused the shared-address blocking; reworded
  in six languages.
- **Recommended, fixed:** scheduled pauses send no notice (site and
  README, six languages); the App Store notice line says "can" and "Apple
  device"; the Polish privacy page said Apple "sees" where English says
  "can see"; the release notes say "1.8 or earlier".
- **Optional:** the German sheet wording and the README blog link taken;
  moving "(release 1.9)" on the limits page declined, as every other
  bullet puts it there.
- Back-translation of every changed passage in five languages matched the
  English; UI terms match each catalog.

## GitHub release notes for 1.9.0

For `RELEASE-013` to paste into the release. If `RELEASE-013` signs the
MSI packages, name the signing identity in the verification line and drop
the SmartScreen line under Installing; either way, remove the
"(or: ...)" placeholder in the last line. If the App Store or Google Play
has already approved 1.9 at publication, replace the second paragraph's
last sentence with the channel's availability.

> Posato 1.9 gives a website a daily limit during a pause, pauses a website's subdomains on every system, and tells your iPhone when a pause starts on another Apple device.
>
> Posato 1.9 for Mac, Linux, and Windows is available now, and for Android as the APK below. Posato 1.9 on the App Store and on Google Play arrives once Apple and Google have reviewed it.
>
> Update Posato on all your devices. A device on Posato 1.8 or earlier stops syncing once another device sets a daily limit or opens a window. A device on 1.7 or earlier that syncs with iCloud can stop receiving changes once a device on 1.9 syncs.
>
> ## New
>
> - **A daily limit for a website.** In a pause set, choose **Daily limit…** in a website's **⋯** menu and pick 15, 30, or 45 minutes, 1 hour, or 2 hours a day. During a pause, Session lists the website under **Daily limit**, and you open it for 5, 10, or 15 minutes at a time. The whole window counts as soon as it opens, your devices share one total, and the minutes renew at midnight. On a Mac, **Close now** ends a window early. A website has either a daily limit or an **Open briefly…** rule, never both. The guide [Give a website a daily limit](https://posato.app/help/daily-limit/) shows the steps on each system.
> - **Subdomains are paused too.** A paused website now covers its `www` name and all its subdomains on the Mac, Android, Linux, and Windows, as it already did on the iPhone: pausing `example.com` also pauses `news.example.com`. On Linux and Windows, Posato's service answers the computer's name lookups during a pause. It keeps no record of the names, and if it stops, names keep resolving. The [limits](https://posato.app/limits/) list the setups where subdomains are not blocked.
> - **A notice on your iPhone.** With iCloud sync and **Pause notifications** on, your iPhone can show a notice within about a minute when a pause starts or ends early on another Apple device, even while Posato is closed. Scheduled pauses send no notice.
> - **Steadier pauses on the Mac.** Changing the websites of a running pause no longer leaves a moment in which a paused website can load.
> - **Help in the app and on posato.app.** [Posato help](https://posato.app/help/) has guides for each system and answers to common questions. The questions are also in About Posato and work offline, and after an update Posato shows once what is new. Each website row now ends in a **⋯** menu button, and on the iPhone the **Open briefly…** and **Daily limit…** panels slide up from the bottom of the screen.
>
> The [Posato 1.9 blog post](https://posato.app/blog/posato-1-9/) shows the new screens.
>
> ## Installing
>
> - **Mac:** Posato 1.1 and later offer this update in the app, or choose **Check for Updates…** in the Posato menu. During a pause, Posato does not install the update; install it after the pause ends. From Posato 1.0, download `Posato-1.9.0.dmg` below, quit Posato, and replace the application in Applications. On an Intel Mac, download `Posato-1.9.0-intel.dmg`.
> - **Linux:** download `posato_1.9.0_arm64.deb` for arm64 or `posato_1.9.0_amd64.deb` for x86-64, run `sudo apt install ./posato_1.9.0_<arch>.deb`, then open Posato.
> - **Android:** Posato from Google Play updates there once Google has reviewed 1.9. Otherwise, on the phone, download `Posato-1.9.0.apk`, open it, and install it over the old version.
> - **Windows:** download `Posato-1.9.0-x64.msi`, or `Posato-1.9.0-arm64.msi` for an Arm computer, open it, and approve the installer as an administrator. The packages are not signed yet, so Windows SmartScreen may stop the installer: choose **More info**, then **Run anyway**.
>
> Read the [limits](https://posato.app/limits/) before you rely on Posato, including how quickly a website closes again when a daily-limit window ends. The [privacy policy](https://posato.app/privacy/) now describes the daily-limit windows, the name lookups on Linux and Windows, and the iPhone's notice.
>
> ## Requirements and verification
>
> - macOS 13 or later on Apple silicon or Intel; iOS 18 or later from the [App Store](https://apps.apple.com/app/posato/id6812237585); Ubuntu 24.04 or later; Android 13 or later from [Google Play](https://play.google.com/store/apps/details?id=app.posato.android) or the APK; Windows 11 on x64 or Arm.
> - Both DMGs are signed with Developer ID and notarized by Apple. The APK is release-signed. The MSI packages are not signed yet (or: are signed with `<identity>`). `SHA256SUMS` lists the checksums of every file below; `appcast.xml` (Apple silicon) and `appcast-intel.xml` (Intel) are the signed update feeds that Posato for Mac reads.

## Checks

| Check | Result |
| --- | --- |
| `./gradlew quality` | passed before the review fixes and on the final tree |
| `website/` `npm run build` | passed: 1002 pages, no em or en dash in the built pages |
| Renders of the new step | 375 and 1440 wide (English), 390 (Polish), 1440 (German): no horizontal overflow, both images load |
| Store text limits | App Store What's New 658 to 811 characters; Play release notes 332 to 423 (limit 500); App Store descriptions 3,431 to 3,985 and Play descriptions 3,162 to 3,966 (limit 4,000) |
| `store capture --prepare` on an iPhone 17 Pro Max Simulator, build of `main` | pass: 1320 × 2868 RGB PNGs, ⋯ on each website row; only `01-paused-websites.png` committed. Runs `20261217-074404-cd33` (en), `20261217-074808-73e2` (de), `20261217-075050-a7d2` (fr), `20261217-075328-d645` (es), `20261217-075608-95d6` (pl), `20261217-080045-8bf0` (pt) |
| `store capture --prepare` on an iPad Pro 13-inch (M5) Simulator, build of `main` | pass: 2064 × 2752 RGB PNGs, ⋯ on each website row; only `01-paused-websites.png` committed. Runs `20261217-083633-9849` (en), `20261217-083923-72db` (de), `20261217-084207-8edf` (fr), `20261217-084445-9ca0` (es), `20261217-084720-4366` (pl), `20261217-084949-f26e` (pt). The first English run failed with `DRIVER_FAILED` because the new Simulator did not yet know the XCTest runner; the rerun passed |

## Blockers

- **Publication timing (`open`, maintainer).** Merging publishes the
  README, the site's home and limits pages, and the translated privacy
  pages at once, and the blog link 404s until `Version.xcconfig` reaches
  1.9. The pull request waits for the maintainer: merge it in
  `RELEASE-013` step 6 as `releasing.md` says, or accept an early merge as
  for 1.5 to 1.8. Clears when the maintainer decides.
