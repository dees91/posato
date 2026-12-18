# posato.app

The public site: the product page, privacy policy, limits, support, help,
and blog. It is an Astro project built to static pages. Cloudflare Pages builds this
directory from `main` and serves a preview for each pull request.

## Commands

Use the Node version in `.node-version`.

```shell
cd website
npm ci
npm run build     # static pages into dist/
npm run preview   # serves dist/ locally
```

The hero and walkthrough videos and the poster under `public/media/` are
rendered from `video/` (see [`video/README.md`](../video/README.md)); edit
them there, never here.

## Help and blog

The help pages are built from [`docs/help`](../docs/help/README.md) by
`src/help/source.ts` and the routes under `src/pages/[...lang]/help/`; the
[help product page](../docs/product/help.md) sets which pages exist. Edit
the guides, the FAQ, and the screenshots there, never here. The build:

- shows a "Screenshot coming soon" placeholder for a screen whose image is
  not yet in `docs/help/screenshots/<code>/<guide>/<platform>/`, and the
  image once it is there;
- makes no link to a guide that does not exist yet and names it in the
  build log;
- builds a language's help only when `docs/help/<code>/` exists, links the
  other languages to the English help, and stops when a translated file is
  missing or changes a reference;
- shows a "new in" tag only while its version is the one in
  `Version.xcconfig`.

A blog post is `src/pages/_blog/<slug>.md`, with its translations in
`src/pages/<code>/_blog/`. Its front matter has `title`, `description`,
`version`, and, once published, `date`. A post appears only when
`Version.xcconfig` reaches its `version`, so a post can merge before its
release. Links in posts may use `guide:<id>` and `faq:<id>` as the help
source does, and `help:` or `help:<page>` for the help home or one of its
pages in the reader's language.

The fixed labels of help and blog are in `src/i18n.ts` for English and in
each `chrome.json`.

## Boundaries

- Pages stay script-free and cookie-free with no inline styles. The
  security headers, including the Content Security Policy, live in
  `public/_headers`; a new asset type needs a reviewed change there.
- Every claim stays within [`PRIVACY.md`](../PRIVACY.md) and the
  [limits page](../docs/product/limits-and-platforms.md), and the hero shows only behavior that
  verified captures prove.

## Public copy

- Use "-" or rewrite the sentence; the built pages contain no em or en dash,
  titles included.
- Run the `clarity` skill's review on changed copy before the
  completed-change review.

## Verification

Check the built site, not the dev server, in a headless browser such as
`agent-browser`:

- widths 375 x 667, 390 x 844, and 1440 x 900, in light and dark, with
  reduced motion on and off;
- no horizontal overflow, the first screen names what Posato does, and the
  poster replaces the hero video on phones and with reduced motion;
- no console errors, CSP violations included;
- `grep -rlE '—|–' dist/` prints nothing.

On the pull-request preview, check that every page answers 200, an unknown
path 404, and the security headers are present. Keep screenshots under the
ignored `build/verification/`.

## Maintaining the home page

All six home pages use `src/layouts/Home.astro`. The hero and installation
section render the same localized badge links. Keep the introduction and
three illustrated steps short. Put optional workflows in the features slot,
system requirements in installation summaries, and package instructions
inside the matching disclosure. Keep immediate consequences visible in the
limits summary and link to the full page for platform details. Release
history belongs in the blog.
