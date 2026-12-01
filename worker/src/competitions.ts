import type { Competition } from "./types.ts";

/** The competitions included in football-data.org's free tier. */
export const COMPETITIONS: Competition[] = [
  { code: "PL", name: "Premier League", area: "England" },
  { code: "PD", name: "La Liga", area: "Spain" },
  { code: "SA", name: "Serie A", area: "Italy" },
  { code: "BL1", name: "Bundesliga", area: "Germany" },
  { code: "FL1", name: "Ligue 1", area: "France" },
  { code: "CL", name: "UEFA Champions League", area: "Europe" },
  { code: "DED", name: "Eredivisie", area: "Netherlands" },
  { code: "PPL", name: "Primeira Liga", area: "Portugal" },
  { code: "ELC", name: "Championship", area: "England" },
  { code: "BSA", name: "Brasileirão Série A", area: "Brazil" },
  { code: "EC", name: "European Championship", area: "Europe" },
  { code: "WC", name: "FIFA World Cup", area: "World" },
].map((c) => ({ ...c, emblem: `https://crests.football-data.org/${c.code}.png` }));

/** Display order used when grouping matches by competition. */
export const COMPETITION_ORDER = new Map(COMPETITIONS.map((c, i) => [c.code, i]));

export function findCompetition(code: string): Competition | undefined {
  return COMPETITIONS.find((c) => c.code === code.toUpperCase());
}
