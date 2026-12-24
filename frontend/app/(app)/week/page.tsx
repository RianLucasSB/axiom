import type { Metadata } from "next";
import { Week } from "./week";

export const metadata: Metadata = { title: "Checklist semanal — Axiom" };

export default function WeekPage() {
  return (
    <>
      <h1>Checklist semanal</h1>
      <Week />
    </>
  );
}
