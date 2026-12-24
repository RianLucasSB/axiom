import { useEffect, useId, useState } from "react";
import { MasteryBadge, type MasteryState } from "@/components/mastery";
import {
  ANSWER_OPTIONS,
  type DiagnosticAnswer,
  type DiagnosticAnswers,
} from "../diagnostic/answers";
import styles from "../goals/goals.module.css";
import type { LearningTrack, Prerequisite, Skill } from "../roadmap/curriculum-api";
import { PendingPrerequisites } from "../roadmap/pending-prerequisites";
import { previewMastery } from "./onboarding-api";
import summaryStyles from "./summary-step.module.css";

type Preview = { answers: DiagnosticAnswers; states: Map<string, MasteryState> };

type Props = {
  intro: string;
  confirmLabel: string;
  /** Se há algo para gravar. */
  canConfirm?: boolean;
  /** Grava e leva à próxima página. Se lançar, o resumo continua na tela e permite repetir. */
  onConfirm: () => Promise<void>;
  /** O currículo que foi respondido no passo anterior. */
  tracks: LearningTrack[];
  answers: DiagnosticAnswers;
  onAnswersChange: (answers: DiagnosticAnswers) => void;
  onBack: () => void;
};

/**
 * O Mastery State que as respostas dão, com a opção de revisá-las, e a confirmação: os passos 4 e
 * 5 do onboarding, e o fim de refazer o Diagnostic. O estado vem do backend, que não grava nada
 * até a confirmação.
 */
export function SummaryStep({
  intro,
  confirmLabel,
  canConfirm = true,
  onConfirm,
  tracks,
  answers,
  onAnswersChange,
  onBack,
}: Props) {
  const [preview, setPreview] = useState<Preview | null>(null);
  /** As respostas cuja prévia falhou; outra resposta já é outra tentativa. */
  const [failed, setFailed] = useState<DiagnosticAnswers | null>(null);
  const [attempt, setAttempt] = useState(0);
  const [confirming, setConfirming] = useState(false);
  const [confirmFailed, setConfirmFailed] = useState(false);

  useEffect(() => {
    // Uma resposta trocada durante a requisição torna o resultado dela obsoleto.
    let current = true;
    previewMastery(answers).then(
      (states) => {
        if (!current) return;
        setPreview({ answers, states });
        setFailed(null);
      },
      () => {
        if (current) setFailed(answers);
      },
    );
    return () => {
      current = false;
    };
  }, [answers, attempt]);

  const hasFailed = failed === answers;

  function retry() {
    setFailed(null);
    setAttempt((value) => value + 1);
  }

  async function handleConfirm() {
    setConfirming(true);
    setConfirmFailed(false);
    try {
      // Se der certo, continua desabilitado até a página trocar.
      await onConfirm();
    } catch {
      setConfirmFailed(true);
      setConfirming(false);
    }
  }

  const groups = [
    { title: "Currículo técnico", tracks: tracks.filter((track) => track.kind !== "ENGLISH") },
    { title: "Inglês", tracks: tracks.filter((track) => track.kind === "ENGLISH") },
  ];

  return (
    <div className={styles.goals}>
      <div>
        <h1>Resumo</h1>
        <p>{intro}</p>
      </div>
      {hasFailed && (
        <>
          <p role="alert" className="form-error">
            Não foi possível calcular o Mastery. Suas respostas continuam aqui.
          </p>
          <div>
            <button type="button" className="button" onClick={retry}>
              Tentar de novo
            </button>
          </div>
        </>
      )}
      {groups.map((group) => {
        const withSkills = group.tracks.filter((track) => track.skills.length > 0);
        if (withSkills.length === 0) return null;
        return (
          <section key={group.title} className={summaryStyles.group}>
            <h2>{group.title}</h2>
            {withSkills.map((track) => (
              <section key={track.slug} className={styles.card}>
                <h3>{track.title}</h3>
                <ul className={summaryStyles.skills}>
                  {track.skills.map((skill) => {
                    const answer = answers[skill.slug];
                    // O estado de uma Skill só depende da resposta dela: enquanto a prévia
                    // nova não chega, só a Skill alterada fica sem badge.
                    const upToDate = answer && preview?.answers[skill.slug] === answer;
                    return (
                      <SkillSummary
                        key={skill.slug}
                        skill={skill}
                        answer={answer}
                        state={upToDate ? preview.states.get(skill.slug) : undefined}
                        fallback={
                          !answer
                            ? "Não respondida"
                            : hasFailed
                              ? "Mastery indisponível"
                              : "Calculando…"
                        }
                        disabled={confirming}
                        onAnswer={(value) => onAnswersChange({ ...answers, [skill.slug]: value })}
                      />
                    );
                  })}
                </ul>
              </section>
            ))}
          </section>
        );
      })}
      {confirmFailed && (
        <p role="alert" className="form-error">
          Não foi possível confirmar. Suas respostas continuam aqui; tente de novo.
        </p>
      )}
      <div className={styles.actions}>
        <button type="button" className="button" disabled={confirming} onClick={onBack}>
          Voltar
        </button>
        {/* Só se confirma o que a tela mostra: a prévia tem de ser a das respostas atuais. */}
        <button
          type="button"
          className="button"
          disabled={!canConfirm || confirming || preview?.answers !== answers}
          onClick={handleConfirm}
        >
          {confirming ? "Confirmando…" : confirmLabel}
        </button>
      </div>
    </div>
  );
}

type SkillSummaryProps = {
  skill: Skill;
  answer: DiagnosticAnswer | undefined;
  state: MasteryState | undefined;
  /** No lugar do badge, enquanto não há estado para mostrar. */
  fallback: string;
  disabled: boolean;
  onAnswer: (answer: DiagnosticAnswer) => void;
};

function SkillSummary({ skill, answer, state, fallback, disabled, onAnswer }: SkillSummaryProps) {
  const id = useId();
  return (
    <li className={summaryStyles.skill}>
      <label htmlFor={id}>{skill.title}</label>
      <span role="status">
        {state ? (
          <MasteryBadge state={state} />
        ) : (
          <span className={summaryStyles.muted}>{fallback}</span>
        )}
      </span>
      <select
        id={id}
        value={answer ?? ""}
        disabled={disabled}
        onChange={(event) => onAnswer(event.target.value as DiagnosticAnswer)}
      >
        {!answer && (
          <option value="" disabled>
            Sem resposta
          </option>
        )}
        {ANSWER_OPTIONS.map(({ value, label }) => (
          <option key={value} value={value}>
            {label}
          </option>
        ))}
      </select>
      <PendingPrerequisites prerequisites={externalPrerequisites(skill)} />
    </li>
  );
}

/**
 * Pré-requisitos diretos dos Topics da Skill, sem repetir e sem os da própria Skill, que são só
 * a ordem interna dela. O status é progresso de conteúdo: a autoavaliação não os satisfaz.
 */
function externalPrerequisites(skill: Skill): Prerequisite[] {
  const topics = skill.modules.flatMap((module) => module.topics);
  const own = new Set(topics.map(({ id }) => id));
  const external = topics
    .flatMap((topic) => topic.prerequisites)
    .filter(({ id }) => !own.has(id));
  return [...new Map(external.map((prerequisite) => [prerequisite.id, prerequisite])).values()];
}
