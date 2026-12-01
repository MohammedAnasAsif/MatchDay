"use client";

import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { Suspense } from "react";
import { Crest, Emblem } from "@/components/Crest";
import { ErrorState, Loading, SampleNotice } from "@/components/States";
import { endpoints, isLive, type MatchDetail, type MatchEvent, type MatchResponse, type TeamLineup } from "@/lib/api";
import { kickoffTime, longDate, matchStatus, stageLabel } from "@/lib/format";
import { encodeLineup, KIT_COLORS, lineupFromTeamSheet } from "@/lib/lineup";
import { useApi } from "@/lib/useApi";

export default function MatchPage() {
  return (
    <Suspense fallback={<Loading rows={3} />}>
      <MatchView />
    </Suspense>
  );
}

function MatchView() {
  const id = useSearchParams().get("id");
  const { data, error, loading, reload } = useApi<MatchResponse>(id ? endpoints.match(id) : null, (d) => {
    const m = d.match;
    if (isLive(m)) return 20_000;
    if (m.status !== "FINISHED" && Date.parse(m.utcDate) - Date.now() < 30 * 60_000) return 60_000;
    return undefined;
  });

  if (!id) return <ErrorState message="No match selected." />;
  if (error && !data) return <ErrorState message={error} onRetry={reload} />;
  if (loading && !data) return <Loading rows={4} />;
  if (!data) return null;
  const m = data.match;

  return (
    <>
      <p style={{ margin: "20px 0 12px" }}>
        <Link href="/" className="muted">← All matches</Link>
      </p>
      <SampleNotice mode={data.mode} />
      <Hero m={m} />
      <Timeline m={m} />
      <Lineups m={m} />
      <h2 className="section-title">Match info</h2>
      <div className="info-grid">
        <Info label="Kick-off" value={`${longDate(m.utcDate)}, ${kickoffTime(m.utcDate)}`} />
        {m.venue && <Info label="Venue" value={m.venue} />}
        {m.referee && <Info label="Referee" value={m.referee} />}
        <Info label="Competition" value={[m.competition.name, stageLabel(m)].filter(Boolean).join(" · ")} />
      </div>
    </>
  );
}

function Hero({ m }: { m: MatchDetail }) {
  const s = matchStatus(m);
  const live = s.kind === "live" || s.kind === "ht";
  const started = m.score.home != null;
  return (
    <section className="card match-hero">
      <div className="meta">
        <Emblem src={m.competition.emblem} />
        <Link href={`/standings/?code=${m.competition.code}`}>{m.competition.name}</Link>
        {stageLabel(m) && <span>· {stageLabel(m)}</span>}
      </div>
      <div className="hero-grid">
        <div className="hero-team"><Crest src={m.home.crest} tla={m.home.tla} size={64} />{m.home.shortName}</div>
        <div>
          <div className={`hero-score ${live ? "live" : ""}`}>{started ? `${m.score.home} – ${m.score.away}` : "vs"}</div>
        </div>
        <div className="hero-team"><Crest src={m.away.crest} tla={m.away.tla} size={64} />{m.away.shortName}</div>
      </div>
      <span className={`hero-status ${s.kind}`}>
        {s.kind === "live" && <span className="live-dot" aria-hidden />}
        {s.kind === "live" ? `Live · ${s.label}` : s.kind === "ht" ? "Half-time" : s.kind === "ft" ? "Full-time" : s.kind === "upcoming" ? `Kick-off ${s.label}` : s.label}
      </span>
      {m.score.halfTime.home != null && s.kind !== "ht" && (
        <div className="muted" style={{ fontSize: 13, marginTop: 8 }}>HT {m.score.halfTime.home} – {m.score.halfTime.away}</div>
      )}
    </section>
  );
}

function EventLine({ e }: { e: MatchEvent }) {
  if (e.type === "GOAL") {
    return (
      <>
        <span className="who"><span className="ev-icon" aria-label="Goal">⚽</span>{e.player}</span>
        {(e.assist || e.detail) && <div className="sub">{[e.detail, e.assist && `Assist: ${e.assist}`].filter(Boolean).join(" · ")}</div>}
      </>
    );
  }
  if (e.type === "CARD") {
    const color = e.card === "YELLOW" ? "#f5c518" : "#e53935";
    return (
      <span className="who">
        <span className="card-icon" style={{ background: color }} aria-label={e.card === "YELLOW" ? "Yellow card" : "Red card"} />
        {e.player}
      </span>
    );
  }
  return (
    <>
      <span className="who"><span className="ev-icon" style={{ color: "var(--accent)" }} aria-label="Substitution">⇄</span>{e.playerIn}</span>
      <div className="sub">Off: {e.playerOut}</div>
    </>
  );
}

function Timeline({ m }: { m: MatchDetail }) {
  if (m.score.home == null) return null;
  return (
    <>
      <h2 className="section-title">Timeline</h2>
      {m.events.length === 0 ? (
        <div className="card empty" style={{ padding: 24 }}>No events yet.</div>
      ) : (
        <div className="card timeline">
          {m.events.map((e, i) => (
            <div className="event" key={i}>
              <div className="home-side">{e.team === "home" && <EventLine e={e} />}</div>
              <div className="min">{e.minute != null ? `${e.minute}'` : ""}</div>
              <div>{e.team === "away" && <EventLine e={e} />}</div>
            </div>
          ))}
        </div>
      )}
    </>
  );
}

function Lineups({ m }: { m: MatchDetail }) {
  if (!m.lineups.home && !m.lineups.away) return null;
  return (
    <>
      <h2 className="section-title">Lineups</h2>
      <div className="lineups">
        <LineupCol name={m.home.shortName} sheet={m.lineups.home} kit={KIT_COLORS[0]} />
        <LineupCol name={m.away.shortName} sheet={m.lineups.away} kit={KIT_COLORS[1]} />
      </div>
    </>
  );
}

function LineupCol({ name, sheet, kit }: { name: string; sheet: TeamLineup | null; kit: string }) {
  if (!sheet) return <div className="card lineup-col muted">Not announced yet</div>;
  return (
    <div className="card lineup-col">
      <h3>{name}</h3>
      {sheet.formation && <div className="muted" style={{ fontSize: 13 }}>{sheet.formation}</div>}
      <ol>
        {sheet.players.map((p, i) => (
          <li key={i}><span className="num">{p.shirtNumber ?? ""}</span>{p.name}</li>
        ))}
      </ol>
      {sheet.players.length >= 11 && (
        <Link className="btn small" href={`/tactics/#l=${encodeLineup(lineupFromTeamSheet(name, sheet, kit))}`}>
          Open in tactics board
        </Link>
      )}
    </div>
  );
}

function Info({ label, value }: { label: string; value: string }) {
  return (
    <div className="card">
      <div className="label">{label}</div>
      <div>{value}</div>
    </div>
  );
}
