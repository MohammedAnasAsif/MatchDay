"use client";

import Link from "next/link";
import { MatchList } from "@/components/MatchList";
import { Empty, ErrorState, Loading, SampleNotice } from "@/components/States";
import { endpoints, type LiveResponse } from "@/lib/api";
import { useApi } from "@/lib/useApi";

export default function LivePage() {
  const { data, error, loading, reload } = useApi<LiveResponse>(endpoints.live(), 20_000);
  return (
    <>
      <div className="page-head">
        <div>
          <h1>Live scores</h1>
          <p>Updates automatically while this page is open.</p>
        </div>
      </div>
      <SampleNotice mode={data?.mode} />
      {error && !data ? (
        <ErrorState message={error} onRetry={reload} />
      ) : loading && !data ? (
        <Loading rows={4} />
      ) : !data?.matches.length ? (
        <Empty title="No matches in play right now">
          See today&apos;s <Link href="/" style={{ textDecoration: "underline" }}>fixtures</Link> for upcoming kickoffs.
        </Empty>
      ) : (
        <MatchList matches={data.matches} />
      )}
    </>
  );
}
