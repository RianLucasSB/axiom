"use client";

import { useState } from "react";
import type { DiagnosticAnswers } from "../diagnostic/answers";
import type { LearningTrack } from "../roadmap/curriculum-api";
import { DiagnosticStep } from "./diagnostic-step";
import { GoalsStep } from "./goals-step";
import { SummaryStep } from "./summary-step";
import { WelcomeStep } from "./welcome-step";

/**
 * Passos do onboarding (docs/flows.md), numa rota só. Um passo visitado continua montado,
 * apenas oculto: o que foi preenchido nele sobrevive a ir e voltar. Recarregar a página
 * recomeça do passo 1; os Goals já criados vêm do backend, e as respostas do Diagnostic, que só
 * existem aqui até a confirmação, se perdem.
 */
export function Onboarding() {
  const [step, setStep] = useState(0);
  const [furthest, setFurthest] = useState(0);
  const [answers, setAnswers] = useState<DiagnosticAnswers>({});
  /** O currículo respondido no Diagnostic; o resumo mostra exatamente as mesmas Skills. */
  const [tracks, setTracks] = useState<LearningTrack[]>([]);

  function goTo(next: number) {
    setStep(next);
    setFurthest((current) => Math.max(current, next));
  }

  const back = () => goTo(step - 1);
  const next = () => goTo(step + 1);

  const steps = [
    <WelcomeStep key="welcome" onNext={next} />,
    <GoalsStep key="goals" onBack={back} onNext={next} />,
    <DiagnosticStep
      key="diagnostic"
      answers={answers}
      onAnswersChange={setAnswers}
      onBack={back}
      onNext={(answered) => {
        setTracks(answered);
        next();
      }}
    />,
  ];

  return (
    <>
      {steps.slice(0, furthest + 1).map((content, index) => (
        <div key={content.key} hidden={index !== step}>
          {content}
        </div>
      ))}
      {/* Fora da lista: nada é preenchido só nele, e oculto ele recalcularia a cada resposta. */}
      {step === steps.length && (
        <SummaryStep
          tracks={tracks}
          answers={answers}
          onAnswersChange={setAnswers}
          onBack={back}
        />
      )}
    </>
  );
}
