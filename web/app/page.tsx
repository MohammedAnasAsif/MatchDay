"use client";

import { useEffect, useMemo, useRef, useState } from "react";
import { MatchList } from "@/components/MatchList";
import { Empty, ErrorState, Loading, SampleNotice } from "@/components/States";
import { endpoints, isLive, type MatchesResponse } from "@/lib/api";
import { addDays, dateKey, dayLabel } from "@/lib/format";
import { useApi } from "@/lib/useApi";

export default function MatchesPage() {
  const [today, setToday] = useState<string | null>(null);
  const [date, setDate] = useState<string | null>(null);
  const [comp, setComp] = useState<string>("ALL");
  const stripRef = useRef<HTMLDivElement>(null);

  // Dates depend on the visitor's clock, so compute them in the browser.
  useEffect(() => {
    const t = dateKey(new Date());
    setToday(t);
    setDate(t);
  }, []);

  const { data, error, loading, reload } = useApi<MatchesResponse>(date ? endpoints.matches(date) : null, (d) =>
    d.matches.some(isLive) ? 30_000 : date === today ? 60_000 : undefined,
  );

  const days = useMemo(() => (today ? Array.from({ length: 11 }, (_, i) => addDays(today, i - 3)) : []), [today]);

  useEffect(() => {
    stripRef.current?.querySelector(".date-btn.active")?.scrollIntoView({ inline: "center", block: "nearest" });
  }, [date, days]);

  const comps = useMemo(() => {
    const seen = new Map<string, string>();
    data?.matches.forEach((m) => seen.set(m.competition.code, m.competition.name));
    return [...seen];
  }, [data]);
  const shown = data?.matches.filter((m) => comp === "ALL" || m.competition.code === comp) ?? [];
  const liveCount = data?.matches.filter(isLive).length ?? 0;

  return (
    <>
      <div className="page-head">
        <div>
          <h1>Matches</h1>
          <p>
            Fixtures and results in your local time
            {liveCount > 0 && (
              <>
                {" · "}
                <span style={{ color: "var(--live)", fontWeight: 700 }}>{liveCount} live now</span>
              </>
            )}
          </p>
        </div>
      </div>

      <div className="date-strip" ref={stripRef} role="tablist" aria-label="Choose a day">
        {days.map((d) => {
          const l = dayLabel(d, today!);
          return (
            <button key={d} role="tab" aria-selected={d === date} className={`date-btn ${d === date ? "active" : ""}`} onClick={() => { setDate(d); setComp("ALL"); }}>
              <span className="top">{l.top}</span>
              <span className="bottom">{l.bottom}</span>
            </button>
          );
        })}
      </div>

      <SampleNotice mode={data?.mode} />

      {comps.length > 1 && (
        <div className="chip-row" style={{ marginBottom: 14 }}>
          {[["ALL", "All"] as const, ...comps].map(([code, name]) => (
            <button key={code} className={`chip ${comp === code ? "active" : ""}`} onClick={() => setComp(code)}>
              {name}
            </button>
          ))}
        </div>
      )}

      {error && !data ? (
        <ErrorState message={error} onRetry={reload} />
      ) : loading && !data ? (
        <Loading />
      ) : shown.length === 0 ? (
        <Empty title="No matches on this day">Try another date, or check the Leagues tab for tables.</Empty>
      ) : (
        <MatchList matches={shown} />
      )}
    </>
  );
}
