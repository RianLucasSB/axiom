import type { Metadata } from "next";
import { Onboarding } from "./onboarding";

export const metadata: Metadata = { title: "Onboarding — Axiom" };

export default function OnboardingPage() {
  return <Onboarding />;
}
