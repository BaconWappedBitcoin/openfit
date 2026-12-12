// A series (user request 2026-12-11): a numbered list of workouts that belong together, done in
// any order. The shape the app writes (SeriesCodec.kt). Everything shared passes through
// sanitizeSeries(), so a stored series is always well formed and every workout within the limits.

import { ProgramError, sanitize, type Step } from "./program.js";
import { VIDEO_ID } from "./youtube.js";

export const KINDS = ["WALKING", "WALK_TO_RUN", "RUNNING", "HIKING"] as const;
export const LEVELS = ["BEGINNER", "INTERMEDIATE", "ADVANCED"] as const;
export const MAX_WORKOUTS = 60;

export interface Place {
  name: string;
  country: string;
  note: string;
  alsoKnownAs: string[];
  style: string;
}

export interface SeriesWorkout {
  title: string;
  note: string;
  kind: string;
  videoId: string | null;
  place: Place | null;
  steps: Step[];
}

export interface Series {
  name: string;
  detail: string;
  kind: (typeof KINDS)[number];
  level: (typeof LEVELS)[number];
  country: string | null;
  workouts: SeriesWorkout[];
}

/** Text with control characters taken out, trimmed and cut; "" when missing. */
function text(v: unknown, max: number): string {
  return typeof v === "string" ? v.replace(/[\u0000-\u001f\u007f]/g, " ").trim().slice(0, max) : "";
}

/** Validate an untrusted series and return a clean one, or throw ProgramError. */
export function sanitizeSeries(input: unknown): Series {
  if (typeof input !== "object" || input === null) throw new ProgramError("series must be an object");
  const raw = input as Record<string, unknown>;
  const name = text(raw.name, 80);
  if (!name) throw new ProgramError("a series needs a name");
  if (!Array.isArray(raw.workouts) || raw.workouts.length === 0) throw new ProgramError("a series needs workouts");
  if (raw.workouts.length > MAX_WORKOUTS) throw new ProgramError(`a series can have at most ${MAX_WORKOUTS} workouts`);
  const workouts = raw.workouts.map((w, i): SeriesWorkout => {
    if (typeof w !== "object" || w === null) throw new ProgramError(`workout ${i + 1} must be an object`);
    const o = w as Record<string, unknown>;
    const title = text(o.title, 60);
    if (!title) throw new ProgramError(`workout ${i + 1} needs a title`);
    let steps: Step[];
    try {
      steps = sanitize({ name: title, steps: o.steps }).steps;
    } catch (e) {
      throw new ProgramError(`workout ${i + 1}: ${(e as Error).message}`);
    }
    const videoId = typeof o.videoId === "string" && VIDEO_ID.test(o.videoId) ? o.videoId : null;
    let place: Place | null = null;
    if (typeof o.place === "object" && o.place !== null) {
      const p = o.place as Record<string, unknown>;
      const pn = text(p.name, 60);
      if (pn) {
        place = {
          name: pn,
          country: text(p.country, 60),
          note: text(p.note, 120),
          alsoKnownAs: Array.isArray(p.alsoKnownAs) ? p.alsoKnownAs.map((a) => text(a, 60)).filter(Boolean).slice(0, 5) : [],
          style: text(p.style, 30) || "walking tour",
        };
      }
    }
    return { title, note: text(o.note, 120), kind: text(o.kind, 30) || "Workout", videoId, place, steps };
  });
  return {
    name,
    detail: text(raw.detail, 500),
    kind: (KINDS as readonly string[]).includes(raw.kind as string) ? (raw.kind as Series["kind"]) : "WALKING",
    level: (LEVELS as readonly string[]).includes(raw.level as string) ? (raw.level as Series["level"]) : "BEGINNER",
    country: text(raw.country, 60) || null,
    workouts,
  };
}

/** Every piece of text in a series that people will read, for the word filter. */
export function seriesTexts(s: Series): string[] {
  return [
    s.name, s.detail, s.country ?? "",
    ...s.workouts.flatMap((w) => [w.title, w.note, w.kind, w.place?.name ?? "", w.place?.note ?? "", ...(w.place?.alsoKnownAs ?? [])]),
  ];
}

/** The short form for listing: no steps. */
export function seriesSummary(id: string, createdAt: number, s: Series) {
  return {
    id,
    name: s.name,
    detail: s.detail,
    kind: s.kind,
    level: s.level,
    country: s.country,
    workouts: s.workouts.length,
    minutes: Math.round(s.workouts.reduce((n, w) => n + w.steps.reduce((m, st) => m + st.durationSeconds, 0), 0) / 60),
    titles: s.workouts.map((w) => w.title),
    videoId: s.workouts.find((w) => w.videoId)?.videoId ?? null,
    createdAt,
  };
}
