// Reads the help source in docs/help (format: docs/help/README.md) at build time. Nothing is
// copied: a new guide, platform file, FAQ entry, translation, or screenshot under docs/help
// changes the next build without an edit here.
import yaml from "js-yaml";
import type { ImageMetadata } from "astro";
import { getImage } from "astro:assets";
import helpYaml from "../../../docs/help/help.yaml?raw";
import versionConfig from "../../../Version.xcconfig?raw";
import { fill, language, languages, prefix, type Platform } from "../i18n";

type Markdown = {
  frontmatter: Record<string, unknown>;
  compiledContent: () => string | Promise<string>;
  rawContent: () => string;
};

const topicFiles = import.meta.glob<string>("../../../docs/help/*/topics.yaml", {
  eager: true,
  query: "?raw",
  import: "default",
});
const markdownFiles = import.meta.glob<Markdown>(
  ["../../../docs/help/*/faq/*.md", "../../../docs/help/*/guides/*/*.md"],
  { eager: true },
);
const screenshotFiles = import.meta.glob<{ default: ImageMetadata }>("../../../docs/help/screenshots/*/*/*/*.png", {
  eager: true,
});

const KNOWN_PLATFORMS: Platform[] = ["iphone", "mac", "android", "linux", "windows"];
const PLATFORM_ONLY_TOPIC = "installation-and-permissions";

function fail(message: string): never {
  throw new Error(`docs/help: ${message}`);
}

function relative(key: string): string {
  return key.slice(key.indexOf("docs/help/") + "docs/help/".length);
}

const structure = yaml.load(helpYaml) as { topics: string[]; platforms: Platform[]; popular: string[] };
for (const platform of structure.platforms) {
  if (!KNOWN_PLATFORMS.includes(platform)) fail(`help.yaml names an unknown platform ${platform}`);
}
export const topicOrder: string[] = structure.topics;
export const platforms: Platform[] = structure.platforms;

// The newest release, from the version every application is built with ("1.8.0" -> "1.8"). A
// "new in" tag shows only while its version is this one.
const marketingVersion = /MARKETING_VERSION\s*=\s*(\d+)\.(\d+)/.exec(versionConfig) ?? fail("no MARKETING_VERSION");
export const currentRelease = `${marketingVersion[1]}.${marketingVersion[2]}`;

export function compareVersions(a: string, b: string): number {
  const left = a.split(".").map(Number);
  const right = b.split(".").map(Number);
  for (let index = 0; index < Math.max(left.length, right.length); index++) {
    const difference = (left[index] ?? 0) - (right[index] ?? 0);
    if (difference !== 0) return difference;
  }
  return 0;
}

// A help language is English plus every site language with a docs/help/<code>/ directory. A site
// language without one links to the English help until HELP-004 adds it.
// Any file under docs/help/<code>/ declares the language, so a translation started without its
// topics.yaml stops the build instead of being skipped.
const sourceLanguages = [
  ...new Set([...Object.keys(topicFiles), ...Object.keys(markdownFiles)].map((key) => relative(key).split("/")[0])),
];
for (const code of sourceLanguages) {
  if (!languages.some((it) => it.code === code)) fail(`${code}/ is not a site language`);
  if (!Object.keys(topicFiles).some((key) => relative(key) === `${code}/topics.yaml`)) fail(`${code}/topics.yaml is missing`);
}
export const helpLanguages: string[] = languages.map((it) => it.code).filter((code) => sourceLanguages.includes(code));

export const helpLanguageFor = (code: string) => (helpLanguages.includes(code) ? code : "en");
export const helpRoot = (code: string) => `${prefix(helpLanguageFor(code))}/help/`;

// Topics.
type TopicText = { name: string; description: string };
export type Topic = { id: string; text: Record<string, TopicText> };

export const topics: Topic[] = topicOrder.map((id) => ({ id, text: {} }));
for (const [key, raw] of Object.entries(topicFiles)) {
  const code = relative(key).split("/")[0];
  const entries = yaml.load(raw) as { id: string; name: string; description: string }[];
  for (const topic of topics) {
    const entry = entries.find((it) => it.id === topic.id) ?? fail(`${code}/topics.yaml has no topic ${topic.id}`);
    for (const field of ["name", "description"] as const) {
      const value = entry[field];
      if (typeof value !== "string" || value.trim() === "") fail(`${code}/topics.yaml: topic ${topic.id} needs a ${field}`);
    }
    topic.text[code] = { name: entry.name, description: entry.description };
  }
}

// Markdown files by path relative to docs/help, such as "en/guides/daily-limit/mac.md".
const files = new Map<string, Markdown>(Object.entries(markdownFiles).map(([key, module]) => [relative(key), module]));
const english = [...files.keys()].filter((path) => path.startsWith("en/")).sort();

// The references a translation keeps from its English body, in the same order.
const REFERENCE = /\{\d+\}|\]\((?:screen|guide|faq|help):[^)]*\)|\[!only [a-z]+\]/g;
const references = (module: Markdown) => module.rawContent().match(REFERENCE) ?? [];

const html = new Map<string, string>();
for (const [path, module] of files) {
  html.set(path, await module.compiledContent());
}

for (const code of helpLanguages.filter((it) => it !== "en")) {
  for (const path of english) {
    const translated = `${code}/${path.slice("en/".length)}`;
    const module = files.get(translated) ?? fail(`${translated} is missing; a language is complete or absent`);
    if (files.get(path)!.rawContent().trim() !== "" && module.rawContent().trim() === "") {
      fail(`${translated} has no body, but ${path} has one`);
    }
    if (references(module).join(" ") !== references(files.get(path)!).join(" ")) {
      fail(`${translated} does not keep the references of ${path} in the same order`);
    }
  }
}
for (const path of files.keys()) {
  const [code, ...rest] = path.split("/");
  if (code !== "en" && !files.has(`en/${rest.join("/")}`)) fail(`${path} has no English file`);
}

const text = (module: Markdown, key: string, path: string): string => {
  const value = module.frontmatter[key];
  if (typeof value !== "string" || value.trim() === "") fail(`${path} needs ${key}`);
  return value;
};
const topicOf = (module: Markdown, path: string): string => {
  const topic = text(module, "topic", path);
  if (!topicOrder.includes(topic)) fail(`${path} names an unknown topic ${topic}`);
  return topic;
};
const orderOf = (module: Markdown, path: string): number => {
  const order = module.frontmatter.order;
  if (typeof order !== "number") fail(`${path} needs a numeric order`);
  return order;
};
const versionOf = (module: Markdown, path: string): string | undefined => {
  const value = module.frontmatter.new_in;
  if (value === undefined) return undefined;
  if (typeof value !== "string") fail(`${path}: new_in is a quoted string such as "1.9"`);
  return value;
};

// Guides.
type GuideText = { title: string; summary: string; body: string; steps: Partial<Record<Platform, string>> };
export type Guide = {
  id: string;
  topic: string;
  order: number;
  newIn?: string;
  related: string[];
  platforms: Platform[];
  platformNewIn: Partial<Record<Platform, string>>;
  screens: Partial<Record<Platform, string[]>>;
  /** A guide for one system only, built as its one variant (help product page). */
  platformOnly: boolean;
  text: Record<string, GuideText>;
};

const guideIds = [...new Set(english.filter((path) => path.startsWith("en/guides/")).map((path) => path.split("/")[2]))];
export const guides: Guide[] = guideIds.map((id) => {
  const indexPath = `en/guides/${id}/index.md`;
  const index = files.get(indexPath) ?? fail(`${indexPath} is missing`);
  const related = index.frontmatter.related;
  if (!Array.isArray(related) || related.length === 0) fail(`${indexPath} needs at least one related guide`);
  const present = english
    .filter((path) => path.startsWith(`en/guides/${id}/`) && !path.endsWith("/index.md"))
    .map((path) => path.split("/")[3].replace(/\.md$/, ""));
  for (const name of present) {
    if (!platforms.includes(name as Platform)) fail(`en/guides/${id}/${name}.md is not a platform file`);
  }
  const covered = platforms.filter((platform) => present.includes(platform));
  if (covered.length === 0) fail(`en/guides/${id}/ has no platform file`);
  const topic = topicOf(index, indexPath);
  const guide: Guide = {
    id,
    topic,
    order: orderOf(index, indexPath),
    newIn: versionOf(index, indexPath),
    related: related as string[],
    platforms: covered,
    platformNewIn: {},
    screens: {},
    // A shared guide that has only one platform file so far stays a shared guide.
    platformOnly: covered.length === 1 && topic === PLATFORM_ONLY_TOPIC,
    text: {},
  };
  for (const platform of covered) {
    const path = `en/guides/${id}/${platform}.md`;
    const module = files.get(path)!;
    guide.platformNewIn[platform] = versionOf(module, path);
    const screens = module.frontmatter.screens;
    guide.screens[platform] = Array.isArray(screens) ? screens.map((it: { id: string }) => it.id) : [];
  }
  for (const code of helpLanguages) {
    const translatedIndex = files.get(`${code}/guides/${id}/index.md`)!;
    guide.text[code] = {
      title: text(translatedIndex, "title", `${code}/guides/${id}/index.md`),
      summary: text(translatedIndex, "summary", `${code}/guides/${id}/index.md`),
      body: html.get(`${code}/guides/${id}/index.md`)!,
      steps: Object.fromEntries(covered.map((platform) => [platform, html.get(`${code}/guides/${id}/${platform}.md`)!])),
    };
  }
  return guide;
});

const byOrder = <T extends { topic: string; order: number; id: string }>(a: T, b: T) =>
  topicOrder.indexOf(a.topic) - topicOrder.indexOf(b.topic) || a.order - b.order || a.id.localeCompare(b.id);
guides.sort(byOrder);

export const guide = (id: string) => guides.find((it) => it.id === id);

/** The guides named by a list such as related or popular, without those that do not exist yet. */
export function existing(ids: string[], from: string): Guide[] {
  return ids.flatMap((id) => {
    const target = guide(id);
    if (!target) warn(`guide ${id} (${from})`);
    return target ? [target] : [];
  });
}

// FAQ entries.
type FaqText = { question: string; answer: string };
export type Faq = { id: string; topic: string; order: number; guide?: string; text: Record<string, FaqText> };

export const faqs: Faq[] = english
  .filter((path) => path.startsWith("en/faq/"))
  .map((path) => {
    const module = files.get(path)!;
    const id = path.split("/")[2].replace(/\.md$/, "");
    const linked = module.frontmatter.guide;
    return {
      id,
      topic: topicOf(module, path),
      order: orderOf(module, path),
      guide: typeof linked === "string" ? linked : undefined,
      text: Object.fromEntries(
        helpLanguages.map((code) => {
          const translated = `${code}/faq/${id}.md`;
          return [code, { question: text(files.get(translated)!, "question", translated), answer: html.get(translated)! }];
        }),
      ),
    };
  })
  .sort(byOrder);

// One page name per segment under /help/: topics, guides, platform hubs, and the FAQ share it.
const segments = [...topicOrder, ...guides.map((it) => it.id), ...platforms, "faq"];
const duplicate = segments.find((segment, index) => segments.indexOf(segment) !== index);
if (duplicate) fail(`${duplicate} names two help pages`);

// Links.
const unresolved = new Set<string>();
function warn(reference: string) {
  if (!unresolved.has(reference)) {
    unresolved.add(reference);
    console.warn(`[help] ${reference} does not exist yet; its link is left out or shown as plain text`);
  }
}

/** The page of a guide: on a page about one system, that system's variant when the guide has one. */
export function guideHref(code: string, id: string, platform?: Platform): string | undefined {
  const target = guide(id);
  if (!target) return undefined;
  const root = helpRoot(code);
  if (target.platformOnly) return `${root}${id}/${target.platforms[0]}/`;
  if (platform && target.platforms.includes(platform)) return `${root}${id}/${platform}/`;
  return `${root}${id}/`;
}

export const faqHref = (code: string, id: string) =>
  faqs.some((it) => it.id === id) ? `${helpRoot(code)}faq/#${id}` : undefined;

function linkTarget(code: string, kind: string, value: string, platform?: Platform): string | undefined {
  if (kind === "faq") return faqHref(code, value);
  // help: is the help home, help:<page> one page under it, such as a topic, in the reader's language.
  // A guide goes through guideHref, so a guide built only as one variant links to that variant.
  if (kind === "help") {
    if (value === "") return helpRoot(code);
    if (guide(value)) return guideHref(code, value, platform);
    return segments.includes(value) ? `${helpRoot(code)}${value}/` : undefined;
  }
  const [id, variant] = value.split("/");
  if (variant) {
    const target = guide(id);
    if (target?.platforms.includes(variant as Platform) && !target.platformOnly) {
      return `${helpRoot(code)}${id}/${variant}/`;
    }
  }
  return guideHref(code, id, (variant as Platform | undefined) ?? platform);
}

/** Help links in rendered Markdown: guide: and faq: become pages, or plain text when missing. */
export function resolveLinks(htmlText: string, code: string, platform?: Platform): string {
  const out = htmlText.replace(/<a href="(guide|faq|help):([^"]*)"([^>]*)>([\s\S]*?)<\/a>/g, (_, kind: string, value: string, rest: string, label: string) => {
    const href = linkTarget(code, kind, value, platform);
    if (!href) {
      warn(`${kind}:${value}`);
      return label;
    }
    return `<a href="${href}"${rest}>${label}</a>`;
  });
  if (/href="(?:guide|faq|help):/.test(out)) fail("a guide:, faq:, or help: link could not be read");
  return out;
}

// Each screenshot goes through Astro's image pipeline, which writes it to _astro/ as WebP.
type Screenshot = { src: string; width: number; height: number };
const screenshots = new Map<string, Screenshot>(
  await Promise.all(
    Object.entries(screenshotFiles).map(async ([key, module]): Promise<[string, Screenshot]> => {
      const image = await getImage({ src: module.default, format: "webp" });
      const name = relative(key).replace(/^screenshots\//, "").replace(/\.png$/, "");
      return [name, { src: image.src, width: module.default.width, height: module.default.height }];
    }),
  ),
);

/** A screenshot by its path under docs/help/screenshots without .png, such as "pl/daily-limit/mac/row-menu". */
export const screenshot = (name: string): Screenshot | undefined => screenshots.get(name);

/**
 * A rendered body for one language and, for steps, one system: notes get their "Only on" heading,
 * {n} becomes the tap-marker badge, screen: images become the screenshot or a placeholder.
 */
export function renderBody(
  htmlText: string,
  code: string,
  options: { guide?: string; platform?: Platform } = {},
): string {
  const labels = language(code).labels.help;
  let out = htmlText.replace(/<blockquote>\s*<p>\[!only ([a-z]+)\]\s*([\s\S]*?)<\/blockquote>/g, (_, platform: string, rest: string) => {
    if (!platforms.includes(platform as Platform)) fail(`an [!only ${platform}] note names an unknown platform`);
    if (options.platform && platform !== options.platform) {
      fail(`guides/${options.guide}/${options.platform}.md has an [!only ${platform}] note; it may name only its own system`);
    }
    return `<aside class="only-note"><p class="only-heading">${labels.onlyOn[platform as Platform]}</p><p>${rest}</aside>`;
  });
  out = out.replace(/<p><img src="screen:([^"]+)" alt="([^"]*)"\s*\/?><\/p>/g, (_, screen: string, alt: string) => {
    const { guide: guideId, platform } = options;
    if (!guideId || !platform) fail(`screen:${screen} outside a guide's steps`);
    if (!guide(guideId)?.screens[platform]?.includes(screen)) {
      fail(`guides/${guideId}/${platform}.md shows screen:${screen}, which its screens do not name`);
    }
    const kind = platform === "iphone" || platform === "android" ? "screen-phone" : "screen-desktop";
    const image = screenshots.get(`${code}/${guideId}/${platform}/${screen}`);
    if (!image) {
      return `<figure class="screen ${kind} screen-missing"><p class="screen-placeholder"><span class="screen-placeholder-label">${labels.screenshotMissing}</span> <span>${alt}</span></p></figure>`;
    }
    return `<figure class="screen ${kind}"><img src="${image.src}" width="${image.width}" height="${image.height}" alt="${alt}" loading="lazy" decoding="async" /></figure>`;
  });
  // A tap marker in text, never inside a tag's attributes such as alt text.
  out = out.replace(/(<[^>]*>)|\{(\d+)\}/g, (match, tag: string | undefined, n: string) =>
    tag ? tag : `<span class="marker">${n}</span>`,
  );
  if (out.includes('src="screen:')) fail(`a screen: image in ${options.guide ?? "a FAQ entry"} is not a paragraph of its own`);
  return resolveLinks(out, code, options.platform);
}

// Labels.
export function systemCount(code: string, count: number): string {
  const forms = language(code).labels.help.systemCount;
  const category = new Intl.PluralRules(code).select(count);
  return fill(forms[category] ?? forms.other ?? "{n}", { n: count });
}

export function systemList(code: string, list: Platform[]): string {
  const names = language(code).labels.help.systems;
  return new Intl.ListFormat(code, { type: "conjunction" }).format(list.map((it) => names[it]));
}

/** The "new in" tag of a guide on its category page, or none once a newer version is out. */
export function newTag(code: string, target: Guide): string | undefined {
  const labels = language(code).labels.help;
  if (target.newIn) {
    return target.newIn === currentRelease ? fill(labels.newIn, { version: target.newIn }) : undefined;
  }
  const versions = Object.values(target.platformNewIn).filter((it): it is string => Boolean(it));
  const newest = versions.sort(compareVersions).at(-1);
  if (!newest || newest !== currentRelease) return undefined;
  const on = target.platforms.filter((platform) => target.platformNewIn[platform] === newest);
  return on.length === target.platforms.length
    ? fill(labels.newIn, { version: newest })
    : fill(labels.newInOn, { version: newest, systems: systemList(code, on) });
}

export const topicText = (code: string, id: string) => topics.find((it) => it.id === id)!.text[code];
export const guidesOf = (topic: string) => guides.filter((it) => it.topic === topic);
export const popular = () => existing(structure.popular, "help.yaml popular");
