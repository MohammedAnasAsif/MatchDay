// Response shapes served to the clients. Keep in sync with shared/README.md.

export interface Env {
  /** football-data.org API key. When missing, the API serves sample data. */
  FOOTBALL_DATA_TOKEN?: string;
}

export interface Competition {
  code: string;
  name: string;
  area: string;
  emblem: string | null;
}

export interface Team {
  id: number;
  name: string;
  shortName: string;
  tla: string;
  crest: string | null;
}

export type MatchStatus =
  | "SCHEDULED"
  | "TIMED"
  | "IN_PLAY"
  | "PAUSED"
  | "FINISHED"
  | "POSTPONED"
  | "SUSPENDED"
  | "CANCELLED"
  | "AWARDED";

export interface Match {
  id: number;
  utcDate: string;
  status: MatchStatus;
  minute: number | null;
  competition: { code: string; name: string; emblem: string | null };
  matchday: number | null;
  stage: string | null;
  home: Team;
  away: Team;
  score: {
    home: number | null;
    away: number | null;
    halfTime: { home: number | null; away: number | null };
  };
}

export type Side = "home" | "away";

export type MatchEvent =
  | { type: "GOAL"; minute: number | null; team: Side; player: string; assist: string | null; detail: string | null }
  | { type: "CARD"; minute: number | null; team: Side; player: string; card: "YELLOW" | "YELLOW_RED" | "RED" }
  | { type: "SUB"; minute: number | null; team: Side; playerIn: string; playerOut: string };

export interface LineupPlayer {
  name: string;
  position: string | null;
  shirtNumber: number | null;
}

export interface TeamLineup {
  formation: string | null;
  players: LineupPlayer[];
  bench: LineupPlayer[];
}

export interface MatchDetail extends Match {
  venue: string | null;
  referee: string | null;
  events: MatchEvent[];
  /** Only present when the data provider includes lineups (usually close to kickoff). */
  lineups: { home: TeamLineup | null; away: TeamLineup | null };
}

export interface StandingRow {
  position: number;
  team: Team;
  played: number;
  won: number;
  draw: number;
  lost: number;
  goalsFor: number;
  goalsAgainst: number;
  goalDifference: number;
  points: number;
  form: string | null;
}

export interface StandingTable {
  group: string | null;
  rows: StandingRow[];
}

export interface Standings {
  competition: Competition;
  season: string | null;
  tables: StandingTable[];
}

/** Data source: either football-data.org or the built-in sample data. */
export interface DataSource {
  mode: "live" | "sample";
  /** All matches whose kickoff falls in [fromMs, toMs). */
  matchesBetween(fromMs: number, toMs: number): Promise<Match[]>;
  match(id: number): Promise<MatchDetail | null>;
  standings(code: string): Promise<Standings | null>;
}

export class HttpError extends Error {
  constructor(public status: number, message: string) {
    super(message);
  }
}
