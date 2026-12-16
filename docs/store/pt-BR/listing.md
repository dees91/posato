# App Store listing — Portuguese (Brazil)

Status: draft for I18N-002. Nothing in this directory has been uploaded.
`store prepare` can write it later with `--locale pt-BR`, App Store Connect's
locale for Portuguese (Brazil). The default remains `en-US`, and this task
does not call App Store Connect.

An independent agent reviews the Portuguese wording and translates the key
screens back into English; the maintainer accepts the copy from that report
in the pull request. This directory translates the current English listing,
which is the 1.7
description and the 1.9 What's New. `DOCS-008` added the 1.7 description and
What's New on 2026-12-05 for `RELEASE-011`. `DOCS-007` added the 1.6
description and What's New on 2026-11-04 for `RELEASE-010`.

## Name

Posato

## Subtitle

Espaço para o que importa.

26 characters. The product line "Um pouco de espaço. Para o que importa." is
39 characters, over the subtitle's 30. This shorter form follows the English
decision to use "Space for what matters."

## Description

[description.txt](description.txt) is the text for
`store prepare --locale pt-BR --description`. It follows the English
description and does not name Android, because App Review guideline 2.3.10
does not allow other mobile platforms in the metadata. For 1.6 it adds
breaks, websites that open briefly, the shipped languages, and Posato on
Windows.

## Keywords

[keywords.txt](keywords.txt) holds the comma-separated keywords,
86 of App Store Connect's 100 characters, for
`store prepare --locale pt-BR --keywords`. Not uploaded yet.

## Screenshots

The set repeats the English screens from the Portuguese interface on the same
Simulators, in Dark Mode, with the synthetic websites `news.example`,
`social.example`, and `video.example` in the first set, renamed "Foco", and
one weekday schedule "Trabalho focado", as [capture.json](capture.json) sets:

- [Paused websites](screenshots/iphone-6.9/01-paused-websites.png)
- [Session duration](screenshots/iphone-6.9/02-session-duration.png)
- [Schedules](screenshots/iphone-6.9/03-schedules.png)
- [About Posato](screenshots/iphone-6.9/04-about-posato.png)

The iPad set shows the same screens in portrait:

- [Paused websites](screenshots/ipad-13/01-paused-websites.png)
- [Session duration](screenshots/ipad-13/02-session-duration.png)
- [Schedules](screenshots/ipad-13/03-schedules.png)
- [About Posato](screenshots/ipad-13/04-about-posato.png)

Capture them with the
[capture command](../en-US/listing.md#capture-recipe), which reads
[capture.json](capture.json):
`posato-control store capture -t sim --udid <udid> --locale pt-BR --out docs/store/pt-BR/screenshots/iphone-6.9 --prepare`,
and `ipad-13` on the iPad, on the iPhone 17 Pro Max and iPad Pro 13-inch (M5)
Simulators of the recipe. Nothing is uploaded.

## What's New in 1.9.0

[whats-new-1.9.0.txt](whats-new-1.9.0.txt) translates the current English
What's New. It names only what changed on iPhone and iPad.
[play/whats-new-1.9.0.txt](play/whats-new-1.9.0.txt) translates the Google
Play release notes, which `RELEASE-013` copies as `pt-BR.txt` for
`play upload --notes-dir`. `DOCS-010` added both on 2026-12-16 for
`RELEASE-013`; the 1.7 description stays.

## What's New in 1.8.0

[whats-new-1.8.0.txt](whats-new-1.8.0.txt) translates the current English
What's New. It names only what changed on iPhone and iPad.
[play/whats-new-1.8.0.txt](play/whats-new-1.8.0.txt) translates the Google
Play release notes, which `RELEASE-012` copies as `pt-BR.txt` for
`play upload --notes-dir`. `DOCS-009` added both on 2026-12-08 for
`RELEASE-012`; the 1.7 description stays.

## What's New in 1.7.0

[whats-new-1.7.0.txt](whats-new-1.7.0.txt) translates the current English
What's New. It names only what changed on iPhone and iPad.
[play/whats-new-1.7.0.txt](play/whats-new-1.7.0.txt) translates the Google
Play release notes, which `RELEASE-011` copies as `pt-BR.txt` for
`play upload --notes-dir`.

## What's New in 1.6.0

[whats-new-1.6.0.txt](whats-new-1.6.0.txt) translates the English
What's New for 1.6.0. It names only what changed on iPhone and iPad.

## What's New in 1.5.0

[whats-new-1.5.0.txt](whats-new-1.5.0.txt) translates the current English
What's New. It names only what changed on iPhone and iPad.
