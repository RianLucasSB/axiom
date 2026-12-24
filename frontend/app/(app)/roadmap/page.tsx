import type { Metadata } from "next";
import Link from "next/link";
import { MasteryProvider } from "@/components/mastery";
import { Roadmap } from "./roadmap";

export const metadata: Metadata = { title: "Roadmap — Axiom" };

export default function RoadmapPage() {
  return (
    <>
      <h1>Roadmap</h1>
      <p>
        <Link href="/diagnostic" className="button">
          Refazer o Diagnostic
        </Link>
      </p>
      <MasteryProvider>
        <Roadmap />
      </MasteryProvider>
    </>
  );
}
