"use client";

import { useEffect, useRef, useState } from "react";
import { StartSession } from "../../session/start-session";
import { fetchTopic, type Topic } from "./topic-api";
import { TopicActivities } from "./topic-activities";
import { TopicHeader } from "./topic-header";
import { TopicNotFound } from "./topic-not-found";
import { TopicObjectives } from "./topic-objectives";
import { TopicPrerequisites } from "./topic-prerequisites";
import { TopicProgressSection } from "./topic-progress";
import { TopicResources } from "./topic-resources";
import styles from "./topic.module.css";

type State =
  | { kind: "loading" }
  | { kind: "loaded"; topic: Topic }
  | { kind: "not_found" }
  | { kind: "error" };

/** Só busca o Topic e compõe as seções: cada uma fica no próprio arquivo. */
export function TopicDetail({ slug }: { slug: string }) {
  const [state, setState] = useState<State>({ kind: "loading" });
  const [attempt, setAttempt] = useState(0);
  const loading = useRef<AbortController | null>(null);

  useEffect(() => {
    const controller = new AbortController();
    loading.current = controller;
    fetchTopic(slug, controller.signal).then(
      (topic) => {
        if (controller.signal.aborted) return;
        setState(topic ? { kind: "loaded", topic } : { kind: "not_found" });
      },
      () => {
        if (controller.signal.aborted) return;
        // O efeito roda de novo ao voltar para a página: uma falha nessa hora
        // não tira da tela o Topic já carregado.
        setState((current) => (current.kind === "loaded" ? current : { kind: "error" }));
      },
    );
    return () => controller.abort();
  }, [slug, attempt]);

  if (state.kind === "loading") return <p>Carregando Topic…</p>;
  if (state.kind === "not_found") return <TopicNotFound />;
  if (state.kind === "error") {
    return (
      <>
        <p role="alert" className="form-error">
          Não foi possível carregar o Topic.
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
    );
  }

  const { topic } = state;

  return (
    <article className={styles.topic}>
      <TopicHeader topic={topic} />
      <TopicPrerequisites prerequisites={topic.prerequisites} />
      <TopicProgressSection
        slug={topic.slug}
        progress={topic.progress}
        onChange={(progress) => {
          // Uma busca ainda em curso pode trazer o progresso anterior a este.
          loading.current?.abort();
          setState({ kind: "loaded", topic: { ...topic, progress } });
        }}
      />
      <TopicObjectives objectives={topic.learningObjectives} />
      <TopicResources resources={topic.learningResources} />
      {/* O progresso do Topic é derivado no servidor: busca de novo, sem sair da tela. */}
      <TopicActivities
        slug={topic.slug}
        onStatusSaved={() => setAttempt((current) => current + 1)}
      />
      <StartSession origin={{ topicSlug: topic.slug }}>
        Iniciar Study Session neste Topic
      </StartSession>
    </article>
  );
}
