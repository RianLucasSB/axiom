import type { Metadata } from "next";
import { Goals } from "./goals";

export const metadata: Metadata = { title: "Goals — Axiom" };

export default function GoalsPage() {
  return (
    <>
      <h1>Goals</h1>
      <Goals />
    </>
  );
}
