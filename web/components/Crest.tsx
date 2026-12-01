"use client";

import { useState } from "react";

function colorFor(text: string): string {
  let h = 0;
  for (let i = 0; i < text.length; i++) h = (h * 31 + text.charCodeAt(i)) % 360;
  return `hsl(${h} 55% 38%)`;
}

/** Team crest, falling back to a coloured badge with the team's short code. */
export function Crest({ src, tla, size = 22 }: { src: string | null; tla: string; size?: number }) {
  const [failed, setFailed] = useState(false);
  if (src && !failed) {
    // eslint-disable-next-line @next/next/no-img-element
    return <img className="crest" src={src} alt="" width={size} height={size} style={{ width: size, height: size }} loading="lazy" onError={() => setFailed(true)} />;
  }
  return (
    <span className="crest-fallback" aria-hidden style={{ width: size, height: size, background: colorFor(tla), fontSize: size * 0.34 }}>
      {tla.slice(0, 3)}
    </span>
  );
}

export function Emblem({ src, className = "comp-emblem" }: { src: string | null; className?: string }) {
  const [failed, setFailed] = useState(false);
  if (!src || failed) return null;
  // eslint-disable-next-line @next/next/no-img-element
  return <img className={className} src={src} alt="" loading="lazy" onError={() => setFailed(true)} />;
}
