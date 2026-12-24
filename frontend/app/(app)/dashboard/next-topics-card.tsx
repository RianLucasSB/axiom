"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import cardStyles from "./dashboard.module.css";
import { fetchNextTopics, type NextTopic } from "./next-topics-api";
import styles from "./next-topics-card.module.css";

type State =
  | { kind: "loading" }
  | { kind: "loaded"; topics: NextTopic[] }
  | { kind: "error" };

type Props = {
  /** Trocar o valor busca as sugestões de novo, mantendo as atuais na tela até a resposta. */
  version?: number;
};

export function NextTopicsCard({ version }: Props) {
  const [state, setState] = useState<State>({ kind: "loading" });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    fetchNextTopics(controller.signal).then(
      (topics) => {
        if (!controller.signal.aborted) setState({ kind: "loaded", topics });
      },
      () => {
        if (controller.signal.aborted) return;
        // Uma falha ao atualizar não tira da tela as sugestões já carregadas.
        setState((current) => (current.kind === "loaded" ? current : { kind: "error" }));
      },
    );
    return () => controller.abort();
  }, [attempt, version]);

  function retry() {
    setState({ kind: "loading" });
    setAttempt((current) => current + 1);
  }

  return (
    <section className={cardStyles.card} aria-labelledby="next-topics-title">
      <h2 id="next-topics-title">Próximas atividades</h2>
      {state.kind === "loading" && <p>Carregando próximas atividades…</p>}
      {state.kind === "error" && (
        <>
          <p role="alert" className="form-error">
            Não foi possível carregar as próximas atividades.
          </p>
          <div>
            <button type="button" className="button" onClick={retry}>
              Tentar de novo
            </button>
          </div>
        </>
      )}
      {state.kind === "loaded" && state.topics.length === 0 && (
        <p>Nada a sugerir: não há Topics pendentes no currículo.</p>
      )}
      {state.kind === "loaded" &&
        state.topics.map((topic) => <Suggestion key={topic.slug} topic={topic} />)}
    </section>
  );
}

function Suggestion({ topic }: { topic: NextTopic }) {
  return (
    <div className={styles.topic}>
      <p className={styles.muted}>{topic.trackTitle}</p>
      <h3>
        <Link href={`/topics/${topic.slug}`}>{topic.title}</Link>
      </h3>
      <p className={styles.muted}>Por que agora: {reason(topic)}</p>
      {topic.activities.length === 0 ? (
        <p>Este Topic não tem Activities pendentes. Abra o Topic para continuar.</p>
      ) : (
        <ul className={styles.activities}>
          {topic.activities.map(({ id, title, estimatedDurationMinutes }) => (
            <li key={id}>
              {title}{" "}
              <span className={styles.muted}>({formatDuration(estimatedDurationMinutes)})</span>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

function reason({ trackKind, inProgress, satisfiedPrerequisites }: NextTopic): string {
  const scope = trackKind === "ENGLISH" ? "do Inglês" : "das trilhas técnicas";
  const started = inProgress ? "Você já começou este Topic. " : "";
  const first = `${started}É o primeiro Topic disponível ${scope}`;
  if (satisfiedPrerequisites.length === 0) return `${first} e não tem pré-requisitos.`;
  const done =
    satisfiedPrerequisites.length === 1 ? "o pré-requisito concluído" : "os pré-requisitos concluídos";
  const titles = satisfiedPrerequisites.map((title) => `“${title}”`).join(", ");
  return `${first} com ${done}: ${titles}.`;
}

function formatDuration(minutes: number): string {
  const hours = Math.floor(minutes / 60);
  const rest = minutes % 60;
  return [hours > 0 && `${hours} h`, rest > 0 && `${rest} min`].filter(Boolean).join(" ");
}
