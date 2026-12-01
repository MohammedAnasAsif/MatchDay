import { COMPETITIONS, COMPETITION_ORDER } from "./competitions.ts";
import { createFootballDataSource } from "./footballData.ts";
import { createSampleSource } from "./sample.ts";
import type { DataSource, Env, Match } from "./types.ts";
import { HttpError } from "./types.ts";

const CORS = {
  "access-control-allow-origin": "*",
  "access-control-allow-methods": "GET, OPTIONS",
  "access-control-allow-headers": "content-type",
};

function json(body: unknown, status = 200, maxAge = 15): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": status === 200 ? `public, max-age=${maxAge}` : "no-store",
      ...CORS,
    },
  });
}

function sortMatches(matches: Match[]): Match[] {
  return [...matches].sort(
    (a, b) =>
      (COMPETITION_ORDER.get(a.competition.code) ?? 99) - (COMPETITION_ORDER.get(b.competition.code) ?? 99) ||
      a.utcDate.localeCompare(b.utcDate) ||
      a.id - b.id,
  );
}

const LIVE = new Set(["IN_PLAY", "PAUSED"]);

export function selectSource(env: Env, waitUntil?: (p: Promise<unknown>) => void): DataSource {
  const token = env.FOOTBALL_DATA_TOKEN?.trim();
  return token ? createFootballDataSource(token, waitUntil) : createSampleSource();
}

export async function handle(request: Request, env: Env, waitUntil?: (p: Promise<unknown>) => void): Promise<Response> {
  if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: CORS });
  if (request.method !== "GET") return json({ error: "Method not allowed" }, 405);

  const url = new URL(request.url);
  const path = url.pathname.replace(/\/+$/, "");
  const source = selectSource(env, waitUntil);

  try {
    if (path === "" || path === "/api" || path === "/api/health") {
      return json({ ok: true, mode: source.mode, name: "Matchday Tracker API" }, 200, 0);
    }

    if (path === "/api/competitions") {
      return json({ competitions: COMPETITIONS }, 200, 3600);
    }

    if (path === "/api/matches") {
      const date = url.searchParams.get("date") ?? new Date().toISOString().slice(0, 10);
      if (!/^\d{4}-\d{2}-\d{2}$/.test(date) || Number.isNaN(Date.parse(date))) {
        return json({ error: "date must be YYYY-MM-DD" }, 400);
      }
      const tz = parseInt(url.searchParams.get("tz") ?? "0", 10);
      if (!Number.isFinite(tz) || Math.abs(tz) > 14 * 60) return json({ error: "tz must be minutes between -840 and 840" }, 400);
      // Local midnight expressed in UTC: local = utc + tz  =>  utc = local - tz
      const from = Date.parse(`${date}T00:00:00Z`) - tz * 60_000;
      const matches = await source.matchesBetween(from, from + 86_400_000);
      return json({ date, tz, mode: source.mode, matches: sortMatches(matches) });
    }

    if (path === "/api/live") {
      const now = Date.now();
      const matches = await source.matchesBetween(now - 4 * 3_600_000, now + 3_600_000);
      return json({ mode: source.mode, matches: sortMatches(matches.filter((m) => LIVE.has(m.status))) }, 200, 10);
    }

    let m = path.match(/^\/api\/matches\/(\d+)$/);
    if (m) {
      const match = await source.match(Number(m[1]));
      return match ? json({ mode: source.mode, match }, 200, 10) : json({ error: "Match not found" }, 404);
    }

    m = path.match(/^\/api\/competitions\/([A-Za-z0-9]+)\/standings$/);
    if (m) {
      const standings = await source.standings(m[1].toUpperCase());
      return standings ? json({ mode: source.mode, ...standings }, 200, 300) : json({ error: "Competition not found" }, 404);
    }

    return json({ error: "Not found" }, 404);
  } catch (err) {
    if (err instanceof HttpError) {
      const status = err.status === 429 ? 503 : err.status;
      return json({ error: err.status === 429 ? "Data provider is busy, please retry in a moment" : err.message }, status);
    }
    console.error(err);
    return json({ error: "Something went wrong" }, 500);
  }
}

export default {
  fetch(request: Request, env: Env, ctx: ExecutionContext): Promise<Response> {
    return handle(request, env, (p) => ctx.waitUntil(p));
  },
};
