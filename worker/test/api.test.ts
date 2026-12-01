import assert from "node:assert/strict";
import { test } from "node:test";
import { cached, clearMemoryCache } from "../src/cache.ts";
import { toMatchDetail } from "../src/footballData.ts";
import { handle } from "../src/index.ts";

const env = {}; // no token -> sample data

async function get(path: string) {
  const res = await handle(new Request(`http://test${path}`), env);
  return { status: res.status, body: (await res.json()) as any, headers: res.headers };
}

test("health reports sample mode without a key", async () => {
  const { status, body } = await get("/api/health");
  assert.equal(status, 200);
  assert.equal(body.mode, "sample");
});

test("matches for a local day stay within that day", async () => {
  const { status, body, headers } = await get("/api/matches?date=2026-12-05&tz=330");
  assert.equal(status, 200);
  assert.equal(headers.get("access-control-allow-origin"), "*");
  assert.ok(body.matches.length > 0);
  const from = Date.parse("2026-12-05T00:00:00Z") - 330 * 60_000;
  for (const m of body.matches) {
    const k = Date.parse(m.utcDate);
    assert.ok(k >= from && k < from + 86_400_000, `kickoff ${m.utcDate} outside local day`);
  }
});

test("rejects bad parameters", async () => {
  assert.equal((await get("/api/matches?date=05-12-2026")).status, 400);
  assert.equal((await get("/api/matches?date=2026-12-05&tz=9999")).status, 400);
  assert.equal((await get("/api/nope")).status, 404);
});

test("there is always at least one live sample match, and its details load", async () => {
  const live = await get("/api/live");
  assert.equal(live.status, 200);
  assert.ok(live.body.matches.length >= 1);
  const m = live.body.matches[0];
  assert.ok(["IN_PLAY", "PAUSED"].includes(m.status));
  const detail = await get(`/api/matches/${m.id}`);
  assert.equal(detail.status, 200);
  assert.equal(detail.body.match.id, m.id);
  const goals = detail.body.match.events.filter((e: any) => e.type === "GOAL");
  assert.equal(goals.filter((g: any) => g.team === "home").length, m.score.home);
  assert.equal(goals.filter((g: any) => g.team === "away").length, m.score.away);
});

test("every listed match can be opened", async () => {
  const { body } = await get("/api/matches?date=2026-12-02&tz=0");
  for (const m of body.matches) {
    const d = await get(`/api/matches/${m.id}`);
    assert.equal(d.status, 200, `match ${m.id}`);
  }
  assert.equal((await get("/api/matches/123")).status, 404);
});

test("standings are sorted by points", async () => {
  const { status, body } = await get("/api/competitions/pl/standings");
  assert.equal(status, 200);
  const rows = body.tables[0].rows;
  assert.equal(rows.length, 8);
  for (let i = 1; i < rows.length; i++) assert.ok(rows[i - 1].points >= rows[i].points);
  assert.equal((await get("/api/competitions/XYZ/standings")).status, 404);
});

test("football-data.org match is normalised", () => {
  const d = toMatchDetail({
    id: 1,
    utcDate: "2026-12-01T20:00:00Z",
    status: "IN_PLAY",
    minute: 67,
    competition: { code: "PL", name: "Premier League", emblem: "x.png" },
    homeTeam: { id: 57, name: "Arsenal FC", shortName: "Arsenal", tla: "ARS", crest: "a.svg", formation: "4-3-3",
      lineup: [{ name: "David Raya", position: "Goalkeeper", shirtNumber: 22 }], bench: [] },
    awayTeam: { id: 61, name: "Chelsea FC", shortName: "Chelsea", tla: "CHE", crest: "c.svg" },
    score: { fullTime: { home: 1, away: 1 }, halfTime: { home: 1, away: 0 } },
    goals: [
      { minute: 12, type: "REGULAR", team: { id: 57 }, scorer: { name: "Saka" }, assist: { name: "Ødegaard" } },
      { minute: 55, type: "PENALTY", team: { id: 61 }, scorer: { name: "Palmer" }, assist: null },
    ],
    bookings: [{ minute: 30, team: { id: 61 }, player: { name: "Caicedo" }, card: "YELLOW" }],
    substitutions: [],
    referees: [{ name: "M. Oliver", type: "REFEREE" }],
    venue: "Emirates Stadium",
  });
  assert.equal(d.minute, 67);
  assert.deepEqual(d.score, { home: 1, away: 1, halfTime: { home: 1, away: 0 } });
  assert.deepEqual(d.events.map((e) => [e.type, e.team, e.minute]), [["GOAL", "home", 12], ["CARD", "away", 30], ["GOAL", "away", 55]]);
  assert.equal((d.events[2] as any).detail, "Penalty");
  assert.equal(d.referee, "M. Oliver");
  assert.equal(d.lineups.home?.players[0].shirtNumber, 22);
  assert.equal(d.lineups.away, null);
});

test("cache serves stale data when a refresh fails", async () => {
  clearMemoryCache();
  let calls = 0;
  const opts = { ttl: () => 0 }; // always stale -> always tries to refresh
  assert.equal(await cached("k", async () => ++calls, opts), 1);
  const value = await cached("k", async () => { throw new Error("rate limited"); }, opts);
  assert.equal(value, 1);
});
