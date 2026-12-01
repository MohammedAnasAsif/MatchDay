// Lineup format v1 – see shared/README.md. Mirrors the Android implementation.
import formationsFile from "./generated/formations.json";
import type { TeamLineup } from "./api";

export interface FormationSlot { n: number; role: string; x: number; y: number }
export interface Formation { id: string; players: FormationSlot[] }
export interface LineupPlayer { n: number; name: string; x: number; y: number }
export interface OpponentPlayer { n: number; x: number; y: number }
export interface Arrow { x1: number; y1: number; x2: number; y2: number }
export interface Lineup {
  v: 1;
  name: string;
  formation: string;
  kit: string;
  players: LineupPlayer[];
  arrows: Arrow[];
  opp: { kit: string; players: OpponentPlayer[] } | null;
}
export interface SavedLineup { id: string; savedAt: number; lineup: Lineup }

export const FORMATIONS: Formation[] = formationsFile.formations;
export const KIT_COLORS = ["#d32f2f", "#1e88e5", "#f5f5f5", "#111827", "#fbc02d", "#43a047", "#8e24aa", "#fb8c00", "#00acc1", "#6d4c41"];

const round = (v: number) => Math.round(Math.min(100, Math.max(0, v)) * 10) / 10;

export function formationById(id: string): Formation {
  return FORMATIONS.find((f) => f.id === id) ?? FORMATIONS[0];
}

export function opponentFor(formationId: string, kit = "#1e88e5"): Lineup["opp"] {
  // Mirror the formation onto the other half: their goal is at y = 100.
  return { kit, players: formationById(formationId).players.map((p) => ({ n: p.n, x: round(100 - p.x), y: round(100 - p.y) })) };
}

export function newLineup(formationId = "4-3-3"): Lineup {
  const f = formationById(formationId);
  return {
    v: 1,
    name: "My XI",
    formation: f.id,
    kit: KIT_COLORS[0],
    players: f.players.map((p) => ({ n: p.n, name: p.role, x: p.x, y: p.y })),
    arrows: [],
    opp: null,
  };
}

/** Move players into a formation's positions, keeping their names and numbers. */
export function applyFormation(l: Lineup, formationId: string): Lineup {
  const f = formationById(formationId);
  return { ...l, formation: f.id, players: l.players.map((p, i) => ({ ...p, x: f.players[i].x, y: f.players[i].y })) };
}

/** Build a lineup from a real team sheet (match page → "Open in tactics board"). */
export function lineupFromTeamSheet(teamName: string, sheet: TeamLineup, kit = KIT_COLORS[0]): Lineup {
  const f = FORMATIONS.find((x) => x.id === sheet.formation) ?? formationById("4-3-3");
  const players = f.players.map((slot, i) => {
    const p = sheet.players[i];
    return { n: p?.shirtNumber ?? slot.n, name: p ? shortName(p.name) : slot.role, x: slot.x, y: slot.y };
  });
  return { v: 1, name: teamName, formation: f.id, kit, players, arrows: [], opp: null };
}

export function shortName(full: string): string {
  const parts = full.trim().split(/\s+/);
  return parts.length > 1 ? parts.slice(1).join(" ") : full;
}

/* ---------- share links ---------- */

function toBase64Url(text: string): string {
  const bytes = new TextEncoder().encode(text);
  let bin = "";
  bytes.forEach((b) => (bin += String.fromCharCode(b)));
  return btoa(bin).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function fromBase64Url(data: string): string {
  const b64 = data.replace(/-/g, "+").replace(/_/g, "/").padEnd(Math.ceil(data.length / 4) * 4, "=");
  const bin = atob(b64);
  return new TextDecoder().decode(Uint8Array.from(bin, (c) => c.charCodeAt(0)));
}

export function encodeLineup(l: Lineup): string {
  return toBase64Url(JSON.stringify(normalise(l)));
}

/** Parses untrusted data (from a link or storage). Returns null if it isn't a valid lineup. */
export function decodeLineup(data: string): Lineup | null {
  try {
    return validate(JSON.parse(fromBase64Url(data)));
  } catch {
    return null;
  }
}

export function shareUrl(l: Lineup): string {
  const site = (process.env.NEXT_PUBLIC_SITE_URL || window.location.origin).replace(/\/+$/, "");
  return `${site}/tactics/#l=${encodeLineup(l)}`;
}

const isColor = (c: unknown): c is string => typeof c === "string" && /^#[0-9a-fA-F]{6}$/.test(c);
const num = (v: unknown, fallback = 0) => (typeof v === "number" && Number.isFinite(v) ? v : fallback);

export function validate(raw: unknown): Lineup | null {
  if (!raw || typeof raw !== "object") return null;
  const r = raw as Record<string, unknown>;
  if (r.v !== 1 || !Array.isArray(r.players) || r.players.length !== 11) return null;
  const players = (r.players as Record<string, unknown>[]).map((p, i) => ({
    n: Math.max(0, Math.min(99, Math.round(num(p?.n, i + 1)))),
    name: String(p?.name ?? "").slice(0, 24),
    x: round(num(p?.x, 50)),
    y: round(num(p?.y, 50)),
  }));
  const arrows = (Array.isArray(r.arrows) ? r.arrows : []).slice(0, 50).map((a: Record<string, unknown>) => ({
    x1: round(num(a?.x1)), y1: round(num(a?.y1)), x2: round(num(a?.x2)), y2: round(num(a?.y2)),
  }));
  let opp: Lineup["opp"] = null;
  const o = r.opp as Record<string, unknown> | null;
  if (o && Array.isArray(o.players) && o.players.length === 11) {
    opp = {
      kit: isColor(o.kit) ? o.kit : "#1e88e5",
      players: (o.players as Record<string, unknown>[]).map((p, i) => ({
        n: Math.max(0, Math.min(99, Math.round(num(p?.n, i + 1)))), x: round(num(p?.x, 50)), y: round(num(p?.y, 50)),
      })),
    };
  }
  return {
    v: 1,
    name: String(r.name ?? "My XI").slice(0, 40) || "My XI",
    formation: FORMATIONS.some((f) => f.id === r.formation) ? (r.formation as string) : "custom",
    kit: isColor(r.kit) ? r.kit : KIT_COLORS[0],
    players,
    arrows,
    opp,
  };
}

function normalise(l: Lineup): Lineup {
  return validate(l) ?? newLineup();
}

/* ---------- saved lineups (this browser only) ---------- */

const STORAGE_KEY = "matchday.lineups.v1";

export function loadSaved(): SavedLineup[] {
  try {
    const raw = JSON.parse(localStorage.getItem(STORAGE_KEY) ?? "[]") as SavedLineup[];
    return raw
      .map((s) => ({ id: String(s.id), savedAt: num(s.savedAt), lineup: validate(s.lineup) }))
      .filter((s): s is SavedLineup => !!s.lineup)
      .sort((a, b) => b.savedAt - a.savedAt);
  } catch {
    return [];
  }
}

function writeSaved(list: SavedLineup[]): boolean {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(list));
    return true;
  } catch {
    return false;
  }
}

export function saveLineup(lineup: Lineup, id?: string): SavedLineup | null {
  const list = loadSaved();
  const entry: SavedLineup = { id: id ?? crypto.randomUUID(), savedAt: Date.now(), lineup: normalise(lineup) };
  const next = [entry, ...list.filter((s) => s.id !== entry.id)];
  return writeSaved(next) ? entry : null;
}

export function deleteSaved(id: string): void {
  writeSaved(loadSaved().filter((s) => s.id !== id));
}
