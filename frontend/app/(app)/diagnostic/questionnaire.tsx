import { useId, useRef, useState } from "react";
import type { LearningTrack, Skill } from "../roadmap/curriculum-api";
import {
  ANSWER_OPTIONS,
  countAnswered,
  type DiagnosticAnswer,
  type DiagnosticAnswers,
} from "./answers";
import styles from "./questionnaire.module.css";

type Props = {
  tracks: LearningTrack[];
  answers: DiagnosticAnswers;
  /** Recebe todas as respostas, já com a nova. */
  onChange: (answers: DiagnosticAnswers) => void;
};

/**
 * Questionário do Diagnostic: uma pergunta por Skill, uma Learning Track por vez. Não busca
 * nem grava nada: quem o usa fornece o currículo e guarda as respostas.
 */
export function DiagnosticQuestionnaire({ tracks, answers, onChange }: Props) {
  const [selected, setSelected] = useState<string | null>(null);
  const heading = useRef<HTMLHeadingElement>(null);

  // O Inglês é uma trilha independente, nunca misturada ao currículo técnico (CONTEXT.md).
  const withSkills = tracks.filter((track) => track.skills.length > 0);
  const technical = withSkills.filter((track) => track.kind !== "ENGLISH");
  const english = withSkills.filter((track) => track.kind === "ENGLISH");
  const ordered = [...technical, ...english];

  if (ordered.length === 0) return null;

  const index = Math.max(
    0,
    ordered.findIndex((track) => track.slug === selected),
  );
  const current = ordered[index];
  const following = ordered.at(index + 1);
  const skills = ordered.flatMap((track) => track.skills);
  const answered = countAnswered(skills, answers);

  function goToNextTrack(track: LearningTrack) {
    setSelected(track.slug);
    // O botão fica no fim da trilha; o foco leva teclado e rolagem ao começo da próxima.
    heading.current?.focus();
  }

  return (
    <div className={styles.questionnaire}>
      <label className={styles.progress}>
        <span>
          {answered} de {skills.length} Skills respondidas
        </span>
        <progress value={answered} max={skills.length} />
      </label>
      <nav aria-label="Learning Tracks" className={styles.nav}>
        <TrackGroup
          title="Currículo técnico"
          tracks={technical}
          current={current}
          answers={answers}
          onSelect={setSelected}
        />
        <TrackGroup
          title="Inglês"
          tracks={english}
          current={current}
          answers={answers}
          onSelect={setSelected}
        />
      </nav>
      <section className={styles.track}>
        <h2 ref={heading} tabIndex={-1}>
          {current.title}
        </h2>
        {current.skills.map((skill) => (
          <SkillQuestion
            key={skill.slug}
            skill={skill}
            answer={answers[skill.slug]}
            onAnswer={(answer) => onChange({ ...answers, [skill.slug]: answer })}
          />
        ))}
        {following && (
          <div>
            <button type="button" className="button" onClick={() => goToNextTrack(following)}>
              Próxima trilha: {following.title}
            </button>
          </div>
        )}
      </section>
    </div>
  );
}

type TrackGroupProps = {
  title: string;
  tracks: LearningTrack[];
  current: LearningTrack;
  answers: DiagnosticAnswers;
  onSelect: (slug: string) => void;
};

function TrackGroup({ title, tracks, current, answers, onSelect }: TrackGroupProps) {
  const id = useId();
  if (tracks.length === 0) return null;
  return (
    <div>
      <p id={id} className={styles.muted}>
        {title}
      </p>
      <ul aria-labelledby={id}>
        {tracks.map((track) => (
          <li key={track.slug}>
            <button
              type="button"
              aria-current={track === current ? "true" : undefined}
              onClick={() => onSelect(track.slug)}
            >
              {track.title}{" "}
              <span className={styles.muted}>
                {countAnswered(track.skills, answers)}/{track.skills.length}
              </span>
            </button>
          </li>
        ))}
      </ul>
    </div>
  );
}

type SkillQuestionProps = {
  skill: Skill;
  answer: DiagnosticAnswer | undefined;
  onAnswer: (answer: DiagnosticAnswer) => void;
};

function SkillQuestion({ skill, answer, onAnswer }: SkillQuestionProps) {
  const id = useId();
  return (
    <fieldset className={styles.skill} aria-describedby={id}>
      <legend>{skill.title}</legend>
      <p id={id} className={styles.muted}>
        {skill.description}
      </p>
      <div className={styles.options}>
        {ANSWER_OPTIONS.map(({ value, label }) => (
          <label key={value}>
            <input
              type="radio"
              name={`${id}-answer`}
              value={value}
              checked={answer === value}
              onChange={() => onAnswer(value)}
            />
            {label}
          </label>
        ))}
      </div>
    </fieldset>
  );
}
