import type { Metadata } from "next";
import { RedoDiagnostic } from "./redo-diagnostic";

export const metadata: Metadata = { title: "Refazer o Diagnostic — Axiom" };

export default function DiagnosticPage() {
  return <RedoDiagnostic />;
}
