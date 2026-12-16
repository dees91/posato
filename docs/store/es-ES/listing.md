# App Store listing — Spanish (Spain)

Status: draft for I18N-002. Nothing in this directory has been uploaded.
`store prepare` can write it later with `--locale es-ES`, App Store Connect's
code for Spanish (Spain). The default remains `en-US`, and this task does not
call App Store Connect. `DOCS-007` added the 1.6 description and What's New
on 2026-11-04 for `RELEASE-010`; nothing was uploaded.

An independent agent reviews the Spanish wording and translates the key
screens back into English; the maintainer accepts the copy from that report
in the pull request. This directory translates the current English listing,
which is the 1.7
description and the 1.9 What's New. `DOCS-008` added the 1.7 description and
What's New on 2026-12-05 for `RELEASE-011`.

## Name

Posato

## Subtitle

Espacio para lo que importa.

28 characters. The product line "Un poco de espacio. Para lo que importa." is
40 characters, over the subtitle's 30. This shorter form follows the English
decision to use "Space for what matters."

## Description

[description.txt](description.txt) is the text for
`store prepare --locale es-ES --description`. It follows the English
description, including the 1.6 breaks, websites that open briefly, the
shipped languages, and Posato on Windows, and does not name Android, because App Review guideline 2.3.10
does not allow other mobile platforms in the metadata.

## Keywords

[keywords.txt](keywords.txt) holds the comma-separated keywords,
95 of App Store Connect's 100 characters, for
`store prepare --locale es-ES --keywords`. Not uploaded yet.

## Screenshots

The set repeats the English screens from the Spanish interface on the same
Simulators, in Dark Mode, with the synthetic websites `news.example`,
`social.example`, and `video.example` in the first set, renamed
"Concentración", and one weekday schedule "Trabajo profundo":

- [Paused websites](screenshots/iphone-6.9/01-paused-websites.png)
- [Session duration](screenshots/iphone-6.9/02-session-duration.png)
- [Schedules](screenshots/iphone-6.9/03-schedules.png)
- [About Posato](screenshots/iphone-6.9/04-about-posato.png)

The iPad set shows the same screens in portrait:

- [Paused websites](screenshots/ipad-13/01-paused-websites.png)
- [Session duration](screenshots/ipad-13/02-session-duration.png)
- [Schedules](screenshots/ipad-13/03-schedules.png)
- [About Posato](screenshots/ipad-13/04-about-posato.png)

Capture them with the [capture command](../en-US/listing.md#capture-recipe),
which reads [capture.json](capture.json):
`posato-control store capture -t sim --udid <udid> --locale es-ES --out docs/store/es-ES/screenshots/iphone-6.9 --prepare`,
and `ipad-13` on the iPad. The iPhone is the iPhone
17 Pro Max Simulator with iOS 26.5 (1320 × 2868), the iPad the iPad Pro
13-inch (M5) Simulator with iOS 27.0 (2064 × 2752); both are RGB PNGs
without an alpha channel. Nothing is uploaded.

## What's New in 1.9.0

[whats-new-1.9.0.txt](whats-new-1.9.0.txt) translates the current English
What's New. It names only what changed on iPhone and iPad.
[play/whats-new-1.9.0.txt](play/whats-new-1.9.0.txt) translates the Google
Play release notes, which `RELEASE-013` copies as `es-ES.txt` for
`play upload --notes-dir`. `DOCS-010` added both on 2026-12-16 for
`RELEASE-013`; the 1.7 description stays.

## What's New in 1.8.0

[whats-new-1.8.0.txt](whats-new-1.8.0.txt) translates the current English
What's New. It names only what changed on iPhone and iPad.
[play/whats-new-1.8.0.txt](play/whats-new-1.8.0.txt) translates the Google
Play release notes, which `RELEASE-012` copies as `es-ES.txt` for
`play upload --notes-dir`. `DOCS-009` added both on 2026-12-08 for
`RELEASE-012`; the 1.7 description stays.

## What's New in 1.7.0

[whats-new-1.7.0.txt](whats-new-1.7.0.txt) translates the current English
What's New. It names only what changed on iPhone and iPad.
[play/whats-new-1.7.0.txt](play/whats-new-1.7.0.txt) translates the Google
Play release notes, which `RELEASE-011` copies as `es-ES.txt` for
`play upload --notes-dir`.

## What's New in 1.6.0

[whats-new-1.6.0.txt](whats-new-1.6.0.txt) translated the 1.6 English
What's New for `store prepare --locale es-ES --whats-new`. It names only what
changed on iPhone and iPad.

## What's New in 1.5.0

[whats-new-1.5.0.txt](whats-new-1.5.0.txt) translates the 1.5 English
What's New. It names only what changed on iPhone and iPad.
