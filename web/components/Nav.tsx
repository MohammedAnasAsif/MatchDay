"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";

const LINKS = [
  { href: "/", label: "Matches" },
  { href: "/live/", label: "Live", live: true },
  { href: "/leagues/", label: "Leagues" },
  { href: "/tactics/", label: "Tactics" },
];

export function Nav() {
  const path = usePathname() ?? "/";
  const isActive = (href: string) =>
    href === "/" ? path === "/" || path.startsWith("/match") : path.startsWith(href.replace(/\/$/, "")) || (href === "/leagues/" && path.startsWith("/standings"));
  return (
    <header className="topbar">
      <div className="topbar-inner">
        <Link href="/" className="brand" aria-label="Matchday Tracker home">
          <span className="brand-mark" aria-hidden>
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round">
              <circle cx="12" cy="12" r="9" />
              <path d="M12 7l4 3-1.5 4.5h-5L8 10z" fill="currentColor" stroke="none" />
            </svg>
          </span>
          <span className="brand-name">Matchday Tracker</span>
        </Link>
        <nav className="nav" aria-label="Main">
          {LINKS.map((l) => (
            <Link key={l.href} href={l.href} className={isActive(l.href) ? "active" : undefined}>
              {l.live && <span className="live-dot" aria-hidden />}
              {l.label}
            </Link>
          ))}
        </nav>
      </div>
    </header>
  );
}
