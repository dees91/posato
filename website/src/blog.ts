// Blog posts: pages/_blog/<slug>.md in English and pages/<code>/_blog/<slug>.md in each
// translation. A post about a version appears once that version is released, that is once
// Version.xcconfig carries it, so a post can merge before its release.
import { compareVersions, currentRelease, platforms, renderBody, screenshot } from "./help/source";
import type { Platform } from "./i18n";

// The screens of a post are declared in docs/help/blog/blog-<slug>/<platform>.md, in the format of
// a guide's platform file, so `posato-control guide capture` takes them in every language into
// docs/help/screenshots/<code>/blog-<slug>/<platform>/<screen>.png (docs/help/README.md, "Blog").
const screenFiles = import.meta.glob<{ frontmatter: { screens?: { id: string }[] } }>(
  "../../docs/help/blog/*/*.md",
  { eager: true },
);
const declared = new Set(
  Object.entries(screenFiles).flatMap(([path, module]) => {
    const [folder, file] = path.split("/").slice(-2);
    const platform = file.replace(/\.md$/, "");
    if (!folder.startsWith("blog-")) throw new Error(`docs/help/blog/${folder}/ is not named blog-<slug>`);
    if (!platforms.includes(platform as Platform)) throw new Error(`docs/help/blog/${folder}/${file} is not a platform file`);
    return (module.frontmatter.screens ?? []).map((screen) => `${folder}/${platform}/${screen.id}`);
  }),
);

const SCREEN = /<p><img src="screen:([a-z]+)\/([^"]+)" alt="([^"]*)"\s*\/?><\/p>/g;
const screensOf = (htmlText: string) => [...htmlText.matchAll(SCREEN)].map((match) => `${match[1]}/${match[2]}`);

/**
 * A post's screen: images, `![alt](screen:<platform>/<screen-id>)` on a paragraph of their own,
 * become the screenshot in the post's language. The first is the lead image. A screenshot not
 * taken yet is left out, never shown as a placeholder.
 */
function renderScreens(htmlText: string, code: string, slug: string, path: string): string {
  let first = true;
  return htmlText.replace(SCREEN, (_, platform: string, screen: string, alt: string) => {
    const key = `blog-${slug}/${platform}/${screen}`;
    if (!declared.has(key)) throw new Error(`${path} shows screen:${platform}/${screen}, which docs/help/blog/blog-${slug}/${platform}.md does not name`);
    if (alt.trim() === "") throw new Error(`${path}: screen:${platform}/${screen} needs a description`);
    const lead = first ? " blog-lead" : "";
    first = false;
    const image = screenshot(`${code}/${key}`);
    if (!image) return "";
    const kind = platform === "iphone" || platform === "android" ? "screen-phone" : "screen-desktop";
    return `<figure class="screen ${kind}${lead}"><img src="${image.src}" width="${image.width}" height="${image.height}" alt="${alt}" loading="lazy" decoding="async" /></figure>`;
  });
}

type Post = {
  frontmatter: { title: string; description: string; version: string; date?: string | Date };
  compiledContent: () => string | Promise<string>;
};

const files = import.meta.glob<Post>("./pages/**/_blog/*.md", { eager: true });

export type BlogPost = {
  code: string;
  slug: string;
  title: string;
  description: string;
  version: string;
  date?: string;
  html: string;
  /** The post's screen: references, in order; a translation keeps those of the English post. */
  screens: string[];
};

const all: BlogPost[] = await Promise.all(
  Object.entries(files).map(async ([path, module]) => {
    const parts = path.split("/");
    const code = parts.at(-3) === "pages" ? "en" : (parts.at(-3) as string);
    const slug = (parts.at(-1) as string).replace(/\.md$/, "");
    const { title, description, version, date } = module.frontmatter;
    if (!title || !description || typeof version !== "string") {
      throw new Error(`${path} needs a title, a description, and a quoted version`);
    }
    const compiled = await module.compiledContent();
    return {
      code,
      slug,
      title,
      description,
      version,
      date: date instanceof Date ? date.toISOString().slice(0, 10) : date,
      html: renderBody(renderScreens(compiled, code, slug, path), code),
      screens: screensOf(compiled),
    };
  }),
);

for (const post of all) {
  const english = all.find((it) => it.code === "en" && it.slug === post.slug);
  if (!english) throw new Error(`The ${post.code} post ${post.slug} has no English post`);
  if (post.screens.join(" ") !== english.screens.join(" ")) {
    throw new Error(`The ${post.code} post ${post.slug} does not show the screens of the English post in the same order`);
  }
}

export const posts: BlogPost[] = all
  .filter((post) => compareVersions(post.version, currentRelease) <= 0)
  .sort((a, b) => compareVersions(b.version, a.version));

export const postsIn = (code: string) => posts.filter((post) => post.code === code);
export const languagesOf = (slug: string) => posts.filter((post) => post.slug === slug).map((post) => post.code);
