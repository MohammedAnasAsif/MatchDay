# Shared contracts

Both clients (website and Android app) follow the two contracts below, so data
and lineups move freely between them.

## 1. API (served by `worker/`)

All endpoints are `GET`, return JSON and allow any origin (CORS `*`).

| Endpoint | Returns |
|---|---|
| `/api/competitions` | `{ competitions: Competition[] }` – the free-tier leagues |
| `/api/matches?date=YYYY-MM-DD&tz=330` | `{ date, matches: Match[] }` – matches on that **local** day. `tz` = the user's UTC offset in minutes (India = 330, London winter = 0, New York winter = -300) |
| `/api/live` | `{ matches: Match[] }` – matches currently in play or at half-time |
| `/api/matches/{id}` | `{ match: MatchDetail }` |
| `/api/competitions/{code}/standings` | `{ competition, season, tables: StandingTable[] }` |
| `/api/health` | `{ ok, mode: "live" \| "sample" }` |

```ts
type Competition = { code: string; name: string; area: string; emblem: string | null };
type Team = { id: number; name: string; shortName: string; tla: string; crest: string | null };
type MatchStatus = "SCHEDULED" | "TIMED" | "IN_PLAY" | "PAUSED" | "FINISHED"
                 | "POSTPONED" | "SUSPENDED" | "CANCELLED" | "AWARDED";
type Match = {
  id: number;
  utcDate: string;              // ISO 8601
  status: MatchStatus;
  minute: number | null;        // only while live, when the provider sends it
  competition: { code: string; name: string; emblem: string | null };
  matchday: number | null;
  stage: string | null;
  home: Team; away: Team;
  score: { home: number | null; away: number | null;
           halfTime: { home: number | null; away: number | null } };
};
type MatchEvent =
  | { type: "GOAL"; minute: number | null; team: "home" | "away"; player: string; assist: string | null; detail: string | null }
  | { type: "CARD"; minute: number | null; team: "home" | "away"; player: string; card: "YELLOW" | "YELLOW_RED" | "RED" }
  | { type: "SUB";  minute: number | null; team: "home" | "away"; playerIn: string; playerOut: string };
type LineupPlayer = { name: string; position: string | null; shirtNumber: number | null };
type TeamLineup = { formation: string | null; players: LineupPlayer[]; bench: LineupPlayer[] };
type MatchDetail = Match & {
  venue: string | null; referee: string | null; events: MatchEvent[];
  lineups: { home: TeamLineup | null; away: TeamLineup | null };  // null until the provider publishes them
};
type StandingRow = { position: number; team: Team; played: number; won: number; draw: number;
                     lost: number; goalsFor: number; goalsAgainst: number; goalDifference: number;
                     points: number; form: string | null };
type StandingTable = { group: string | null; rows: StandingRow[] };
```

## 2. Lineup format (tactics board)

```jsonc
{
  "v": 1,
  "name": "My XI",
  "formation": "4-3-3",          // id from formations.json
  "kit": "#d32f2f",              // shirt colour of your team
  "players": [                   // exactly 11, goalkeeper first
    { "n": 1, "name": "Keeper", "x": 50, "y": 6 }
  ],
  "arrows": [ { "x1": 50, "y1": 40, "x2": 70, "y2": 60 } ],
  "opp": null                    // or { "kit": "#1e88e5", "players": [ { "n": 1, "x": 50, "y": 94 } ] }
}
```

Coordinates use the same 0–100 system as `formations.json` (y = 0 is your own
goal line). Clients round them to one decimal place.

**Share links** look like `https://<website>/tactics/#l=<data>` where `<data>` is
the lineup JSON, UTF-8 encoded, then base64url-encoded without padding. The data
sits after `#`, so it never reaches a server. The website opens the lineup
directly, and the Android app offers to open these links too.
