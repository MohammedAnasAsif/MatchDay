"use client";

import { forwardRef, useRef, useState } from "react";
import type { Arrow, Lineup } from "@/lib/lineup";

// Pitch drawn in metres (68 x 105), vertical, with your own goal at the bottom.
const W = 68;
const H = 105;
const M = 3; // margin around the pitch
const toSvg = (x: number, y: number) => ({ sx: (x / 100) * W, sy: ((100 - y) / 100) * H });
const clamp = (v: number) => Math.round(Math.min(100, Math.max(0, v)) * 10) / 10;

export type Tool = "move" | "draw";
type Drag =
  | { kind: "player"; team: "me" | "opp"; index: number; moved: boolean; ox: number; oy: number }
  | { kind: "arrow"; x1: number; y1: number }
  | null;

export function textColorFor(hex: string): string {
  const n = parseInt(hex.slice(1), 16);
  const lum = (0.299 * ((n >> 16) & 255) + 0.587 * ((n >> 8) & 255) + 0.114 * (n & 255)) / 255;
  return lum > 0.6 ? "#111827" : "#ffffff";
}

interface Props {
  lineup: Lineup;
  tool: Tool;
  selected: number | null;
  onSelect: (index: number | null) => void;
  /** `final` is true when a gesture ends (used for undo history). */
  onChange: (next: Lineup, final: boolean) => void;
}

export const Pitch = forwardRef<SVGSVGElement, Props>(function Pitch({ lineup, tool, selected, onSelect, onChange }, ref) {
  const localRef = useRef<SVGSVGElement | null>(null);
  const drag = useRef<Drag>(null);
  const [draft, setDraft] = useState<Arrow | null>(null);

  const setRefs = (el: SVGSVGElement | null) => {
    localRef.current = el;
    if (typeof ref === "function") ref(el);
    else if (ref) ref.current = el;
  };

  /** Pointer position in lineup coordinates (0–100). */
  const point = (e: React.PointerEvent) => {
    const svg = localRef.current!;
    const pt = svg.createSVGPoint();
    pt.x = e.clientX;
    pt.y = e.clientY;
    const p = pt.matrixTransform(svg.getScreenCTM()!.inverse());
    return { x: clamp((p.x / W) * 100), y: clamp(100 - (p.y / H) * 100) };
  };

  const startPlayer = (e: React.PointerEvent, team: "me" | "opp", index: number) => {
    if (tool !== "move") return;
    e.stopPropagation();
    localRef.current?.setPointerCapture(e.pointerId);
    const p = point(e);
    const src = team === "me" ? lineup.players[index] : lineup.opp!.players[index];
    // Remember the grab offset so the player doesn't jump to the cursor.
    drag.current = { kind: "player", team, index, moved: false, ox: src.x - p.x, oy: src.y - p.y };
  };

  const onPointerDown = (e: React.PointerEvent) => {
    if (tool === "draw") {
      localRef.current?.setPointerCapture(e.pointerId);
      const p = point(e);
      drag.current = { kind: "arrow", x1: p.x, y1: p.y };
      setDraft({ x1: p.x, y1: p.y, x2: p.x, y2: p.y });
    } else {
      onSelect(null);
    }
  };

  const onPointerMove = (e: React.PointerEvent) => {
    const d = drag.current;
    if (!d) return;
    const p = point(e);
    if (d.kind === "arrow") {
      setDraft({ x1: d.x1, y1: d.y1, x2: p.x, y2: p.y });
      return;
    }
    const x = clamp(p.x + d.ox), y = clamp(p.y + d.oy);
    const list = d.team === "me" ? lineup.players : lineup.opp!.players;
    if (!d.moved && Math.hypot(list[d.index].x - x, list[d.index].y - y) < 0.8) return;
    d.moved = true;
    if (d.team === "me") {
      onChange({ ...lineup, formation: "custom", players: lineup.players.map((pl, i) => (i === d.index ? { ...pl, x, y } : pl)) }, false);
    } else {
      onChange({ ...lineup, opp: { ...lineup.opp!, players: lineup.opp!.players.map((pl, i) => (i === d.index ? { ...pl, x, y } : pl)) } }, false);
    }
  };

  const onPointerUp = () => {
    const d = drag.current;
    drag.current = null;
    if (!d) return;
    if (d.kind === "arrow") {
      if (draft && Math.hypot(draft.x2 - draft.x1, draft.y2 - draft.y1) > 3) {
        onChange({ ...lineup, arrows: [...lineup.arrows, draft] }, true);
      }
      setDraft(null);
    } else if (d.moved) {
      onChange(lineup, true);
    } else if (d.team === "me") {
      onSelect(selected === d.index ? null : d.index); // a tap selects the player for editing
    }
  };

  const textColor = textColorFor(lineup.kit);
  const arrows = draft ? [...lineup.arrows, draft] : lineup.arrows;

  return (
    <svg
      ref={setRefs}
      className={`pitch-svg ${tool === "draw" ? "drawing" : ""}`}
      viewBox={`${-M} ${-M} ${W + 2 * M} ${H + 2 * M}`}
      xmlns="http://www.w3.org/2000/svg"
      role="application"
      aria-label={`Tactics board: ${lineup.name}, ${lineup.formation === "custom" ? "custom shape" : lineup.formation}`}
      onPointerDown={onPointerDown}
      onPointerMove={onPointerMove}
      onPointerUp={onPointerUp}
      onPointerCancel={onPointerUp}
    >
      <defs>
        <marker id="arrowhead" viewBox="0 0 10 10" refX="7" refY="5" markerWidth="4" markerHeight="4" orient="auto-start-reverse">
          <path d="M0,0 L10,5 L0,10 z" fill="#ffd54f" />
        </marker>
      </defs>
      <rect x={-M} y={-M} width={W + 2 * M} height={H + 2 * M} fill="#1f7a3e" />
      {Array.from({ length: 12 }, (_, i) => (
        <rect key={i} x={0} y={(i * H) / 12} width={W} height={H / 12} fill={i % 2 ? "#228444" : "#1f7a3e"} />
      ))}
      <g fill="none" stroke="rgba(255,255,255,0.85)" strokeWidth={0.3}>
        <rect x={0} y={0} width={W} height={H} />
        <line x1={0} y1={H / 2} x2={W} y2={H / 2} />
        <circle cx={W / 2} cy={H / 2} r={9.15} />
        {[0, 1].map((end) => {
          return (
            <g key={end}>
              <rect x={(W - 40.32) / 2} y={end ? H - 16.5 : 0} width={40.32} height={16.5} />
              <rect x={(W - 18.32) / 2} y={end ? H - 5.5 : 0} width={18.32} height={5.5} />
              <rect x={(W - 7.32) / 2} y={end ? H : -2} width={7.32} height={2} />
              {/* penalty arcs bulge towards the centre circle */}
              <path d={end ? `M ${W / 2 - 7.31} ${H - 16.5} A 9.15 9.15 0 0 1 ${W / 2 + 7.31} ${H - 16.5}` : `M ${W / 2 - 7.31} 16.5 A 9.15 9.15 0 0 0 ${W / 2 + 7.31} 16.5`} />
            </g>
          );
        })}
      </g>
      <g fill="rgba(255,255,255,0.85)">
        <circle cx={W / 2} cy={H / 2} r={0.4} />
        <circle cx={W / 2} cy={11} r={0.4} />
        <circle cx={W / 2} cy={H - 11} r={0.4} />
      </g>

      {arrows.map((a, i) => {
        const s = toSvg(a.x1, a.y1), t = toSvg(a.x2, a.y2);
        return (
          <line key={i} x1={s.sx} y1={s.sy} x2={t.sx} y2={t.sy} stroke="#ffd54f" strokeWidth={0.6} strokeDasharray="1.6 1" strokeLinecap="round" markerEnd="url(#arrowhead)" opacity={i === lineup.arrows.length ? 0.7 : 1} />
        );
      })}

      {lineup.opp?.players.map((p, i) => {
        const { sx, sy } = toSvg(p.x, p.y);
        return (
          <g key={`o${i}`} className="player" transform={`translate(${sx} ${sy})`} onPointerDown={(e) => startPlayer(e, "opp", i)} style={{ pointerEvents: tool === "draw" ? "none" : "auto" }}>
            <circle r={2.3} fill={lineup.opp!.kit} stroke="rgba(0,0,0,0.45)" strokeWidth={0.3} />
            <text y={0.8} textAnchor="middle" fontSize={2.1} fontWeight={700} fill={textColorFor(lineup.opp!.kit)} style={{ pointerEvents: "none" }}>{p.n}</text>
          </g>
        );
      })}

      {lineup.players.map((p, i) => {
        const { sx, sy } = toSvg(p.x, p.y);
        const isSel = selected === i;
        return (
          <g key={i} className="player" transform={`translate(${sx} ${sy})`} onPointerDown={(e) => startPlayer(e, "me", i)} style={{ pointerEvents: tool === "draw" ? "none" : "auto" }} aria-label={`${p.n} ${p.name}`}>
            {isSel && <circle r={3.9} fill="none" stroke="#ffd54f" strokeWidth={0.45} />}
            <circle r={2.9} fill={lineup.kit} stroke="#ffffff" strokeWidth={0.4} />
            <text y={0.95} textAnchor="middle" fontSize={2.6} fontWeight={800} fill={textColor} style={{ pointerEvents: "none" }}>{p.n}</text>
            {p.name && (
              <text y={5.4} textAnchor="middle" fontSize={2.05} fontWeight={600} fill="#ffffff" stroke="rgba(0,0,0,0.55)" strokeWidth={0.5} paintOrder="stroke" style={{ pointerEvents: "none" }}>
                {p.name.length > 14 ? `${p.name.slice(0, 13)}…` : p.name}
              </text>
            )}
          </g>
        );
      })}
    </svg>
  );
});
