import type { Metadata } from "next";

export const metadata: Metadata = { title: "Onboarding — Axiom" };

/** Passo 1 do onboarding (docs/flows.md): boas-vindas e objetivo do Diagnostic. */
export default function OnboardingPage() {
  return (
    <>
      <h1>Boas-vindas ao Axiom</h1>
      <p>
        O Axiom transforma seus objetivos profissionais em um plano de estudo e acompanha o que
        você realmente domina.
      </p>
      <h2>Por que começar pelo Diagnostic</h2>
      <p>
        O Diagnostic é uma autoavaliação rápida, não uma prova: para cada Skill do currículo, você
        diz o quanto já domina. As respostas definem o seu Mastery State inicial, para que o
        Dashboard já abra com o seu ponto de partida em vez de tudo como Not Started.
      </p>
      <h2>O que vem a seguir</h2>
      <ol>
        <li>Escolher seus Goals e o Career Track.</li>
        <li>Responder ao Diagnostic, Skill a Skill.</li>
        <li>Revisar o resultado e confirmar. Nada é gravado antes disso.</li>
      </ol>
      <p>O próximo passo está em construção.</p>
    </>
  );
}
