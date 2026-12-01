"use client";

import Link from "next/link";
import { Emblem } from "@/components/Crest";
import { ErrorState, Loading } from "@/components/States";
import { endpoints, type CompetitionsResponse } from "@/lib/api";
import { useApi } from "@/lib/useApi";

export default function LeaguesPage() {
  const { data, error, loading, reload } = useApi<CompetitionsResponse>(endpoints.competitions());
  return (
    <>
      <div className="page-head">
        <div>
          <h1>Leagues</h1>
          <p>Pick a competition to see its table.</p>
        </div>
      </div>
      {error && !data ? (
        <ErrorState message={error} onRetry={reload} />
      ) : loading && !data ? (
        <Loading rows={4} />
      ) : (
        <div className="league-grid">
          {data?.competitions.map((c) => (
            <Link key={c.code} href={`/standings/?code=${c.code}`} className="card league-card">
              <Emblem src={c.emblem} className="" />
              <div>
                <strong>{c.name}</strong>
                <div className="area">{c.area}</div>
              </div>
            </Link>
          ))}
        </div>
      )}
    </>
  );
}
