import type { Metadata } from "next";
import { TacticsBoard } from "@/components/TacticsBoard";

export const metadata: Metadata = { title: "Tactics board" };

export default function TacticsPage() {
  return (
    <>
      <div className="page-head">
        <div>
          <h1>Tactics board</h1>
          <p>Pick a formation, drag players into place, draw runs, then save or share your lineup.</p>
        </div>
      </div>
      <TacticsBoard />
    </>
  );
}
