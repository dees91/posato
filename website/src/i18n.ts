// The site's languages and fixed labels. English is here; each translation keeps its labels in
// pages/<code>/chrome.json, and its directory is what makes it a site language.

export type Platform = "iphone" | "mac" | "android" | "linux" | "windows";
export type PerPlatform = Record<Platform, string>;

export type HelpChrome = {
  help: string;
  helpTitle: string;
  helpLead: string;
  topics: string;
  faq: string;
  faqTitle: string;
  faqLead: string;
  yourSystem: string;
  popular: string;
  systems: PerPlatform;
  onlyOn: PerPlatform;
  hubTitle: PerPlatform;
  hubLead: PerPlatform;
  /** "{n} systems", per CLDR plural category of the language. */
  systemCount: Partial<Record<Intl.LDMLPluralRule, string>>;
  newIn: string;
  newInOn: string;
  chooseSystem: string;
  guideOn: string;
  related: string;
  didThisHelp: string;
  yes: string;
  noContact: string;
  readGuide: string;
  screenshotMissing: string;
  empty: string;
};

export type BlogChrome = {
  blog: string;
  blogTitle: string;
  blogLead: string;
  readMore: string;
};

export type Chrome = {
  languageName: string;
  homeTitle: string;
  privacy: string;
  support: string;
  limits: string;
  privacyPolicy: string;
  navigation: string;
  footer: string;
  languages: string;
  github: string;
  copyright: string;
  help: HelpChrome;
  blog: BlogChrome;
};

const english: Chrome = {
  languageName: "English",
  homeTitle: "Posato - A little space. For what matters.",
  privacy: "Privacy",
  support: "Support",
  limits: "Limits",
  privacyPolicy: "Privacy policy",
  navigation: "Site",
  footer: "Footer",
  languages: "Languages",
  github: "Posato on GitHub",
  copyright: "Copyright 2026 Piotr Krawczyk and Posato contributors. Open source under the Apache License 2.0.",
  help: {
    help: "Help",
    helpTitle: "Posato help",
    helpLead: "Step-by-step guides for each system, and short answers to common questions.",
    topics: "Topics",
    faq: "FAQ",
    faqTitle: "Frequently asked questions",
    faqLead: "Short answers, grouped by topic, with a link to the guide where there is one.",
    yourSystem: "Your system",
    popular: "Popular",
    systems: { iphone: "iPhone", mac: "Mac", android: "Android", linux: "Linux", windows: "Windows" },
    onlyOn: {
      iphone: "Only on iPhone",
      mac: "Only on Mac",
      android: "Only on Android",
      linux: "Only on Linux",
      windows: "Only on Windows",
    },
    hubTitle: {
      iphone: "Posato on iPhone",
      mac: "Posato on Mac",
      android: "Posato on Android",
      linux: "Posato on Linux",
      windows: "Posato on Windows",
    },
    hubLead: {
      iphone: "What only the iPhone asks of you, then every guide with its iPhone steps.",
      mac: "What only the Mac asks of you, then every guide with its Mac steps.",
      android: "What only Android asks of you, then every guide with its Android steps.",
      linux: "What only Linux asks of you, then every guide with its Linux steps.",
      windows: "What only Windows asks of you, then every guide with its Windows steps.",
    },
    systemCount: { one: "1 system", other: "{n} systems" },
    newIn: "New in {version}",
    newInOn: "New in {version} on {systems}",
    chooseSystem: "Choose your system",
    guideOn: "This guide on",
    related: "Related guides",
    didThisHelp: "Did this help?",
    yes: "Yes",
    noContact: "No, contact us",
    readGuide: "Read the guide",
    screenshotMissing: "Screenshot coming soon",
    empty: "No guides here yet. The FAQ may answer your question, or you can contact us.",
  },
  blog: {
    blog: "Blog",
    blogTitle: "Posato blog",
    blogLead: "What each release of Posato changes, and where to read more.",
    readMore: "Read the post",
  },
};

const translations = import.meta.glob<Chrome>("./pages/*/chrome.json", { eager: true, import: "default" });

export type Language = { code: string; labels: Chrome };

export const languages: Language[] = [
  { code: "en", labels: english },
  ...Object.entries(translations)
    .map(([file, labels]) => ({ code: file.split("/").at(-2) ?? "", labels }))
    .sort((a, b) => a.code.localeCompare(b.code)),
];

export const prefix = (code: string) => (code === "en" ? "" : `/${code}`);

export function language(code: string): Language {
  const found = languages.find((it) => it.code === code);
  if (!found) {
    throw new Error(`No site language ${code}`);
  }
  return found;
}

/** The route parameter that puts a language under its prefix: none for English. */
export const langParam = (code: string) => (code === "en" ? undefined : code);
export const langOf = (param: string | undefined) => param ?? "en";

export function fill(template: string, values: Record<string, string | number>): string {
  return template.replace(/\{(\w+)\}/g, (match, key: string) => (key in values ? String(values[key]) : match));
}
