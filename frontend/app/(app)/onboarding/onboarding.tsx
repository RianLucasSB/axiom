"use client";

import { useState } from "react";
import { GoalsStep } from "./goals-step";
import { WelcomeStep } from "./welcome-step";

/**
 * Passos do onboarding (docs/flows.md), numa rota só. Um passo visitado continua montado,
 * apenas oculto: o que foi preenchido nele sobrevive a ir e voltar. Recarregar a página
 * recomeça do passo 1; os Goals já criados vêm do backend.
 */
export function Onboarding() {
  const [step, setStep] = useState(0);
  const [furthest, setFurthest] = useState(0);

  function goTo(next: number) {
    setStep(next);
    setFurthest((current) => Math.max(current, next));
  }

  const back = () => goTo(step - 1);
  const next = () => goTo(step + 1);

  const steps = [
    <WelcomeStep key="welcome" onNext={next} />,
    <GoalsStep key="goals" onBack={back} onNext={next} />,
    // Lugar do questionário do Diagnostic (AXI-37).
    <section key="diagnostic">
      <h1>Diagnostic</h1>
      <p>O próximo passo está em construção.</p>
      <button type="button" className="button" onClick={back}>
        Voltar
      </button>
    </section>,
  ];

  return steps.slice(0, furthest + 1).map((content, index) => (
    <div key={content.key} hidden={index !== step}>
      {content}
    </div>
  ));
}
