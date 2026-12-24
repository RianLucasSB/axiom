"use client";

import Link from "next/link";
import { Fragment, useEffect, useId, useState, type SubmitEvent } from "react";
import { fetchCurriculumTree, type LearningTrack } from "../../roadmap/curriculum-api";
import styles from "./activity-edit.module.css";
import type { Prerequisite } from "./topic-api";
import {
  addPrerequisite,
  type AddPrerequisiteResult,
  type PrerequisiteError,
} from "./topic-prerequisites-api";

export const PREREQUISITE_ERROR_MESSAGES: Record<PrerequisiteError, string> = {
  unauthenticated: "Sua sessão terminou. Entre de novo para continuar.",
  not_found: "Este Topic não existe mais.",
  prerequisite_not_found: "O Topic escolhido não existe mais. Escolha outro.",
  unavailable: "Não foi possível salvar os pré-requisitos agora. Tente de novo.",
};

type Props = {
  slug: string;
  prerequisites: Prerequisite[];
  onAdded: (prerequisites: Prerequisite[]) => void;
  onCancel: () => void;
};

type Failure = Exclude<AddPrerequisiteResult, { kind: "ok" }>;

/** Escolha de um Topic do currículo como pré-requisito. Quem detecta ciclos é o backend. */
export function TopicPrerequisiteForm({ slug, prerequisites, onAdded, onCancel }: Props) {
  const [tracks, setTracks] = useState<LearningTrack[] | "loading" | "error">("loading");
  const [attempt, setAttempt] = useState(0);
  const [failure, setFailure] = useState<Failure | null>(null);
  const [pending, setPending] = useState(false);
  const id = useId();

  useEffect(() => {
    const controller = new AbortController();
    fetchCurriculumTree(controller.signal).then(
      (loaded) => {
        if (!controller.signal.aborted) setTracks(loaded);
      },
      () => {
        if (!controller.signal.aborted) setTracks("error");
      },
    );
    return () => controller.abort();
  }, [attempt]);

  async function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    const chosen = String(new FormData(event.currentTarget).get("prerequisite"));
    setPending(true);
    setFailure(null);
    const result = await addPrerequisite(slug, chosen);
    if (result.kind === "ok") {
      onAdded(result.prerequisites);
      return;
    }
    setFailure(result);
    setPending(false);
  }

  const cancel = (
    <button type="button" className="button" disabled={pending} onClick={onCancel}>
      Cancelar
    </button>
  );

  if (tracks === "loading") return <p>Carregando Topics…</p>;
  if (tracks === "error") {
    return (
      <div className={styles.form}>
        <p role="alert" className="form-error">
          Não foi possível carregar os Topics.
        </p>
        <div className={styles.actions}>
          <button
            type="button"
            className="button"
            onClick={() => {
              setTracks("loading");
              setAttempt((current) => current + 1);
            }}
          >
            Tentar de novo
          </button>
          {cancel}
        </div>
      </div>
    );
  }

  const unavailable = new Set([slug, ...prerequisites.map((prerequisite) => prerequisite.slug)]);
  const groups = tracks.flatMap((track) =>
    track.skills.flatMap((skill) => {
      const topics = skill.modules
        .flatMap((module) => module.topics)
        .filter((topic) => !unavailable.has(topic.slug));
      return topics.length > 0
        ? [{ id: skill.id, label: `${track.title} › ${skill.title}`, topics }]
        : [];
    }),
  );

  if (groups.length === 0) {
    return (
      <div className={styles.form}>
        <p>Não há outro Topic para escolher.</p>
        <div className={styles.actions}>{cancel}</div>
      </div>
    );
  }

  return (
    <form className={styles.form} aria-label="Adicionar pré-requisito" onSubmit={handleSubmit}>
      <label htmlFor={`${id}-topic`}>
        Topic a estudar antes deste
        <select
          id={`${id}-topic`}
          name="prerequisite"
          defaultValue=""
          required
          autoFocus
          onChange={() => setFailure(null)}
        >
          <option value="" disabled>
            Escolha um Topic
          </option>
          {groups.map((group) => (
            <optgroup key={group.id} label={group.label}>
              {group.topics.map((topic) => (
                <option key={topic.id} value={topic.slug}>
                  {topic.title}
                </option>
              ))}
            </optgroup>
          ))}
        </select>
      </label>
      {failure && (
        <div role="alert" className="form-error">
          {failure.kind === "cycle" ? (
            <CycleExplanation cycle={failure.cycle} />
          ) : (
            PREREQUISITE_ERROR_MESSAGES[failure.error]
          )}
        </div>
      )}
      <div className={styles.actions}>
        <button type="submit" className="button" disabled={pending}>
          {pending ? "Adicionando…" : "Adicionar"}
        </button>
        {cancel}
      </div>
    </form>
  );
}

function CycleExplanation({ cycle }: { cycle: { slug: string; title: string }[] }) {
  return (
    <>
      <p>
        Não dá para adicionar: os pré-requisitos formariam um ciclo, e nenhum destes Topics poderia
        ser estudado primeiro.
      </p>
      <p>
        {cycle.map(({ slug, title }, index) => (
          <Fragment key={index}>
            {index > 0 && (index === 1 ? " depende de " : ", que depende de ")}
            <Link href={`/topics/${slug}`}>{title}</Link>
          </Fragment>
        ))}
        .
      </p>
      <p>Escolha outro Topic ou remova antes um dos pré-requisitos desse caminho.</p>
    </>
  );
}
