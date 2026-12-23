"use client";

import { useRouter } from "next/navigation";
import { useEffect, useMemo, useState } from "react";
import { DiagnosticStep } from "../onboarding/diagnostic-step";
import { confirmDiagnostic, fetchLatestAnswers } from "../onboarding/onboarding-api";
import { SummaryStep } from "../onboarding/summary-step";
import type { LearningTrack } from "../roadmap/curriculum-api";
import type { DiagnosticAnswers } from "./answers";

const TITLE = "Refazer o Diagnostic";
const ROADMAP = "/roadmap";

type State =
  | { kind: "loading" }
  | {
      kind: "loaded";
      /** As últimas respostas gravadas. */
      saved: DiagnosticAnswers;
      /** Só o que o usuário mudou em relação a elas. */
      edits: DiagnosticAnswers;
      /** O currículo respondido, enquanto o resumo está aberto. */
      summary: LearningTrack[] | null;
    }
  | { kind: "error" };

/**
 * Refaz o Diagnostic a partir das últimas respostas, com o questionário e o resumo do onboarding.
 * Uma Skill nova pode ficar sem resposta. Só o que mudou é enviado e vira Evidence nova; a antiga
 * nunca é alterada.
 */
export function RedoDiagnostic() {
  const [state, setState] = useState<State>({ kind: "loading" });
  const [attempt, setAttempt] = useState(0);
  const router = useRouter();

  useEffect(() => {
    const controller = new AbortController();
    fetchLatestAnswers(controller.signal).then(
      (saved) => {
        if (controller.signal.aborted) return;
        // O efeito roda de novo ao voltar para a página: o que foi mudado nela continua.
        setState((current) =>
          current.kind === "loaded"
            ? { ...current, saved }
            : { kind: "loaded", saved, edits: {}, summary: null },
        );
      },
      () => {
        if (controller.signal.aborted) return;
        setState((current) => (current.kind === "loaded" ? current : { kind: "error" }));
      },
    );
    return () => controller.abort();
  }, [attempt]);

  const saved = state.kind === "loaded" ? state.saved : null;
  const edits = state.kind === "loaded" ? state.edits : null;
  // O resumo recalcula a prévia quando o objeto muda.
  const answers = useMemo(() => ({ ...saved, ...edits }), [saved, edits]);

  if (state.kind !== "loaded") {
    return (
      <>
        <h1>{TITLE}</h1>
        {state.kind === "loading" ? (
          <p>Carregando suas respostas…</p>
        ) : (
          <>
            <p role="alert" className="form-error">
              Não foi possível carregar suas respostas anteriores.
            </p>
            <p>
              <button
                type="button"
                className="button"
                onClick={() => {
                  setState({ kind: "loading" });
                  setAttempt((current) => current + 1);
                }}
              >
                Tentar de novo
              </button>
            </p>
          </>
        )}
      </>
    );
  }

  const { summary } = state;
  const changed = changedAnswers(state.saved, answers);
  const count = Object.keys(changed).length;

  function handleAnswers(next: DiagnosticAnswers) {
    setState((current) =>
      current.kind === "loaded"
        ? { ...current, edits: changedAnswers(current.saved, next) }
        : current,
    );
  }

  const showSummary = (tracks: LearningTrack[] | null) =>
    setState((current) => (current.kind === "loaded" ? { ...current, summary: tracks } : current));

  /**
   * O Next mantém a página montada depois de sair dela. Descartar o estado faz a próxima visita
   * recomeçar das respostas gravadas.
   */
  function leave() {
    setState({ kind: "loading" });
    // `replace`: voltar não reabre o questionário.
    router.replace(ROADMAP);
  }

  async function confirm() {
    await confirmDiagnostic(changed);
    leave();
  }

  return (
    <>
      {/* Oculto, e não desmontado, para voltar do resumo à mesma trilha. */}
      <div hidden={summary !== null}>
        <DiagnosticStep
          title={TITLE}
          intro="O questionário vem com suas últimas respostas. Mude o que não vale mais e responda às Skills novas. As respostas antigas continuam no histórico, e você revisa tudo antes de confirmar."
          backLabel="Cancelar"
          requireAll={false}
          answers={answers}
          onAnswersChange={handleAnswers}
          onBack={leave}
          onNext={showSummary}
        />
      </div>
      {summary && (
        <SummaryStep
          intro={`Este é o Mastery State que suas respostas dão a cada Skill. ${describeChanges(count)}`}
          confirmLabel="Confirmar e voltar ao Roadmap"
          canConfirm={count > 0}
          onConfirm={confirm}
          tracks={summary}
          answers={answers}
          onAnswersChange={handleAnswers}
          onBack={() => showSummary(null)}
        />
      )}
    </>
  );
}

function changedAnswers(saved: DiagnosticAnswers, answers: DiagnosticAnswers): DiagnosticAnswers {
  return Object.fromEntries(
    Object.entries(answers).filter(([skill, answer]) => answer !== saved[skill]),
  );
}

function describeChanges(count: number): string {
  if (count === 0) return "Nenhuma resposta mudou, então não há o que confirmar.";
  const what = count === 1 ? "1 resposta nova ou alterada" : `${count} respostas novas ou alteradas`;
  return `Ao confirmar, ${what} gera${count === 1 ? "" : "m"} Evidence nova. As demais ficam como estão.`;
}
