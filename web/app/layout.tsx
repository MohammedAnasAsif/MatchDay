import type { Metadata, Viewport } from "next";
import { Nav } from "@/components/Nav";
import "./globals.css";

export const metadata: Metadata = {
  title: { default: "Matchday Tracker", template: "%s · Matchday Tracker" },
  description: "Follow football fixtures, check live scores and build lineups on an interactive tactics board. Free, no account needed.",
  icons: { icon: "/icon.svg" },
};

export const viewport: Viewport = { themeColor: "#0a0e13", width: "device-width", initialScale: 1 };

export default function RootLayout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="en">
      <body>
        <Nav />
        <main className="shell">{children}</main>
        <footer className="footer">
          Matchday Tracker is free, with no ads or account needed. Football data provided by{" "}
          <a href="https://www.football-data.org" target="_blank" rel="noreferrer">football-data.org</a>.
        </footer>
      </body>
    </html>
  );
}
