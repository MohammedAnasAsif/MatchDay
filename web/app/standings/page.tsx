"use client";

import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { Suspense } from "react";
import { Crest, Emblem } from "@/components/Crest";
import { Empty, ErrorState, Loading, SampleNotice } from "@/components/States";
import { endpoints, type StandingsResponse } from "@/lib/api";
import { useApi } from "@/lib/useApi";

export default function StandingsPage() {
  return (
    <Suspense fallback={<Loading />}>
      <StandingsView />
    </Suspense>
  );
}

function StandingsView() {
  const code = useSearchParams().get("code") ?? "PL";
  const { data, error, loading, reload } = useApi<StandingsResponse>(endpoints.standings(code));

  return (
    <>
      <p style={{ margin: "20px 0 0" }}>
        <Link href="/leagues/" className="muted">← All leagues</Link>
      </p>
      <div className="page-head">
        <div style={{ display: "flex", gap: 12, alignItems: "center" }}>
          {data && <Emblem src={data.competition.emblem} className="comp-emblem" />}
          <div>
            <h1>{data?.competition.name ?? "Table"}</h1>
            {data?.season && <p>Season {data.season}</p>}
          </div>
        </div>
      </div>
      <SampleNotice mode={data?.mode} />
      {error && !data ? (
        <ErrorState message={error} onRetry={reload} />
      ) : loading && !data ? (
        <Loading rows={10} />
      ) : !data?.tables.length ? (
        <Empty title="No table available">This competition has no standings yet (it may be a knockout stage or between seasons).</Empty>
      ) : (
        data.tables.map((t, i) => (
          <section key={i} className="card" style={{ marginBottom: 16 }}>
            {t.group && <div className="comp-head">{t.group}</div>}
            <div className="table-wrap">
              <table className="standings">
                <thead>
                  <tr>
                    <th>#</th>
                    <th className="team">Team</th>
                    <th>P</th>
                    <th className="hide-sm">W</th>
                    <th className="hide-sm">D</th>
                    <th className="hide-sm">L</th>
                    <th className="hide-sm">GF</th>
                    <th className="hide-sm">GA</th>
                    <th>GD</th>
                    <th>Pts</th>
                    <th className="hide-sm">Form</th>
                  </tr>
                </thead>
                <tbody>
                  {t.rows.map((r) => (
                    <tr key={r.team.id}>
                      <td>{r.position}</td>
                      <td className="team">
                        <div><Crest src={r.team.crest} tla={r.team.tla} />{r.team.shortName}</div>
                      </td>
                      <td>{r.played}</td>
                      <td className="hide-sm">{r.won}</td>
                      <td className="hide-sm">{r.draw}</td>
                      <td className="hide-sm">{r.lost}</td>
                      <td className="hide-sm">{r.goalsFor}</td>
                      <td className="hide-sm">{r.goalsAgainst}</td>
                      <td>{r.goalDifference > 0 ? `+${r.goalDifference}` : r.goalDifference}</td>
                      <td className="pts">{r.points}</td>
                      <td className="hide-sm">
                        <div className="form">
                          {(r.form ?? "").split(",").filter(Boolean).slice(-5).map((f, j) => (
                            <span key={j} className={f}>{f}</span>
                          ))}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>
        ))
      )}
    </>
  );
}
