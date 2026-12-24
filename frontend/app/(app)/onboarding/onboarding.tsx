"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import type { DiagnosticAnswers } from "../diagnostic/answers";
import type { LearningTrack } from "../roadmap/curriculum-api";
import { DiagnosticStep } from "./diagnostic-step";
import { GoalsStep } from "./goals-step";
import { confirmDiagnostic } from "./onboarding-api";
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

  const router = useRouter();

  function goTo(next: number) {
    setStep(next);
    setFurthest((current) => Math.max(current, next));
  }

  const back = () => goTo(step - 1);
  const next = () => goTo(step + 1);

  /** Ao abrir o Dashboard, o app-shell relê /api/me, e o onboarding deixa de ser exigido. */
  async function confirm() {
    await confirmDiagnostic(answers);
    // `replace`: voltar não reabre o onboarding.
    router.replace("/dashboard");
  }

  const steps = [
    <WelcomeStep key="welcome" onNext={next} />,
    <GoalsStep key="goals" onBack={back} onNext={next} />,
    <DiagnosticStep
      key="diagnostic"
      title="Diagnostic"
      intro="O quanto você já domina cada Skill? É uma autoavaliação, não uma prova. Você revisa as respostas antes de confirmar."
      backLabel="Voltar"
      requireAll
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
          intro="Este é o Mastery State inicial que suas respostas dão a cada Skill. Se algo não parece certo, troque a resposta aqui mesmo. Nada é gravado até você confirmar."
          confirmLabel="Confirmar e ir ao Dashboard"
          onConfirm={confirm}
          tracks={tracks}
          answers={answers}
          onAnswersChange={setAnswers}
          onBack={back}
        />
      )}
    </>
  );
}
