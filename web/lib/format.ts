import type { Match } from "./api";

/** Local calendar date as YYYY-MM-DD. */
export function dateKey(d: Date): string {
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, "0");
  const day = String(d.getDate()).padStart(2, "0");
  return `${y}-${m}-${day}`;
}

export function addDays(key: string, days: number): string {
  const d = new Date(`${key}T12:00:00`);
  d.setDate(d.getDate() + days);
  return dateKey(d);
}

export function dayLabel(key: string, today = dateKey(new Date())): { top: string; bottom: string } {
  const d = new Date(`${key}T12:00:00`);
  const diff = Math.round((d.getTime() - new Date(`${today}T12:00:00`).getTime()) / 86_400_000);
  const top = diff === 0 ? "Today" : diff === -1 ? "Yesterday" : diff === 1 ? "Tomorrow" : d.toLocaleDateString(undefined, { weekday: "short" });
  return { top, bottom: d.toLocaleDateString(undefined, { day: "numeric", month: "short" }) };
}

export function kickoffTime(utc: string): string {
  return new Date(utc).toLocaleTimeString(undefined, { hour: "2-digit", minute: "2-digit" });
}

export function longDate(utc: string): string {
  return new Date(utc).toLocaleDateString(undefined, { weekday: "long", day: "numeric", month: "long", year: "numeric" });
}

export type StatusKind = "live" | "ht" | "ft" | "upcoming" | "off";

export function matchStatus(m: Match): { label: string; kind: StatusKind } {
  switch (m.status) {
    case "IN_PLAY":
      return { label: m.minute ? `${m.minute}'` : "Live", kind: "live" };
    case "PAUSED":
      return { label: "HT", kind: "ht" };
    case "FINISHED":
    case "AWARDED":
      return { label: "FT", kind: "ft" };
    case "POSTPONED":
      return { label: "Postp.", kind: "off" };
    case "SUSPENDED":
      return { label: "Susp.", kind: "off" };
    case "CANCELLED":
      return { label: "Canc.", kind: "off" };
    default:
      return { label: kickoffTime(m.utcDate), kind: "upcoming" };
  }
}

export function stageLabel(m: Match): string {
  if (m.matchday && (!m.stage || m.stage === "REGULAR_SEASON")) return `Matchday ${m.matchday}`;
  if (!m.stage) return "";
  return m.stage.replace(/_/g, " ").toLowerCase().replace(/\b\w/g, (c) => c.toUpperCase());
}
