import type { Metadata } from "next";
import { Plan } from "./plan";

export const metadata: Metadata = { title: "Plano do dia — Axiom" };

export default function PlanPage() {
  return (
    <>
      <h1>Plano do dia</h1>
      <Plan />
    </>
  );
}
