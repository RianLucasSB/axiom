import type { Metadata } from "next";
import { ActiveSession } from "./active-session";

export const metadata: Metadata = { title: "Study Session — Axiom" };

export default function ActiveSessionPage() {
  return <ActiveSession />;
}
