import type { VercelRequest, VercelResponse } from "@vercel/node";
import { allow, listSeries, newId, saveSeries, type StoredSeries } from "../../lib/store.js";
import { clientIp, env, fail, isAdmin, method, readBody, serverError, userGeminiKey } from "../../lib/http.js";
import { aiProblem, textProblem, videoProblem, videoSafety } from "../../lib/moderation.js";
import { ProgramError } from "../../lib/program.js";
import { sanitizeSeries, seriesSummary, seriesTexts } from "../../lib/series.js";

// GET  /api/series?offset=0&limit=30  -> { series: [summary...] }
// POST /api/series  { series }        -> { id }
// Shared at once if it passes the same automatic checks as a workout (lib/moderation.ts): every
// text through the word filter, every video public, embeddable and clean.
export default async function handler(req: VercelRequest, res: VercelResponse) {
  if (!method(req, res, ["GET", "POST"])) return;
  try {
    if (req.method === "GET") {
      const offset = Math.max(0, Number(req.query.offset) || 0);
      const limit = Math.min(50, Math.max(1, Number(req.query.limit) || 30));
      const list = await listSeries(offset, limit);
      res.setHeader("Cache-Control", "no-store");
      return res.status(200).json({ series: list.map((s) => seriesSummary(s.id, s.createdAt, s.series)) });
    }

    if (!isAdmin(req) && !(await allow("publish-series", clientIp(req), 5, 3600))) return fail(res, 429, "too many uploads, try again later");
    const body = readBody(req, res);
    if (!body) return;
    const series = sanitizeSeries(body.series);
    for (const t of seriesTexts(series)) {
      const problem = textProblem(t);
      if (problem) return fail(res, 422, `Not shared: ${problem}.`);
    }
    const videos = [...new Set(series.workouts.map((w) => w.videoId).filter((v): v is string => v !== null))];
    const ownKey = userGeminiKey(req);
    for (const videoId of videos) {
      const safety = await videoSafety(videoId, env("YOUTUBE_API_KEY"));
      const problem = videoProblem(safety);
      if (problem) return fail(res, 422, `Not shared: a video ${problem}.`);
      if (ownKey && safety) {
        const ai = await aiProblem(safety, ownKey, process.env.GEMINI_MODEL ?? "gemini-3.5-flash");
        if (ai) return fail(res, 422, `Not shared: ${ai}.`);
      }
    }
    const stored: StoredSeries = { id: newId(), series, createdAt: Date.now() };
    await saveSeries(stored);
    res.status(201).json({ id: stored.id });
  } catch (e) {
    if (e instanceof ProgramError) return fail(res, 400, e.message);
    serverError(res, e);
  }
}
