// Blog posts: pages/_blog/<slug>.md in English and pages/<code>/_blog/<slug>.md in each
// translation. A post about a version appears once that version is released, that is once
// Version.xcconfig carries it, so a post can merge before its release.
import { compareVersions, currentRelease, renderBody } from "./help/source";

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
};

const all: BlogPost[] = await Promise.all(
  Object.entries(files).map(async ([path, module]) => {
    const parts = path.split("/");
    const code = parts.at(-3) === "pages" ? "en" : (parts.at(-3) as string);
    const { title, description, version, date } = module.frontmatter;
    if (!title || !description || typeof version !== "string") {
      throw new Error(`${path} needs a title, a description, and a quoted version`);
    }
    return {
      code,
      slug: (parts.at(-1) as string).replace(/\.md$/, ""),
      title,
      description,
      version,
      date: date instanceof Date ? date.toISOString().slice(0, 10) : date,
      html: renderBody(await module.compiledContent(), code),
    };
  }),
);

for (const post of all) {
  if (post.code !== "en" && !all.some((it) => it.code === "en" && it.slug === post.slug)) {
    throw new Error(`The ${post.code} post ${post.slug} has no English post`);
  }
}

export const posts: BlogPost[] = all
  .filter((post) => compareVersions(post.version, currentRelease) <= 0)
  .sort((a, b) => compareVersions(b.version, a.version));

export const postsIn = (code: string) => posts.filter((post) => post.code === code);
export const languagesOf = (slug: string) => posts.filter((post) => post.slug === slug).map((post) => post.code);
