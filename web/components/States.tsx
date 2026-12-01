"use client";

export function Loading({ rows = 6 }: { rows?: number }) {
  return (
    <div className="card" style={{ padding: 14, display: "grid", gap: 12 }} aria-busy="true" aria-label="Loading">
      {Array.from({ length: rows }, (_, i) => (
        <div key={i} className="skeleton" style={{ height: 38 }} />
      ))}
    </div>
  );
}

export function ErrorState({ message, onRetry }: { message: string; onRetry?: () => void }) {
  return (
    <div className="card error-box" role="alert">
      <strong>Couldn&apos;t load this</strong>
      <span>{message}</span>
      {onRetry && (
        <div style={{ marginTop: 14 }}>
          <button className="btn" onClick={onRetry}>Try again</button>
        </div>
      )}
    </div>
  );
}

export function Empty({ title, children }: { title: string; children?: React.ReactNode }) {
  return (
    <div className="card empty">
      <strong style={{ display: "block", color: "var(--text)", marginBottom: 6 }}>{title}</strong>
      {children}
    </div>
  );
}

export function SampleNotice({ mode }: { mode?: string }) {
  if (mode !== "sample") return null;
  return (
    <div className="notice" role="note">
      <span aria-hidden>ℹ</span>
      <span>
        You&apos;re seeing <strong>sample data</strong>. Add a free football-data.org key to the API to show real matches.
      </span>
    </div>
  );
}
