import { useEffect, useState } from "react";
import { findUnanswered, type DiagnosticAnswers } from "../diagnostic/answers";
import { DiagnosticQuestionnaire } from "../diagnostic/questionnaire";
import styles from "../goals/goals.module.css";
import { fetchCurriculumTree, type LearningTrack } from "../roadmap/curriculum-api";

type State =
  | { kind: "loading" }
  | { kind: "loaded"; tracks: LearningTrack[] }
  | { kind: "error" };

type Props = {
  answers: DiagnosticAnswers;
  onAnswersChange: (answers: DiagnosticAnswers) => void;
  onBack: () => void;
  /** Recebe o currículo que foi respondido. */
  onNext: (tracks: LearningTrack[]) => void;
};

/**
 * Passo 3: o Diagnostic. No onboarding, toda Skill precisa de resposta, porque é ela que dá o
 * Mastery State inicial (docs/flows.md); "Nunca vi" cobre a Skill desconhecida. Nada é gravado
 * aqui: a Evidence só nasce na confirmação do onboarding.
 */
export function DiagnosticStep({ answers, onAnswersChange, onBack, onNext }: Props) {
  const [state, setState] = useState<State>({ kind: "loading" });
  const [attempt, setAttempt] = useState(0);
  const [attempted, setAttempted] = useState(false);

  useEffect(() => {
    const controller = new AbortController();
    fetchCurriculumTree(controller.signal).then(
      (tracks) => {
        if (!controller.signal.aborted) setState({ kind: "loaded", tracks });
      },
      () => {
        if (controller.signal.aborted) return;
        // O efeito roda de novo ao voltar para a página: uma falha nessa hora
        // não tira da tela o questionário já carregado.
        setState((current) => (current.kind === "loaded" ? current : { kind: "error" }));
      },
    );
    return () => controller.abort();
  }, [attempt]);

  function retry() {
    setState({ kind: "loading" });
    setAttempt((current) => current + 1);
  }

  const tracks = state.kind === "loaded" ? state.tracks : [];
  const hasSkills = tracks.some((track) => track.skills.length > 0);
  const unanswered = findUnanswered(tracks, answers);

  function handleNext() {
    setAttempted(unanswered.length > 0);
    if (unanswered.length === 0) onNext(tracks);
  }

  return (
    <div className={styles.goals}>
      <div>
        <h1>Diagnostic</h1>
        <p>
          O quanto você já domina cada Skill? É uma autoavaliação, não uma prova. Você revisa as
          respostas antes de confirmar.
        </p>
      </div>
      {state.kind === "loading" && <p>Carregando currículo…</p>}
      {state.kind === "error" && (
        <>
          <p role="alert" className="form-error">
            Não foi possível carregar o currículo.
          </p>
          <div>
            <button type="button" className="button" onClick={retry}>
              Tentar de novo
            </button>
          </div>
        </>
      )}
      {state.kind === "loaded" && !hasSkills && (
        <section className={styles.empty}>
          <h2>Nenhuma Skill no currículo</h2>
          <p>
            As perguntas aparecem aqui depois que o currículo é importado, com o comando
            administrativo <code>import-curriculum</code>.
          </p>
          <button type="button" className="button" onClick={retry}>
            Carregar de novo
          </button>
        </section>
      )}
      {hasSkills && (
        <DiagnosticQuestionnaire tracks={tracks} answers={answers} onChange={onAnswersChange} />
      )}
      {attempted && unanswered.length > 0 && (
        <p role="alert" className="form-error">
          Responda a todas as Skills para continuar. Faltam:{" "}
          {unanswered.map(({ title, missing }) => `${title} (${missing})`).join(", ")}.
        </p>
      )}
      <div className={styles.actions}>
        <button type="button" className="button" onClick={onBack}>
          Voltar
        </button>
        <button type="button" className="button" disabled={!hasSkills} onClick={handleNext}>
          Continuar
        </button>
      </div>
    </div>
  );
}
