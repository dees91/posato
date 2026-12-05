import { capturePoint, LAYOUTS, type Device, type LayoutId, type Point } from "./layout";

// Executable projection of STORYBOARD.md. Frame numbers inside a scene are
// scene-relative; scenes overlap by SCENE_OVERLAP frames for the crossfade.
// Action targets are capture pixels of that device's PNG (Mac 1272 x 936,
// iPhone 660 x 1430), calibrated in Remotion Studio against the real captures.

export const VIDEO = { fps: 30, width: 1600, height: 1000 } as const;
export const SCENE_OVERLAP = 6;
export const SWAP_FRAMES = 8;
export const MAX_QUIET_FRAMES = 90;

export type Action = {
  readonly device: Device;
  readonly kind: "click" | "tap";
  readonly target: Point;
  readonly at: number;
  readonly travel?: number;
  readonly label: string;
  readonly swapTo?: number;
};

export type Callout = { readonly text: string; readonly from: number; readonly to: number };

export type DeviceTrack = { readonly captures: readonly string[]; readonly enterAt?: number };

export type StoryScene = {
  readonly id: string;
  readonly start: number;
  readonly end: number;
  readonly kind: "title" | "capture";
  readonly copy: Readonly<Record<string, string>>;
  readonly layout?: LayoutId;
  readonly layoutTo?: { readonly layout: LayoutId; readonly from: number; readonly to: number };
  readonly mac?: DeviceTrack;
  readonly iphone?: DeviceTrack;
  readonly actions?: readonly Action[];
  readonly callouts?: readonly Callout[];
  readonly pointerEntry?: Point;
  readonly pointerExit?: { readonly from: number; readonly to: number };
  readonly fadeOutAt?: number;
};

export const MAC_TARGETS = {
  pauseSetsSidebar: [108, 253],
  focusSet: [700, 165],
  addField: [700, 311],
  addButton: [1153, 311],
  appsTab: [985, 226],
  chooseApps: [406, 301],
  startSession: [413, 286],
  fortyFive: [487, 369],
  reviewSession: [415, 844],
  startThisPause: [417, 404],
  endSessionEarly: [401, 494],
  endSessionConfirm: [402, 231],
  schedulesSidebar: [107, 319],
  addSchedule: [409, 287],
  saveSchedule: [412, 746],
} as const satisfies Record<string, Point>;

export const IPHONE_TARGETS = {
  appsTab: [458, 245],
  chooseApps: [146, 355],
  schedulesTab: [525, 1347],
} as const satisfies Record<string, Point>;

const OPEN_COPY = {
  eyebrow: "Posato for Mac, iPhone, Linux, Android, and Windows",
  headline: "A little space.\nFor what matters.",
  support: "Pause the websites and apps you choose, now or on a schedule.",
} as const;

const CLOSE_COPY = {
  eyebrow: "Session active",
  headline: "A little room. Just for you.",
  footer: "Mac · iPhone · Linux · Android · Windows · No account · No analytics",
} as const;

const iphoneAppsScene = (start: number, end: number): StoryScene => ({
  id: "apps-iphone",
  start,
  end,
  kind: "capture",
  layout: "phoneLead",
  mac: { captures: ["mac-apps.png"] },
  iphone: { captures: ["iphone-websites.png", "iphone-apps-empty.png", "iphone-apps.png"] },
  actions: [
    { device: "iphone", kind: "tap", target: IPHONE_TARGETS.appsTab, at: 30, label: "Apps tab", swapTo: 1 },
    { device: "iphone", kind: "tap", target: IPHONE_TARGETS.chooseApps, at: 84, label: "Choose apps", swapTo: 2 },
  ],
  callouts: [
    { text: "Choose apps on your iPhone.", from: 8, to: 90 },
    { text: "App choices stay on each device.", from: 94, to: end - start - SCENE_OVERLAP },
  ],
  copy: {},
});

const startScene = (start: number, end: number): StoryScene => ({
  id: "start",
  start,
  end,
  kind: "capture",
  layout: "macSolo",
  layoutTo: { layout: "macWithPhone", from: 42, to: 62 },
  mac: { captures: ["mac-review-45.png", "mac-active-45.png"] },
  iphone: { captures: ["iphone-active-45.png"], enterAt: 44 },
  pointerEntry: capturePoint(LAYOUTS.macSolo.mac, MAC_TARGETS.reviewSession),
  actions: [
    { device: "mac", kind: "click", target: MAC_TARGETS.startThisPause, at: 30, travel: 20, label: "Start this pause", swapTo: 1 },
  ],
  pointerExit: { from: 36, to: 52 },
  callouts: [
    { text: "Nothing is blocked until you start.", from: 4, to: 40 },
    { text: "Restrictions active.", from: 44, to: end - start - SCENE_OVERLAP },
  ],
  copy: {},
});

const scheduleScene = (start: number, end: number, first: string, lead: number): StoryScene => ({
  id: "schedule",
  start,
  end,
  kind: "capture",
  layout: "macSolo",
  mac: { captures: [first, ...(lead > 0 ? ["mac-schedules-empty.png"] : []), "mac-schedule-editor.png", "mac-schedules-one.png"] },
  actions: [
    ...(lead > 0
      ? [{ device: "mac", kind: "click", target: MAC_TARGETS.schedulesSidebar, at: 30, label: "Schedules", swapTo: 1 } as const]
      : []),
    { device: "mac", kind: "click", target: MAC_TARGETS.addSchedule, at: 30 + lead, label: "Add schedule", swapTo: lead > 0 ? 2 : 1 },
    { device: "mac", kind: "click", target: MAC_TARGETS.saveSchedule, at: 88 + lead, label: "Save schedule", swapTo: lead > 0 ? 3 : 2 },
  ],
  pointerExit: { from: 108 + lead, to: 128 + lead },
  callouts: [
    { text: "Or plan pauses ahead.", from: 6, to: 60 + lead },
    { text: "Weekdays, 9 to 11.", from: 64 + lead, to: 100 + lead },
    { text: "It starts on its own.", from: 104 + lead, to: end - start - SCENE_OVERLAP },
  ],
  copy: {},
});

export const WALKTHROUGH: readonly StoryScene[] = [
  {
    id: "open",
    start: 0,
    end: 90,
    kind: "title",
    copy: { ...OPEN_COPY, steps: "Choose what to pause. Start now, or plan it ahead." },
  },
  {
    id: "websites",
    start: 84,
    end: 354,
    kind: "capture",
    layout: "macSolo",
    mac: {
      captures: [
        "mac-session-inactive.png",
        "mac-pause-sets.png",
        "mac-websites-empty.png",
        "mac-websites-typed.png",
        "mac-websites-added.png",
      ],
    },
    actions: [
      { device: "mac", kind: "click", target: MAC_TARGETS.pauseSetsSidebar, at: 30, label: "Pause sets", swapTo: 1 },
      { device: "mac", kind: "click", target: MAC_TARGETS.focusSet, at: 90, label: "Focus", swapTo: 2 },
      { device: "mac", kind: "click", target: MAC_TARGETS.addField, at: 150, label: "Add websites field", swapTo: 3 },
      { device: "mac", kind: "click", target: MAC_TARGETS.addButton, at: 210, label: "Add", swapTo: 4 },
    ],
    pointerExit: { from: 232, to: 252 },
    callouts: [
      { text: "Choose what to pause.", from: 8, to: 56 },
      { text: "Keep it in a pause set.", from: 60, to: 146 },
      { text: "Add exact domains.", from: 150, to: 214 },
      { text: "One at a time, or paste a list.", from: 218, to: 264 },
    ],
    copy: {},
  },
  {
    id: "apps-mac",
    start: 348,
    end: 528,
    kind: "capture",
    layout: "macSolo",
    mac: { captures: ["mac-websites.png", "mac-apps-empty.png", "mac-apps.png"] },
    actions: [
      { device: "mac", kind: "click", target: MAC_TARGETS.appsTab, at: 30, label: "Apps tab", swapTo: 1 },
      { device: "mac", kind: "click", target: MAC_TARGETS.chooseApps, at: 88, label: "Choose apps", swapTo: 2 },
    ],
    pointerExit: { from: 140, to: 160 },
    callouts: [
      { text: "Choose apps on this Mac.", from: 8, to: 92 },
      { text: "On this Mac only.", from: 96, to: 174 },
    ],
    copy: {},
  },
  iphoneAppsScene(522, 672),
  {
    id: "duration",
    start: 666,
    end: 876,
    kind: "capture",
    layout: "macSolo",
    mac: { captures: ["mac-session-inactive.png", "mac-duration.png", "mac-duration-45.png", "mac-review-45.png"] },
    actions: [
      { device: "mac", kind: "click", target: MAC_TARGETS.startSession, at: 30, label: "Start a session", swapTo: 1 },
      { device: "mac", kind: "click", target: MAC_TARGETS.fortyFive, at: 96, label: "45 min", swapTo: 2 },
      { device: "mac", kind: "click", target: MAC_TARGETS.reviewSession, at: 156, label: "Review session", swapTo: 3 },
    ],
    callouts: [
      { text: "Room for what matters.", from: 6, to: 92 },
      { text: "5 minutes to 24 hours.", from: 94, to: 160 },
      { text: "One last look.", from: 164, to: 204 },
    ],
    copy: {},
  },
  startScene(870, 1020),
  {
    id: "end-early",
    start: 1014,
    end: 1194,
    kind: "capture",
    layout: "macWithPhone",
    mac: { captures: ["mac-active-45.png", "mac-end-confirm.png", "mac-session-inactive.png"] },
    iphone: { captures: ["iphone-active-45.png"] },
    actions: [
      { device: "mac", kind: "click", target: MAC_TARGETS.endSessionEarly, at: 30, label: "End session early", swapTo: 1 },
      { device: "mac", kind: "click", target: MAC_TARGETS.endSessionConfirm, at: 96, label: "End session", swapTo: 2 },
    ],
    pointerExit: { from: 140, to: 160 },
    callouts: [
      { text: "Ready to return?", from: 8, to: 92 },
      { text: "You can always end early.", from: 94, to: 174 },
    ],
    copy: {},
  },
  scheduleScene(1188, 1368, "mac-session-inactive.png", 30),
  {
    id: "schedule-runs",
    start: 1362,
    end: 1512,
    kind: "capture",
    layout: "macWithPhone",
    mac: { captures: ["mac-scheduled-active.png"] },
    iphone: { captures: ["iphone-apps.png", "iphone-schedules.png"] },
    actions: [{ device: "iphone", kind: "tap", target: IPHONE_TARGETS.schedulesTab, at: 70, label: "Schedules", swapTo: 1 }],
    callouts: [
      { text: "A scheduled pause runs on its own.", from: 6, to: 66 },
      { text: "Plan schedules on your iPhone too.", from: 70, to: 144 },
    ],
    copy: {},
  },
  { id: "close", start: 1506, end: 1578, kind: "title", fadeOutAt: 56, copy: CLOSE_COPY },
];

/** Each README step pairs a Mac with a phone (user-confirmed 2026-10-22); Linux and Windows appear in the hero's device row. */
export const STILLS = {
  StepWebsites: { desktop: "mac-websites.png", phone: "android-websites.png" },
  StepDuration: { desktop: "mac-duration-45.png", phone: "iphone-duration-45.png" },
  StepSchedules: { desktop: "mac-schedules.png", phone: "iphone-schedules.png" },
  StepFolder: { desktop: "mac-add-device.png", phone: "android-join.png" },
  StepIcloud: { desktop: "mac-icloud.png", phone: "iphone-icloud.png" },
  StepExport: { desktop: "mac-export.png", phone: "iphone-import.png" },
  StepBreak: { desktop: "mac-break.png", phone: "android-window-dialog.png" },
  StepHistory: { desktop: "mac-history.png", phone: "android-history.png" },
} as const;

export const SOCIAL_PREVIEW = {
  width: 1280,
  height: 640,
  phones: ["iphone-active-45.png", "android-active-45.png"],
  /** The five platforms as the hero's outlines, each named. */
  platforms: [
    { label: "Mac", kind: "laptop" },
    { label: "iPhone", kind: "phone" },
    { label: "Linux", kind: "laptop" },
    { label: "Android", kind: "phone" },
    { label: "Windows", kind: "laptop" },
  ],
  copy: {
    eyebrow: OPEN_COPY.eyebrow,
    headline: OPEN_COPY.headline,
    support: OPEN_COPY.support,
    footer: "No account · No analytics",
  },
} as const;

export const PLAY_FEATURE_GRAPHIC = {
  width: 1024,
  height: 500,
  phones: ["android-active-45.png", "android-websites.png"],
} as const;

export function totalFrames(scenes: readonly StoryScene[]): number {
  return scenes[scenes.length - 1]?.end ?? 0;
}

export function sceneDuration(scene: StoryScene): number {
  return scene.end - scene.start;
}

export function copyString(scene: StoryScene, key: string): string {
  const value = scene.copy[key];
  if (typeof value !== "string" || value.length === 0) {
    throw new Error(`Scene ${scene.id} has no copy ${key}`);
  }
  return value;
}

/** Frames at which something visibly changes, used to forbid dead stretches. */
export function sceneEvents(scene: StoryScene): number[] {
  const events = new Set<number>([0, sceneDuration(scene)]);
  for (const action of scene.actions ?? []) {
    const lead = action.kind === "click" ? (action.travel ?? 24) + 6 : 10;
    events.add(action.at - lead);
    events.add(action.at);
    events.add(action.at + SWAP_FRAMES);
  }
  for (const callout of scene.callouts ?? []) {
    events.add(callout.from);
    events.add(callout.to);
  }
  if (scene.pointerExit) {
    events.add(scene.pointerExit.from);
    events.add(scene.pointerExit.to);
  }
  if (scene.layoutTo) {
    events.add(scene.layoutTo.from);
    events.add(scene.layoutTo.to);
  }
  if (scene.iphone?.enterAt !== undefined) {
    events.add(scene.iphone.enterAt);
    events.add(scene.iphone.enterAt + 20);
  }
  if (scene.fadeOutAt !== undefined) {
    events.add(scene.fadeOutAt);
  }
  return [...events].sort((a, b) => a - b);
}

export function sceneAssets(scene: StoryScene): string[] {
  return [...(scene.mac?.captures ?? []), ...(scene.iphone?.captures ?? [])];
}

/**
 * The hero for posato.app and the README GIF: a shared crop moves across real Mac captures, then the sync and privacy
 * scenes, and the last frames wipe back to the first so the loop has no seam.
 */
export const HERO = {
  frames: 720,
  posterFrame: 240,
  transitionFrames: 20,
  closeTransitionFrames: 28,
  loopTransitionFrames: 24,
  choice: { start: 0, end: 72, capture: "mac-websites.png", headline: "Choose what\nto pause.", crop: [328, 400], pose: [770, 370, 720, 420, 1.35], title: [430, 96] },
  duration: { start: 72, end: 114, capture: "mac-duration-45.png", headline: "Start your pause.", crop: [300, 95], pose: [250, 305, 1040, 640, 1], title: [150, 96] },
  start: { start: 114, end: 168, capture: "mac-review-45.png", headline: "Start your pause.", crop: [300, 150], pose: [250, 305, 1040, 600, 1], title: [150, 96], click: 156 },
  active: { start: 168, end: 300, capture: "mac-active-45.png", headline: "A little space.", crop: [300, 40], pose: [250, 305, 1040, 575, 1], title: [150, 96] },
  sync: {
    start: 300,
    end: 450,
    headline: "Your devices.\nConnected.",
    /** One real capture of the Focus set; the second website appearing is the change that syncs. */
    card: { before: "mac-websites-empty.png", after: "mac-websites.png", crop: [326, 116, 570, 504] },
    change: 36,
    rail: [56, 104],
    /** The row lays out by count, so another platform is one more entry. */
    devices: [
      { label: "Mac", kind: "laptop" },
      { label: "iPhone", kind: "phone" },
      { label: "Linux", kind: "laptop" },
      { label: "Android", kind: "phone" },
      { label: "Windows", kind: "laptop" },
    ],
    line: "Sync through iCloud or a folder you choose.",
  },
  privacy: {
    start: 450,
    end: 630,
    headline: "Your cloud.\nYour data.",
    lines: ["Encrypted on your device.", "Stored in your private iCloud", "or in a folder you choose."],
  },
  close: { start: 630, end: 720, headline: "A little space.\nFor what matters.", platforms: "Mac · iPhone · Linux · Android · Windows" },
} as const;

/** The poster frame, shown before the hero loads and under Reduce Motion: restrictions active on the Mac. */
export const POSTER_FRAME: number = HERO.posterFrame;
