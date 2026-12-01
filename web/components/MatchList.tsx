"use client";

import Link from "next/link";
import type { Match } from "@/lib/api";
import { matchStatus } from "@/lib/format";
import { Crest, Emblem } from "./Crest";

export function MatchList({ matches }: { matches: Match[] }) {
  const groups: { code: string; name: string; emblem: string | null; matches: Match[] }[] = [];
  for (const m of matches) {
    let g = groups.find((x) => x.code === m.competition.code);
    if (!g) groups.push((g = { code: m.competition.code, name: m.competition.name, emblem: m.competition.emblem, matches: [] }));
    g.matches.push(m);
  }
  return (
    <div>
      {groups.map((g) => (
        <section key={g.code} className="card comp-group" aria-label={g.name}>
          <div className="comp-head">
            <Emblem src={g.emblem} />
            <Link href={`/standings/?code=${g.code}`}>{g.name}</Link>
          </div>
          {g.matches.map((m) => (
            <MatchRow key={m.id} match={m} />
          ))}
        </section>
      ))}
    </div>
  );
}

export function MatchRow({ match: m }: { match: Match }) {
  const status = matchStatus(m);
  const live = status.kind === "live" || status.kind === "ht";
  const done = status.kind === "ft";
  const h = m.score.home, a = m.score.away;
  const result = (side: "home" | "away") => {
    if (!done || h == null || a == null || h === a) return "";
    return (side === "home" ? h > a : a > h) ? "winner" : "loser";
  };
  return (
    <Link href={`/match/?id=${m.id}`} className="match-row">
      <span className={`status ${status.kind}`}>
        {status.kind === "live" && <span className="live-dot" style={{ marginRight: 6 }} aria-hidden />}
        {status.label}
      </span>
      <span className="teams">
        <span className={`team-line ${result("home")}`}>
          <Crest src={m.home.crest} tla={m.home.tla} />
          <span className="name">{m.home.shortName}</span>
        </span>
        <span className={`team-line ${result("away")}`}>
          <Crest src={m.away.crest} tla={m.away.tla} />
          <span className="name">{m.away.shortName}</span>
        </span>
      </span>
      <span className={`scores ${live ? "live" : ""}`} aria-label={h != null ? `${h} to ${a}` : "not started"}>
        <span>{h ?? ""}</span>
        <span>{a ?? ""}</span>
      </span>
    </Link>
  );
}
