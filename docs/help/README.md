# Help source

This directory is the one source of Posato's help. `HELP-002` builds the
help pages of `posato.app` from it, `HELP-003` bundles the FAQ and the
"What's new" entries into the applications, and `QUALITY-029` reads the
screens and tap markers from it to take the guide screenshots. No text is
copied anywhere else. The structure of the pages and screens built from it
is in the [help product page](../product/help.md).

This page defines the format (`HELP-001`). A change to a key, a path, or a
syntax below changes the interface of three rows at once, so it is agreed
with the owners of `HELP-002`, `HELP-003`, and `QUALITY-029` first.

## Layout

```text
docs/help/
  README.md                       this format
  help.yaml                       topic order, platform order, the Popular list
  en/                             English, the source language
    topics.yaml                   topic names and descriptions
    faq/<faq-id>.md               one FAQ entry
    guides/<guide-id>/index.md    a guide's shared text
    guides/<guide-id>/<platform>.md   one block per system the guide covers
    whats-new/<version>.md        the "What's new" entries of one version
  <code>/                         a translation, same paths as en/
  blog/blog-<slug>/<platform>.md  the screens of one blog post
  screenshots/<code>/<guide-id>/<platform>/<screen-id>.png
  screenshots/<code>/blog-<slug>/<platform>/<screen-id>.png
```

`<code>` is the language code of a language in `PosatoLocales.SHIPPED`
(`pl`, `de`, `fr`, `es`, `pt`). Directory names, file names, identifiers,
and keys are English in every language. An identifier is lower-case words
joined by hyphens (`daily-limit`), unique within its kind, and never
changes once published, because it is part of a URL.

The platform identifiers are fixed, and the same words name the URL
segment, the file, and the `only` notes:

| Platform | Identifier | `posato-control` target |
| --- | --- | --- |
| iPhone (and iPad) | `iphone` | `-t device` on the test iPhone |
| Mac | `mac` | `-t desktop --vm primary` |
| Android | `android` | `-t android` on Posato's own emulator |
| Linux | `linux` | `-t linux` |
| Windows | `windows` | `-t windows` |

## `help.yaml`

Language-neutral structure, read by every builder:

```yaml
topics: [getting-started, pauses, pause-sets-and-limits, schedules, sync, installation-and-permissions, troubleshooting]
platforms: [iphone, mac, android, linux, windows]
popular: [daily-limit, first-pause, sync-iphone-and-mac, schedule-a-pause]
```

- `topics` is the order of the categories on `/help/` and of the groups in
  every FAQ. The FAQ is the eighth category on `/help/` and has no topic of
  its own.
- `platforms` is the order of the "Your system" tiles and of every platform
  strip.
- `popular` is the hand-picked Popular list, in display order: one or two
  guides of the release, then three fixed ones. The release that changes it
  edits this list.

## `topics.yaml`

One entry per topic, in any order; `help.yaml` sets the order.

```yaml
- id: pauses
  name: Pauses
  description: Start a pause, end it early, and let a website open for a while.
```

A translation has the same `id` values with its own `name` and
`description`.

## FAQ entry: `faq/<faq-id>.md`

```markdown
---
question: Can I end a pause early?
topic: pauses
order: 1
guide: start-a-pause
---

Yes. Press **End session early** in Session and confirm it.

> [!only iphone]
> The question is a system alert with **End session**.
```

| Key | Required | Meaning |
| --- | --- | --- |
| `question` | yes | The question, as the reader would ask it. Translated. |
| `topic` | yes | A topic identifier from `help.yaml`. |
| `order` | yes | Position within its topic, from 1. |
| `guide` | no | The guide the answer links to, as "Read the guide". |

The body is the short answer: one to three sentences of Markdown, then any
platform notes. A platform note is a blockquote whose first line is
`[!only <platform>]`. The site shows every note under the label "Only on
<system>"; the application shows only the note for its own platform and
drops the others. An answer that differs on a platform says so in a note,
never inside the shared sentences.

The application renders less Markdown than the site: paragraphs, bold,
inline code, and links. A list, a heading, or italics in an answer shows
there as the plain characters, and a note needs a blank line after it, or
it takes in the next paragraph.

## Guide: `guides/<guide-id>/`

A guide is a directory. `index.md` holds what is the same on every system.
Each `<platform>.md` holds the steps on one system, and the files present
are the systems the guide covers: there is no separate list to keep in
step.

### `index.md`

```markdown
---
title: Give a website a daily limit
summary: Let a website open for a few minutes during a pause, up to a daily total.
topic: pauses
order: 3
new_in: "1.9"
related: [open-briefly, start-a-pause]
---

What the feature is and how it works, in Markdown, without steps.
```

| Key | Required | Meaning |
| --- | --- | --- |
| `title` | yes | The guide's title, a task the reader wants done. Translated. |
| `summary` | yes | One sentence for category pages, hubs, and the top of each variant. Translated. |
| `topic` | yes | A topic identifier from `help.yaml`. |
| `order` | yes | Position within its topic, from 1. |
| `new_in` | no | The version that added the guide's feature on every system it covers, as a quoted string (`"1.9"`). The "new in" tag shows only while that version is the newest release. |
| `related` | yes, at least one | Guide identifiers for the related links. "Did this help? Yes" leads to them, so every guide names at least one. |

`/help/<guide-id>/` shows the title, the body of `index.md`, and a choice
of the systems the guide covers. A guide with a single platform file is a
platform-only topic: it builds only `/help/<guide-id>/<platform>/`, and its
`topic` is `installation-and-permissions`. It has no `/help/<guide-id>/`
page, so every link to it, from a guide, a FAQ entry, `related`, `popular`,
or a "What's new" target, goes to its one variant on the site and in the
application alike.

### `<platform>.md`

```markdown
---
screens:
  - id: limit-dialog
    setup:
      - flow set --name Work --website example.com --website example.org
    reach:
      - { action: tap, query: { id: nav_pause_sets } }
      - { action: tap, query: { id: pause_set_row, near: { text: Work } } }
      - { action: swipeLeft, query: { textContains: example.com, role: button, near: { text: example.com, role: text } } }
      - { action: tap, query: { id: targets_daily_limit } }
      - { action: waitFor, state: exists, query: { id: targets_budget_30 } }
    markers:
      - n: 1
        query: { id: targets_budget_30 }
      - n: 2
        query: { id: action_save_short }
---

1. Open **Pause sets** and the set that holds the website.
2. Swipe left on the website and tap **Daily limit…**.
3. Choose a limit {1} and tap **Save** {2}.

   ![The Daily limit choices for example.com](screen:limit-dialog)

> [!only iphone]
> The notice at the end of a window does not say how many minutes are left.
```

Front matter, never translated:

| Key | Required | Meaning |
| --- | --- | --- |
| `new_in` | no | The version that brought the feature to this system, when it differs from the guide's, such as an iPhone notice added later than the Mac's. |
| `screens` | yes, may be empty | The screenshots of this variant, in the order the steps show them. |
| `screens[].id` | yes | The screen's name, unique within the file, and its image file name. |
| `screens[].setup` | no | `posato-control` commands, in order, that create the data the screen needs, written as they follow `$PC` and without the target flags (`-t`, `--vm`, `--udid`), which the platform adds. They run in English, before the application's language is set, because flows press controls by their English names. |
| `screens[].reach` | yes | Scenario steps (the `steps` of a `posato-control` scenario file, version 1) that go from the screen the application opens on to this screen and wait for it. They run in the screenshot's language, so each `query` follows the marker rule below. |
| `screens[].gap` | no | Why the screen cannot be taken yet: a missing command or step, or an element without an `id`. `reach` then holds the steps that do work and the text says what follows them. `QUALITY-029` closes each gap before it takes that screenshot. |
| `screens[].markers` | no | The numbered tap markers drawn on the screenshot. |
| `markers[].n` | yes | The marker's number, from 1 within the file, in the order the steps cite them. |
| `markers[].query` | yes | The element the marker points at, as a `posato-control` scenario query (`id`, `text`, `textContains`, `role`, `near`). |
| `markers[].action` | no | `tap` (the default) or `swipeLeft`, for the marker's shape. |

A marker names an element, never a position, so the same marker lands on
the right place in every language and window size. No `query` in `reach`
or `markers` holds translated copy: it uses an element `id` (the
destinations are `session_title`, `nav_pause_sets`, `nav_schedules`, and
`about_title`), or synthetic data that is the same in every language, such
as a website or set name. An element with neither is a gap.

`setup` starts from a set-up application on an otherwise empty device:
`launch --fresh` and `first-install-skip.json`, or `flow onboard
--skip-access`, as the [feature map](../../.agents/skills/verify-posato/features/README.md)
describes per target, with what that map requires of the target (on the
iPhone, Screen Time allowed for an app or daily-limit screen). Synthetic
data follows the feature map: `example.com` and `example.org` for
websites, `Work` for a set. Between `setup` and `reach` the application is
launched again in the screenshot's language. `reach` starts with a tap on
its destination, so it does not depend on where the application opens.

The body is the steps, a Markdown ordered list. Within it:

- `{n}` cites marker `n` of this file. The site draws it as the same
  numbered badge as on the screenshot.
- `![<description>](screen:<screen-id>)` places a screenshot. The
  description is translated; it is the image's alternative text.
- `> [!only <platform>]` is the "Only on <system>" note, and `<platform>`
  is this file's own platform. It explains what this system does
  differently from the others; a step that exists only here is still
  written as a step.
- Control names are written in bold exactly as the English interface shows
  them, and a translation uses its own catalog's words.

## Links inside text

| Link | Goes to |
| --- | --- |
| `[text](guide:<guide-id>)` | The guide. On the site, the variant for the page's own platform when it has one, else `/help/<guide-id>/`; in the application, `/help/<guide-id>/<its platform>/`, or `/help/<guide-id>/` when the guide does not cover its platform. A platform-only guide always resolves to its one variant, `/help/<guide-id>/<platform>/`. |
| `[text](guide:<guide-id>/<platform>)` | That variant. |
| `[text](faq:<faq-id>)` | The FAQ entry. |
| `[text](https://...)` | An outside page, kept as written. |

The builders write each link in the reader's language (`/pl/help/...`),
and a link from the application carries no identifier, query, or device
data.

## "What's new": `whats-new/<version>.md`

```yaml
---
version: "1.9"
features:
  - id: daily-limit
    title: Daily limits for websites
    text: Let a website open for a few minutes during a pause, up to a total each day.
    platforms: [iphone, mac, android, linux, windows]
    target: { guide: daily-limit }
---
```

Two or three features, in display order. `title` and `text` are
translated; `id`, `platforms`, and `target` are not, and a translation
matches its features to the English ones by `id`. `target` is either
`{ guide: <guide-id> }` or `{ screen: <screen> }`, where `<screen>` is one
of `session`, `pause-sets`, `schedules`, or `about`. `HELP-003` may add
screens and lists them here. The application shows only the features
whose `platforms` include its own. `version` is the file name as a quoted
string, since YAML reads an unquoted `1.10` as the number 1.1. The
application's builder stops on a version that differs from the file name,
a guide that does not exist, or another screen.

## Blog screenshots: `blog/blog-<slug>/<platform>.md`

A post on the site's blog (`website/src/pages/_blog/<slug>.md` and its
translations) shows screenshots taken the same way as a guide's. Its
screens are declared in `docs/help/blog/blog-<slug>/`, one file per
platform that has screens, with the front matter of a guide's
`<platform>.md` (`screens` with `setup`, `reach`, optional `markers`, and
`gap`) and no body. `posato-control guide capture --guide
docs/help/blog/blog-<slug>` takes them like a guide's, and with `--out
docs/help/screenshots` they land in
`screenshots/<code>/blog-<slug>/<platform>/<screen-id>.png`.

The post places each image on a paragraph of its own as
`![<description>](screen:<platform>/<screen-id>)`. The description is the
image's alternative text and is required. The first image of a post opens
it, so it goes right after the first paragraph. A translation keeps the
English post's images in the same order with its own descriptions. An
image that has not been taken in the post's language yet is left out of
the page; the blog never shows a placeholder.

## Fixed text

The labels that are the same on every page, such as "Only on <system>",
"Your system", "Popular", "FAQ", "Did this help?", "Read the guide", and
the names of the systems, are not in this directory. Each builder keeps
them in its own catalog: the site's `chrome.json` per language
(`HELP-002`) and the application's string catalogs (`HELP-003`).

## Translations

A translation file has the same path under `<code>/` as its English file.
It holds the translated fields, the identifiers that match them to the
English entries, and the translated body; every other key is read from
the English file:

| File | A translation holds |
| --- | --- |
| `topics.yaml` | every topic's `id`, unchanged, with its translated `name` and `description` |
| `faq/<faq-id>.md` | `question`, and the translated body |
| `guides/<guide-id>/index.md` | `title` and `summary`, and the translated body |
| `guides/<guide-id>/<platform>.md` | no front matter, only the translated body |
| `whats-new/<version>.md` | each feature's `id`, unchanged, with its translated `title` and `text` |

The body keeps every `{n}`, `screen:`,
`guide:`, `faq:`, and `[!only <platform>]` of the English body unchanged,
in the same order. A builder stops with an error on a missing translation
or a reference that differs, so a language is never half English. The
application's builder (`HELP-003`) is the exception: it takes the English
file where a translation has none, and names each one in the build log, so
that a language still being translated loses no question from its FAQ. The
screenshots of a language are taken with the application in that
language, under `screenshots/<code>/`, and English ones under
`screenshots/en/`.

`verifyEnglishText` accepts accented letters in `docs/help/<code>/` once
`HELP-004` adds the first translated file and that directory to its list.
