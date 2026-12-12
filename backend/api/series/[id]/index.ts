import type { VercelRequest, VercelResponse } from "@vercel/node";
import { getSeries, hideSeries } from "../../../lib/store.js";
import { fail, isAdmin, method, serverError } from "../../../lib/http.js";

// GET    /api/series/:id  -> { id, createdAt, series }
// DELETE /api/series/:id  (owner only, x-admin-token) -> { removed: true }: hidden, kept with the reason.
export default async function handler(req: VercelRequest, res: VercelResponse) {
  if (!method(req, res, ["GET", "DELETE"])) return;
  const id = String(req.query.id ?? "");
  if (!/^[A-Za-z0-9_-]{4,16}$/.test(id)) return fail(res, 400, "bad id");
  try {
    if (req.method === "DELETE") {
      if (!isAdmin(req)) return fail(res, 403, "owner only");
      if (!(await getSeries(id, true))) return fail(res, 404, "not found");
      await hideSeries(id, "removed by the owner");
      return res.status(200).json({ removed: true });
    }
    const s = await getSeries(id);
    if (!s) return fail(res, 404, "not found");
    res.status(200).json({ id: s.id, createdAt: s.createdAt, series: s.series });
  } catch (e) {
    serverError(res, e);
  }
}
