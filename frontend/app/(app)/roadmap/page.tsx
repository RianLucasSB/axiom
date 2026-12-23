import type { Metadata } from "next";
import { MasteryProvider } from "@/components/mastery";
import { Roadmap } from "./roadmap";

export const metadata: Metadata = { title: "Roadmap — Axiom" };

export default function RoadmapPage() {
  return (
    <>
      <h1>Roadmap</h1>
      <MasteryProvider>
        <Roadmap />
      </MasteryProvider>
    </>
  );
}
