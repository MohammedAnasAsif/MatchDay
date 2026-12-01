// Adapter for https://www.football-data.org (API v4). Converts its responses into
// our own shapes (types.ts) so clients never depend on the provider directly.

import { cached } from "./cache.ts";
import { COMPETITIONS, findCompetition } from "./competitions.ts";
import type {
  DataSource,
  Match,
  MatchDetail,
  MatchEvent,
  MatchStatus,
  Side,
  StandingTable,
  Standings,
  Team,
  TeamLineup,
} from "./types.ts";
import { HttpError } from "./types.ts";

const BASE = "https://api.football-data.org/v4";
const DAY_MS = 86_400_000;

// Free tier allows 10 requests/minute. Stay a little under it per Worker instance;
// when over budget, the cache serves the last good copy instead.
const BUDGET_PER_MINUTE = 9;
const recentCalls: number[] = [];

function takeBudget(): boolean {
  const now = Date.now();
  while (recentCalls.length && now - recentCalls[0] > 60_000) recentCalls.shift();
  if (recentCalls.length >= BUDGET_PER_MINUTE) return false;
  recentCalls.push(now);
  return true;
}

/* eslint-disable @typescript-eslint/no-explicit-any */
type Raw = any;

const LIVE: MatchStatus[] = ["IN_PLAY", "PAUSED"];

function toTeam(t: Raw): Team {
  const name: string = t?.name ?? "TBD";
  const shortName: string = t?.shortName ?? name;
  return {
    id: t?.id ?? 0,
    name,
    shortName,
    tla: t?.tla ?? shortName.replace(/[^A-Za-z]/g, "").slice(0, 3).toUpperCase(),
    crest: t?.crest ?? null,
  };
}

function toStatus(s: string): MatchStatus {
  if (s === "CANCELED") return "CANCELLED";
  if (s === "LIVE") return "IN_PLAY";
  return (s as MatchStatus) ?? "SCHEDULED";
}

export function toMatch(m: Raw): Match {
  const compCode: string = m.competition?.code ?? "";
  const known = findCompetition(compCode);
  return {
    id: m.id,
    utcDate: m.utcDate,
    status: toStatus(m.status),
    minute: typeof m.minute === "number" ? m.minute : m.minute ? parseInt(m.minute, 10) || null : null,
    competition: {
      code: compCode,
      name: known?.name ?? m.competition?.name ?? "",
      emblem: m.competition?.emblem ?? known?.emblem ?? null,
    },
    matchday: m.matchday ?? null,
    stage: m.stage ?? null,
    home: toTeam(m.homeTeam),
    away: toTeam(m.awayTeam),
    score: {
      home: m.score?.fullTime?.home ?? null,
      away: m.score?.fullTime?.away ?? null,
      halfTime: { home: m.score?.halfTime?.home ?? null, away: m.score?.halfTime?.away ?? null },
    },
  };
}

function toLineup(t: Raw): TeamLineup | null {
  const players: Raw[] = t?.lineup ?? [];
  if (!players.length) return null;
  const map = (p: Raw) => ({ name: p.name ?? "", position: p.position ?? null, shirtNumber: p.shirtNumber ?? null });
  return { formation: t.formation ?? null, players: players.map(map), bench: (t.bench ?? []).map(map) };
}

export function toMatchDetail(m: Raw): MatchDetail {
  const base = toMatch(m);
  const side = (team: Raw): Side => (team?.id === base.away.id ? "away" : "home");
  const events: MatchEvent[] = [];
  for (const g of m.goals ?? []) {
    events.push({
      type: "GOAL",
      minute: g.minute ?? null,
      team: side(g.team),
      player: g.scorer?.name ?? "Unknown",
      assist: g.assist?.name ?? null,
      detail: g.type === "OWN" ? "Own goal" : g.type === "PENALTY" ? "Penalty" : null,
    });
  }
  for (const b of m.bookings ?? []) {
    events.push({ type: "CARD", minute: b.minute ?? null, team: side(b.team), player: b.player?.name ?? "Unknown", card: b.card });
  }
  for (const s of m.substitutions ?? []) {
    events.push({
      type: "SUB",
      minute: s.minute ?? null,
      team: side(s.team),
      playerIn: s.playerIn?.name ?? "Unknown",
      playerOut: s.playerOut?.name ?? "Unknown",
    });
  }
  events.sort((a, b) => (a.minute ?? 0) - (b.minute ?? 0));
  return {
    ...base,
    venue: m.venue ?? null,
    referee: (m.referees ?? []).find((r: Raw) => r.type === "REFEREE")?.name ?? null,
    events,
    lineups: { home: toLineup(m.homeTeam), away: toLineup(m.awayTeam) },
  };
}

function prettyGroup(g: string | null | undefined): string | null {
  if (!g) return null;
  return g.replace(/_/g, " ").toLowerCase().replace(/\b\w/g, (c) => c.toUpperCase());
}

export function createFootballDataSource(token: string, waitUntil?: (p: Promise<unknown>) => void): DataSource {
  async function get(path: string): Promise<Raw> {
    if (!takeBudget()) throw new HttpError(429, "Upstream request budget exhausted, try again shortly");
    const res = await fetch(BASE + path, { headers: { "X-Auth-Token": token } });
    if (res.status === 404) return null;
    if (!res.ok) {
      const text = await res.text().catch(() => "");
      throw new HttpError(res.status === 429 ? 429 : 502, `football-data.org responded ${res.status}: ${text.slice(0, 200)}`);
    }
    return res.json();
  }

  /** Matches kicking off on one UTC calendar day (cached per day). */
  async function day(dayStartMs: number): Promise<Match[]> {
    const iso = new Date(dayStartMs).toISOString().slice(0, 10);
    return cached(
      `day:${iso}`,
      async () => {
        const raw = await get(`/matches?dateFrom=${iso}&dateTo=${iso}`);
        return ((raw?.matches ?? []) as Raw[]).map(toMatch);
      },
      {
        waitUntil,
        ttl: (matches) => {
          const now = Date.now();
          if (matches.some((m) => LIVE.includes(m.status))) return 30;
          const soon = matches.some((m) => {
            const k = Date.parse(m.utcDate);
            return k - now < 15 * 60_000 && now - k < 3 * 3_600_000 && m.status !== "FINISHED";
          });
          if (soon) return 30;
          if (dayStartMs + DAY_MS < now - 6 * 3_600_000) return 6 * 3600; // a past day: rarely changes
          return 300;
        },
      },
    );
  }

  return {
    mode: "live",

    async matchesBetween(fromMs, toMs) {
      const first = Math.floor(fromMs / DAY_MS) * DAY_MS;
      const days: number[] = [];
      for (let d = first; d < toMs; d += DAY_MS) days.push(d);
      const lists = await Promise.all(days.map(day));
      return lists.flat().filter((m) => {
        const k = Date.parse(m.utcDate);
        return k >= fromMs && k < toMs;
      });
    },

    async match(id) {
      return cached(
        `match:${id}`,
        async () => {
          const raw = await get(`/matches/${id}`);
          return raw ? toMatchDetail(raw) : null;
        },
        {
          waitUntil,
          ttl: (m) => {
            if (!m) return 300;
            if (LIVE.includes(m.status)) return 30;
            if (m.status === "FINISHED") return 3600;
            return Date.parse(m.utcDate) - Date.now() < 15 * 60_000 ? 30 : 600;
          },
        },
      );
    },

    async standings(code) {
      const comp = findCompetition(code);
      if (!comp) return null;
      return cached(
        `standings:${comp.code}`,
        async (): Promise<Standings | null> => {
          const raw = await get(`/competitions/${comp.code}/standings`);
          if (!raw) return null;
          const tables: StandingTable[] = ((raw.standings ?? []) as Raw[])
            .filter((s) => s.type === "TOTAL")
            .map((s) => ({
              group: prettyGroup(s.group),
              rows: ((s.table ?? []) as Raw[]).map((r) => ({
                position: r.position,
                team: toTeam(r.team),
                played: r.playedGames ?? 0,
                won: r.won ?? 0,
                draw: r.draw ?? 0,
                lost: r.lost ?? 0,
                goalsFor: r.goalsFor ?? 0,
                goalsAgainst: r.goalsAgainst ?? 0,
                goalDifference: r.goalDifference ?? 0,
                points: r.points ?? 0,
                form: r.form ?? null,
              })),
            }));
          const season = raw.season?.startDate
            ? `${raw.season.startDate.slice(0, 4)}/${(raw.season.endDate ?? "").slice(2, 4)}`
            : null;
          return { competition: { ...comp, emblem: raw.competition?.emblem ?? comp.emblem }, season, tables };
        },
        { waitUntil, ttl: () => 900 },
      );
    },
  };
}

export { COMPETITIONS };
