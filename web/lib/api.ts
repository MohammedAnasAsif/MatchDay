import type { Competition, Match, MatchDetail, Standings } from "./generated/api-types";

export type * from "./generated/api-types";

export const API_BASE = (process.env.NEXT_PUBLIC_API_BASE || "http://localhost:8787").replace(/\/+$/, "");

export type Mode = "live" | "sample";
export interface MatchesResponse { date: string; mode: Mode; matches: Match[] }
export interface LiveResponse { mode: Mode; matches: Match[] }
export interface MatchResponse { mode: Mode; match: MatchDetail }
export interface StandingsResponse extends Standings { mode: Mode }
export interface CompetitionsResponse { competitions: Competition[] }

/** The user's UTC offset in minutes on a given local date (handles daylight saving). */
export function tzOffsetFor(date: string): number {
  return -new Date(`${date}T12:00:00`).getTimezoneOffset();
}

export const endpoints = {
  matches: (date: string) => `/api/matches?date=${date}&tz=${tzOffsetFor(date)}`,
  live: () => "/api/live",
  match: (id: string | number) => `/api/matches/${id}`,
  standings: (code: string) => `/api/competitions/${encodeURIComponent(code)}/standings`,
  competitions: () => "/api/competitions",
};

export async function apiGet<T>(path: string, signal?: AbortSignal): Promise<T> {
  let res: Response;
  try {
    res = await fetch(API_BASE + path, { signal });
  } catch (err) {
    if ((err as Error).name === "AbortError") throw err;
    throw new Error("Can't reach the Matchday Tracker API. Check your connection and try again.");
  }
  if (!res.ok) {
    let message = `Request failed (${res.status})`;
    try {
      message = ((await res.json()) as { error?: string }).error ?? message;
    } catch {
      /* not JSON */
    }
    throw new Error(message);
  }
  return res.json() as Promise<T>;
}

export const LIVE_STATUSES = new Set(["IN_PLAY", "PAUSED"]);
export const isLive = (m: Match) => LIVE_STATUSES.has(m.status);
