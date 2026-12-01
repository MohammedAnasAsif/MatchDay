// Built-in sample data, used when no football-data.org key is configured.
// Everything is generated deterministically from the date, so the same match
// always has the same teams, scorers and score. Match status and minute follow
// the real clock, and two "rolling" matches are always in progress on the
// current day so the live screens have something to show.

import { COMPETITIONS, findCompetition } from "./competitions.ts";
import type {
  DataSource,
  LineupPlayer,
  Match,
  MatchDetail,
  MatchEvent,
  MatchStatus,
  Side,
  Standings,
  Team,
  TeamLineup,
} from "./types.ts";

const DAY_MS = 86_400_000;
const ROLLING_BLOCK_MS = 100 * 60_000; // shorter than a match, so one is always in play
const ROLLING_ID_BASE = 900_000_000;

const CLUBS: Record<string, [string, string, string][]> = {
  PL: [
    ["Arsenal FC", "Arsenal", "ARS"], ["Chelsea FC", "Chelsea", "CHE"], ["Liverpool FC", "Liverpool", "LIV"],
    ["Manchester City FC", "Man City", "MCI"], ["Manchester United FC", "Man United", "MUN"],
    ["Tottenham Hotspur FC", "Tottenham", "TOT"], ["Newcastle United FC", "Newcastle", "NEW"], ["Aston Villa FC", "Aston Villa", "AVL"],
  ],
  PD: [
    ["Real Madrid CF", "Real Madrid", "RMA"], ["FC Barcelona", "Barça", "FCB"], ["Club Atlético de Madrid", "Atleti", "ATM"],
    ["Sevilla FC", "Sevilla", "SEV"], ["Real Sociedad", "Real Sociedad", "RSO"], ["Villarreal CF", "Villarreal", "VIL"],
    ["Real Betis Balompié", "Real Betis", "BET"], ["Athletic Club", "Athletic", "ATH"],
  ],
  SA: [
    ["FC Internazionale Milano", "Inter", "INT"], ["AC Milan", "Milan", "MIL"], ["Juventus FC", "Juventus", "JUV"],
    ["SSC Napoli", "Napoli", "NAP"], ["AS Roma", "Roma", "ROM"], ["SS Lazio", "Lazio", "LAZ"],
    ["Atalanta BC", "Atalanta", "ATA"], ["ACF Fiorentina", "Fiorentina", "FIO"],
  ],
  BL1: [
    ["FC Bayern München", "Bayern", "BAY"], ["Borussia Dortmund", "Dortmund", "BVB"], ["RB Leipzig", "Leipzig", "RBL"],
    ["Bayer 04 Leverkusen", "Leverkusen", "B04"], ["Eintracht Frankfurt", "Frankfurt", "SGE"], ["VfB Stuttgart", "Stuttgart", "VFB"],
    ["SC Freiburg", "Freiburg", "SCF"], ["VfL Wolfsburg", "Wolfsburg", "WOB"],
  ],
  FL1: [
    ["Paris Saint-Germain FC", "PSG", "PSG"], ["Olympique de Marseille", "Marseille", "OM"], ["Olympique Lyonnais", "Lyon", "OL"],
    ["AS Monaco FC", "Monaco", "ASM"], ["Lille OSC", "Lille", "LIL"], ["OGC Nice", "Nice", "NIC"],
    ["Racing Club de Lens", "Lens", "RCL"], ["Stade Rennais FC", "Rennes", "REN"],
  ],
};
const LEAGUES = Object.keys(CLUBS);

const FIRST = "ABCDEFGHJKLMNOPRSTVW";
const SURNAMES = [
  "Silva", "Müller", "García", "Rossi", "Martin", "Smith", "Jensen", "Novak", "Costa", "Fernández", "Bianchi", "Dubois",
  "Kovač", "Okafor", "Mendes", "Yilmaz", "Andersen", "Moreau", "Romero", "Schmidt", "Taylor", "Ricci", "Lopes", "Petrović",
  "Diallo", "Hansen", "Vidal", "Bakker", "Kane", "Torres", "Ward", "Nunes", "Fischer", "Laurent", "Mensah", "Herrera",
];
const POSITIONS = ["Goalkeeper", "Defence", "Defence", "Defence", "Defence", "Midfield", "Midfield", "Midfield", "Offence", "Offence", "Offence"];
const KICKOFF_SLOTS_UTC = [11.5, 14, 16.5, 19, 20];
const VENUES: Record<string, string> = {
  ARS: "Emirates Stadium", CHE: "Stamford Bridge", LIV: "Anfield", MCI: "Etihad Stadium", MUN: "Old Trafford",
  RMA: "Santiago Bernabéu", FCB: "Spotify Camp Nou", INT: "San Siro", MIL: "San Siro", BAY: "Allianz Arena",
  BVB: "Signal Iduna Park", PSG: "Parc des Princes", JUV: "Allianz Stadium", NAP: "Stadio Diego Armando Maradona",
};

/* ---------- deterministic randomness ---------- */

function hash(s: string): number {
  let h = 2166136261;
  for (let i = 0; i < s.length; i++) h = Math.imul(h ^ s.charCodeAt(i), 16777619);
  return h >>> 0;
}

function rng(seed: string) {
  let a = hash(seed);
  const next = () => {
    a = (a + 0x6d2b79f5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
  return {
    next,
    int: (min: number, max: number) => min + Math.floor(next() * (max - min + 1)),
    pick: <T>(arr: T[]): T => arr[Math.floor(next() * arr.length)],
    shuffle: <T>(arr: T[]): T[] => {
      const a2 = [...arr];
      for (let i = a2.length - 1; i > 0; i--) {
        const j = Math.floor(next() * (i + 1));
        [a2[i], a2[j]] = [a2[j], a2[i]];
      }
      return a2;
    },
  };
}

function goalsFromRng(r: ReturnType<typeof rng>): number {
  const x = r.next();
  return x < 0.25 ? 0 : x < 0.6 ? 1 : x < 0.83 ? 2 : x < 0.95 ? 3 : 4;
}

/* ---------- teams and squads ---------- */

function team(league: string, index: number): Team {
  const [name, shortName, tla] = CLUBS[league][index];
  return { id: 10_000 + LEAGUES.indexOf(league) * 100 + index, name, shortName, tla, crest: null };
}

function squad(t: Team): string[] {
  const r = rng(`squad:${t.id}`);
  const used = new Set<string>();
  const names: string[] = [];
  while (names.length < 16) {
    const n = `${r.pick(FIRST.split(""))}. ${r.pick(SURNAMES)}`;
    if (!used.has(n)) {
      used.add(n);
      names.push(n);
    }
  }
  return names;
}

/* ---------- match generation ---------- */

interface Plan {
  id: number;
  kickoff: number;
  league: string;
  home: Team;
  away: Team;
  matchday: number;
  /** Full-match timeline, before filtering by the current minute. */
  events: MatchEvent[];
}

function planEvents(id: number, home: Team, away: Team): MatchEvent[] {
  const r = rng(`events:${id}`);
  const events: MatchEvent[] = [];
  const squads = { home: squad(home), away: squad(away) };
  for (const side of ["home", "away"] as Side[]) {
    const sq = squads[side];
    const n = goalsFromRng(r);
    for (let i = 0; i < n; i++) {
      const scorer = sq[r.int(5, 10)];
      const assist = r.next() < 0.65 ? sq[r.int(2, 10)] : null;
      const detail = r.next() < 0.12 ? "Penalty" : null;
      events.push({ type: "GOAL", minute: r.int(3, 90), team: side, player: scorer, assist: assist === scorer ? null : assist, detail });
    }
    const cards = r.int(0, 3);
    for (let i = 0; i < cards; i++) {
      events.push({ type: "CARD", minute: r.int(10, 90), team: side, player: sq[r.int(1, 10)], card: r.next() < 0.07 ? "RED" : "YELLOW" });
    }
    for (let i = 0; i < 3; i++) {
      events.push({ type: "SUB", minute: r.int(55, 85), team: side, playerOut: sq[r.int(5, 10)], playerIn: sq[11 + i] });
    }
  }
  return events.sort((a, b) => (a.minute ?? 0) - (b.minute ?? 0));
}

function plansForDay(dayStart: number): Plan[] {
  const dayIndex = Math.floor(dayStart / DAY_MS);
  const r = rng(`day:${dayIndex}`);
  const weekday = new Date(dayStart).getUTCDay();
  const plans: Plan[] = [];
  let n = 0;

  const add = (league: string, home: Team, away: Team, kickoff: number) => {
    const id = dayIndex * 100 + n++;
    plans.push({ id, kickoff, league, home, away, matchday: (dayIndex % 34) + 1, events: planEvents(id, home, away) });
  };

  const leagues = weekday === 2 || weekday === 3 ? ["CL", ...r.shuffle(LEAGUES).slice(0, 1)] : r.shuffle(LEAGUES).slice(0, 3);
  for (const league of leagues) {
    if (league === "CL") {
      // Champions League nights: top clubs from different leagues, evening kickoffs.
      const pool = r.shuffle(LEAGUES.flatMap((l) => [0, 1, 2].map((i) => team(l, i))));
      for (let i = 0; i < 4; i++) add("CL", pool[i * 2], pool[i * 2 + 1], dayStart + (i < 2 ? 17.75 : 20) * 3_600_000);
      continue;
    }
    const order = r.shuffle([...Array(8).keys()]);
    const count = r.int(2, 4);
    for (let i = 0; i < count; i++) {
      add(league, team(league, order[i * 2]), team(league, order[i * 2 + 1]), dayStart + r.pick(KICKOFF_SLOTS_UTC) * 3_600_000);
    }
  }
  return plans;
}

function rollingPlan(block: number, j: number): Plan {
  const league = j === 0 ? "PL" : "PD";
  const r = rng(`rolling:${block}:${j}`);
  const order = r.shuffle([...Array(8).keys()]);
  const id = ROLLING_ID_BASE + block * 10 + j;
  const home = team(league, order[0]);
  const away = team(league, order[1]);
  const kickoff = block * ROLLING_BLOCK_MS - j * 50 * 60_000;
  return { id, kickoff, league, home, away, matchday: (block % 34) + 1, events: planEvents(id, home, away) };
}

/** Game clock: 45 min first half, 15 min break, 45 min second half, a few minutes of stoppage. */
function clock(kickoff: number, now: number): { status: MatchStatus; minute: number | null; played: number } {
  const elapsed = (now - kickoff) / 60_000;
  if (elapsed < 0) return { status: "TIMED", minute: null, played: 0 };
  if (elapsed < 47) return { status: "IN_PLAY", minute: Math.max(1, Math.ceil(Math.min(elapsed, 45))), played: Math.min(elapsed, 45) };
  if (elapsed < 62) return { status: "PAUSED", minute: 45, played: 45 };
  if (elapsed < 111) {
    const m = Math.min(90, Math.ceil(elapsed - 17));
    return { status: "IN_PLAY", minute: m, played: m };
  }
  return { status: "FINISHED", minute: null, played: 90 };
}

function render(p: Plan, now: number): MatchDetail {
  const { status, minute, played } = clock(p.kickoff, now);
  const events = p.events.filter((e) => (e.minute ?? 0) <= played);
  const goals = events.filter((e) => e.type === "GOAL");
  const count = (side: Side, upTo = 999) => goals.filter((g) => g.team === side && (g.minute ?? 0) <= upTo).length;
  const started = status !== "TIMED";
  const comp = findCompetition(p.league)!;
  const lineupsOut = p.kickoff - now < 60 * 60_000; // published an hour before kickoff, like the real data
  return {
    id: p.id,
    utcDate: new Date(p.kickoff).toISOString(),
    status,
    minute,
    competition: { code: comp.code, name: comp.name, emblem: comp.emblem },
    matchday: p.league === "CL" ? null : p.matchday,
    stage: p.league === "CL" ? "LEAGUE_STAGE" : "REGULAR_SEASON",
    home: p.home,
    away: p.away,
    score: {
      home: started ? count("home") : null,
      away: started ? count("away") : null,
      halfTime: {
        home: played >= 45 ? count("home", 45) : null,
        away: played >= 45 ? count("away", 45) : null,
      },
    },
    venue: VENUES[p.home.tla] ?? `${p.home.shortName} Stadium`,
    referee: `${rng(`ref:${p.id}`).pick(FIRST.split(""))}. ${rng(`ref2:${p.id}`).pick(SURNAMES)}`,
    events,
    lineups: lineupsOut ? { home: lineup(p.home), away: lineup(p.away) } : { home: null, away: null },
  };
}

function lineup(t: Team): TeamLineup {
  const sq = squad(t);
  const numbers = [1, 2, 5, 4, 3, 8, 6, 10, 7, 9, 11, 12, 14, 15, 16, 17];
  const players: LineupPlayer[] = sq.slice(0, 11).map((name, i) => ({ name, position: POSITIONS[i], shirtNumber: numbers[i] }));
  const bench: LineupPlayer[] = sq.slice(11).map((name, i) => ({ name, position: null, shirtNumber: numbers[11 + i] }));
  return { formation: "4-3-3", players, bench };
}

function toMatch(d: MatchDetail): Match {
  const { venue: _v, referee: _r, events: _e, lineups: _l, ...m } = d;
  return m;
}

/* ---------- standings ---------- */

function sampleStandings(code: string): Standings | null {
  const comp = findCompetition(code);
  if (!comp) return null;
  const leagueTeams =
    code === "CL"
      ? LEAGUES.flatMap((l) => [0, 1].map((i) => team(l, i)))
      : CLUBS[code]
        ? CLUBS[code].map((_, i) => team(code, i))
        : [];
  const weekIndex = Math.floor(Date.now() / (7 * DAY_MS));
  const r = rng(`table:${code}:${weekIndex}`);
  const played = code === "CL" ? 6 : 14;
  const rows = leagueTeams.map((t) => {
    const won = r.int(0, played);
    const draw = r.int(0, played - won);
    const lost = played - won - draw;
    const goalsFor = won * 2 + draw + r.int(0, 6);
    const goalsAgainst = lost * 2 + draw + r.int(0, 5);
    const form = Array.from({ length: 5 }, () => r.pick(["W", "W", "D", "L"])).join(",");
    return { position: 0, team: t, played, won, draw, lost, goalsFor, goalsAgainst, goalDifference: goalsFor - goalsAgainst, points: won * 3 + draw, form };
  });
  rows.sort((a, b) => b.points - a.points || b.goalDifference - a.goalDifference || b.goalsFor - a.goalsFor);
  rows.forEach((row, i) => (row.position = i + 1));
  const year = new Date().getUTCFullYear();
  const startYear = new Date().getUTCMonth() >= 6 ? year : year - 1;
  return { competition: comp, season: `${startYear}/${String(startYear + 1).slice(2)}`, tables: rows.length ? [{ group: null, rows }] : [] };
}

/* ---------- data source ---------- */

export function createSampleSource(clock: () => number = Date.now): DataSource {
  return {
    mode: "sample",

    async matchesBetween(fromMs, toMs) {
      const now = clock();
      const plans: Plan[] = [];
      for (let d = Math.floor(fromMs / DAY_MS) * DAY_MS; d < toMs; d += DAY_MS) plans.push(...plansForDay(d));
      // Rolling live matches: this block's pair plus the previous block's pair (they may still be finishing).
      const block = Math.floor(now / ROLLING_BLOCK_MS);
      plans.push(rollingPlan(block, 0), rollingPlan(block, 1), rollingPlan(block - 1, 0), rollingPlan(block - 1, 1));
      return plans
        .filter((p) => p.kickoff >= fromMs && p.kickoff < toMs)
        .map((p) => toMatch(render(p, now)))
        .sort((a, b) => a.utcDate.localeCompare(b.utcDate));
    },

    async match(id) {
      const now = clock();
      let plan: Plan | undefined;
      if (id >= ROLLING_ID_BASE) {
        const rest = id - ROLLING_ID_BASE;
        plan = rollingPlan(Math.floor(rest / 10), rest % 10);
        if (plan.id !== id) plan = undefined;
      } else {
        const dayIndex = Math.floor(id / 100);
        plan = plansForDay(dayIndex * DAY_MS).find((p) => p.id === id);
      }
      return plan ? render(plan, now) : null;
    },

    async standings(code) {
      return sampleStandings(code);
    },
  };
}

export const SAMPLE_COMPETITIONS = COMPETITIONS;
