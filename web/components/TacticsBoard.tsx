"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import {
  applyFormation,
  decodeLineup,
  deleteSaved,
  FORMATIONS,
  KIT_COLORS,
  loadSaved,
  newLineup,
  opponentFor,
  saveLineup,
  shareUrl,
  validate,
  type Lineup,
  type SavedLineup,
} from "@/lib/lineup";
import { Pitch, type Tool } from "./Pitch";

const DRAFT_KEY = "matchday.draft.v1";
const MAX_HISTORY = 50;

function readDraft(): Lineup | null {
  try {
    return validate(JSON.parse(localStorage.getItem(DRAFT_KEY) ?? "null"));
  } catch {
    return null;
  }
}

export function TacticsBoard() {
  const [lineup, setLineup] = useState<Lineup>(() => newLineup());
  const [savedId, setSavedId] = useState<string | null>(null);
  const [history, setHistory] = useState<Lineup[]>([]);
  const [tool, setTool] = useState<Tool>("move");
  const [selected, setSelected] = useState<number | null>(null);
  const [saved, setSaved] = useState<SavedLineup[]>([]);
  const [toast, setToast] = useState<string | null>(null);
  const [ready, setReady] = useState(false);
  const gestureStart = useRef<Lineup | null>(null);
  const svgRef = useRef<SVGSVGElement>(null);

  const notify = useCallback((msg: string) => {
    setToast(msg);
    window.setTimeout(() => setToast((t) => (t === msg ? null : t)), 2400);
  }, []);

  // Open a lineup from a share link (#l=...), otherwise restore the last draft.
  useEffect(() => {
    const openFromHash = () => {
      const m = window.location.hash.match(/[#&]l=([A-Za-z0-9_-]+)/);
      if (!m) return false;
      const l = decodeLineup(m[1]);
      window.history.replaceState(null, "", window.location.pathname);
      if (!l) {
        notify("That lineup link looks broken");
        return false;
      }
      setLineup(l);
      setSavedId(null);
      setHistory([]);
      setSelected(null);
      notify(`Opened “${l.name}”`);
      return true;
    };
    if (!openFromHash()) {
      const draft = readDraft();
      if (draft) setLineup(draft);
    }
    setSaved(loadSaved());
    setReady(true);
    window.addEventListener("hashchange", openFromHash);
    return () => window.removeEventListener("hashchange", openFromHash);
  }, [notify]);

  // Keep a draft so a refresh never loses work.
  useEffect(() => {
    if (!ready) return;
    try {
      localStorage.setItem(DRAFT_KEY, JSON.stringify(lineup));
    } catch {
      /* storage unavailable (private mode) */
    }
  }, [lineup, ready]);

  /** Apply a change and record the previous state for undo. */
  const lineupRef = useRef(lineup);
  lineupRef.current = lineup;
  const commit = useCallback((next: Lineup, previous?: Lineup) => {
    const prev = previous ?? lineupRef.current;
    setHistory((h) => [...h.slice(-MAX_HISTORY + 1), prev]);
    setLineup(next);
  }, []);

  const onPitchChange = (next: Lineup, final: boolean) => {
    if (!final) {
      if (!gestureStart.current) gestureStart.current = lineup;
      setLineup(next);
      return;
    }
    const start = gestureStart.current ?? lineup;
    gestureStart.current = null;
    commit(next, start);
  };

  const undo = () => {
    if (!history.length) return;
    setLineup(history[history.length - 1]);
    setHistory(history.slice(0, -1));
  };
  const undoRef = useRef(undo);
  undoRef.current = undo;

  // Keyboard shortcuts: Ctrl/Cmd+Z undo, Esc deselect.
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      const typing = (e.target as HTMLElement)?.closest("input, select, textarea");
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "z" && !typing) {
        e.preventDefault();
        undoRef.current();
      } else if (e.key === "Escape") setSelected(null);
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, []);

  const updatePlayer = (field: "n" | "name", value: string) => {
    if (selected == null) return;
    const players = lineup.players.map((p, i) =>
      i === selected ? (field === "n" ? { ...p, n: Math.max(0, Math.min(99, parseInt(value || "0", 10) || 0)) } : { ...p, name: value.slice(0, 24) }) : p,
    );
    setLineup({ ...lineup, players }); // typing isn't worth an undo step per key
  };

  const save = (asNew: boolean) => {
    const entry = saveLineup(lineup, asNew ? undefined : savedId ?? undefined);
    if (!entry) return notify("Couldn't save: browser storage is unavailable");
    setSavedId(entry.id);
    setSaved(loadSaved());
    notify("Lineup saved in this browser");
  };

  const share = async () => {
    const url = shareUrl(lineup);
    try {
      if (navigator.share && matchMedia("(pointer: coarse)").matches) {
        await navigator.share({ title: lineup.name, text: `${lineup.name} – my lineup on Matchday Tracker`, url });
        return;
      }
      await navigator.clipboard.writeText(url);
      notify("Share link copied");
    } catch (err) {
      if ((err as Error).name === "AbortError") return;
      window.prompt("Copy this link:", url);
    }
  };

  const exportPng = async () => {
    const svg = svgRef.current;
    if (!svg) return;
    const clone = svg.cloneNode(true) as SVGSVGElement;
    clone.setAttribute("width", "680");
    clone.setAttribute("height", "1110");
    const blob = new Blob([new XMLSerializer().serializeToString(clone)], { type: "image/svg+xml" });
    const url = URL.createObjectURL(blob);
    try {
      const img = new Image();
      await new Promise<void>((resolve, reject) => {
        img.onload = () => resolve();
        img.onerror = () => reject(new Error("render failed"));
        img.src = url;
      });
      const scale = 2, pad = 24, header = 64;
      const canvas = document.createElement("canvas");
      canvas.width = (680 + pad * 2) * scale;
      canvas.height = (1110 + pad * 2 + header) * scale;
      const ctx = canvas.getContext("2d")!;
      ctx.scale(scale, scale);
      ctx.fillStyle = "#0a0e13";
      ctx.fillRect(0, 0, canvas.width, canvas.height);
      ctx.fillStyle = "#e6edf3";
      ctx.font = "800 28px system-ui, sans-serif";
      ctx.fillText(lineup.name, pad, pad + 28);
      ctx.fillStyle = "#8b98a8";
      ctx.font = "500 16px system-ui, sans-serif";
      ctx.fillText(`${lineup.formation === "custom" ? "Custom" : lineup.formation} · Matchday Tracker`, pad, pad + 52);
      ctx.drawImage(img, pad, pad + header, 680, 1110);
      const a = document.createElement("a");
      a.download = `${lineup.name.replace(/[^\w-]+/g, "_") || "lineup"}.png`;
      a.href = canvas.toDataURL("image/png");
      a.click();
    } catch {
      notify("Couldn't create the image");
    } finally {
      URL.revokeObjectURL(url);
    }
  };

  const sel = selected != null ? lineup.players[selected] : null;

  return (
    <div className="tactics">
      <section className="card board-wrap">
        <div className="toolbar" role="toolbar" aria-label="Board tools">
          <button className="btn small" aria-pressed={tool === "move"} onClick={() => setTool("move")}>Move players</button>
          <button className="btn small" aria-pressed={tool === "draw"} onClick={() => { setTool("draw"); setSelected(null); }}>Draw arrows</button>
          <span className="spacer" />
          <button className="btn small ghost" onClick={undo} disabled={!history.length} title="Undo (Ctrl+Z)">Undo</button>
          <button className="btn small ghost" disabled={!lineup.arrows.length} onClick={() => commit({ ...lineup, arrows: [] })}>Clear arrows</button>
        </div>
        <Pitch ref={svgRef} lineup={lineup} tool={tool} selected={selected} onSelect={setSelected} onChange={onPitchChange} />
        <p className="hint" style={{ textAlign: "center", margin: "8px 0 0" }}>
          {tool === "move" ? "Drag players to move them. Tap a player to rename them." : "Drag on the pitch to draw a run or pass."}
        </p>
      </section>

      <aside className="card panel" aria-label="Lineup settings">
        <div className="field">
          <label htmlFor="team-name">Lineup name</label>
          <input id="team-name" className="input" value={lineup.name} maxLength={40} onChange={(e) => setLineup({ ...lineup, name: e.target.value })} />
        </div>

        <div className="field">
          <label htmlFor="formation">Formation</label>
          <select id="formation" className="select" value={lineup.formation} onChange={(e) => commit(applyFormation(lineup, e.target.value))}>
            {lineup.formation === "custom" && <option value="custom">Custom (moved players)</option>}
            {FORMATIONS.map((f) => (
              <option key={f.id} value={f.id}>{f.id}</option>
            ))}
          </select>
        </div>

        <div className="field">
          <label>Shirt colour</label>
          <div className="swatches">
            {KIT_COLORS.map((c) => (
              <button key={c} className={`swatch ${lineup.kit === c ? "active" : ""}`} style={{ background: c }} aria-label={`Kit colour ${c}`} aria-pressed={lineup.kit === c} onClick={() => setLineup({ ...lineup, kit: c })} />
            ))}
          </div>
        </div>

        <div className="field">
          <label>{sel ? `Player ${selected! + 1}` : "Player"}</label>
          {sel ? (
            <div className="player-edit">
              <input className="input" type="number" min={0} max={99} value={sel.n} aria-label="Shirt number" onChange={(e) => updatePlayer("n", e.target.value)} />
              <input className="input" value={sel.name} placeholder="Name" aria-label="Player name" autoFocus onChange={(e) => updatePlayer("name", e.target.value)} onKeyDown={(e) => e.key === "Enter" && setSelected(null)} />
            </div>
          ) : (
            <span className="hint">Tap a player on the pitch to change their name or number.</span>
          )}
        </div>

        <div className="field">
          <label>Opponent</label>
          <div style={{ display: "flex", gap: 8, alignItems: "center", flexWrap: "wrap" }}>
            <button className="btn small" aria-pressed={!!lineup.opp} onClick={() => commit({ ...lineup, opp: lineup.opp ? null : opponentFor(lineup.formation === "custom" ? "4-4-2" : lineup.formation) })}>
              {lineup.opp ? "Hide opponent" : "Show opponent"}
            </button>
            {lineup.opp && (
              <select className="select" style={{ width: "auto" }} aria-label="Opponent formation" defaultValue="" onChange={(e) => e.target.value && commit({ ...lineup, opp: opponentFor(e.target.value, lineup.opp!.kit) })}>
                <option value="" disabled>Their shape…</option>
                {FORMATIONS.map((f) => <option key={f.id} value={f.id}>{f.id}</option>)}
              </select>
            )}
          </div>
          {lineup.opp && (
            <div className="swatches" style={{ marginTop: 4 }}>
              {KIT_COLORS.map((c) => (
                <button key={c} className={`swatch ${lineup.opp!.kit === c ? "active" : ""}`} style={{ background: c, width: 22, height: 22 }} aria-label={`Opponent colour ${c}`} onClick={() => setLineup({ ...lineup, opp: { ...lineup.opp!, kit: c } })} />
              ))}
            </div>
          )}
        </div>

        <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 8 }}>
          <button className="btn primary" onClick={() => save(false)}>{savedId ? "Save changes" : "Save"}</button>
          {savedId ? <button className="btn" onClick={() => save(true)}>Save as new</button> : <button className="btn" onClick={() => { commit(newLineup()); setSavedId(null); setSelected(null); }}>New lineup</button>}
          <button className="btn" onClick={share}>Share link</button>
          <button className="btn" onClick={exportPng}>Download image</button>
        </div>

        <div className="field">
          <label>Saved lineups ({saved.length})</label>
          {saved.length === 0 ? (
            <span className="hint">Saved lineups stay in this browser. Use “Share link” to move one to another device.</span>
          ) : (
            <div className="saved-list">
              {saved.map((s) => (
                <div key={s.id} className="saved-item">
                  <div className="info">
                    <strong>{s.lineup.name}</strong>
                    <span>{s.lineup.formation === "custom" ? "Custom" : s.lineup.formation} · {new Date(s.savedAt).toLocaleDateString()}</span>
                  </div>
                  <button className="btn small" onClick={() => { commit(s.lineup); setSavedId(s.id); setSelected(null); }}>Open</button>
                  <button className="btn small ghost danger" aria-label={`Delete ${s.lineup.name}`} onClick={() => { if (confirm(`Delete “${s.lineup.name}”?`)) { deleteSaved(s.id); setSaved(loadSaved()); if (savedId === s.id) setSavedId(null); } }}>✕</button>
                </div>
              ))}
            </div>
          )}
        </div>
      </aside>

      {toast && <div className="toast" role="status">{toast}</div>}
    </div>
  );
}
