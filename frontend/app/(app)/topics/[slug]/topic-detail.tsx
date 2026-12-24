"use client";

import { useEffect, useRef, useState } from "react";
import { StartSession } from "../../session/start-session";
import { fetchTopic, type Topic, type TopicStatus } from "./topic-api";
import { TopicActivities } from "./topic-activities";
import { TopicHeader } from "./topic-header";
import { TopicNotFound } from "./topic-not-found";
import { TopicNotes } from "./topic-notes";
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
  const [starting, setStarting] = useState(false);
  const [removedResources, setRemovedResources] = useState(0);
  const loading = useRef<AbortController | null>(null);
  const resourceSaves = useRef(0);

  useEffect(() => {
    const controller = new AbortController();
    loading.current = controller;
    const savesBefore = resourceSaves.current;
    fetchTopic(slug, controller.signal).then(
      (topic) => {
        if (controller.signal.aborted) return;
        if (!topic) return setState({ kind: "not_found" });
        // Um status salvo durante esta leitura pode não estar nela: vale o que já está na tela.
        const outdated = resourceSaves.current !== savesBefore;
        setState((current) =>
          outdated && current.kind === "loaded"
            ? {
                kind: "loaded",
                topic: { ...topic, learningResources: current.topic.learningResources },
              }
            : { kind: "loaded", topic },
        );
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

  /** Parte do estado atual, não do renderizado: outra gravação pode terminar no meio. */
  function updateTopic(change: (topic: Topic) => Partial<Topic>) {
    setState((current) =>
      current.kind === "loaded"
        ? { kind: "loaded", topic: { ...current.topic, ...change(current.topic) } }
        : current,
    );
  }

  function resourceSaved(id: number, status: TopicStatus) {
    resourceSaves.current += 1;
    updateTopic(({ learningResources }) => ({
      learningResources: learningResources.map((resource) =>
        resource.id === id ? { ...resource, status } : resource,
      ),
    }));
  }

  /** Busca de novo: descarta uma leitura em curso, que pode ser anterior à edição. */
  function contentEdited(change: (topic: Topic) => Partial<Topic>) {
    updateTopic(change);
    setAttempt((current) => current + 1);
  }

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
      <TopicHeader
        topic={topic}
        onEdited={(values) => {
          updateTopic(() => values);
          // Busca de novo: descarta uma leitura em curso, que pode ser anterior à edição.
          setAttempt((current) => current + 1);
        }}
      />
      <TopicPrerequisites
        slug={topic.slug}
        prerequisites={topic.prerequisites}
        onChange={(change) => {
          updateTopic(({ prerequisites }) => ({ prerequisites: change(prerequisites) }));
          // Busca de novo: descarta uma leitura em curso, que pode ser anterior à mudança.
          setAttempt((current) => current + 1);
        }}
      />
      <TopicProgressSection
        slug={topic.slug}
        progress={topic.progress}
        onChange={(progress) => {
          // Uma busca ainda em curso pode trazer o progresso anterior a este.
          loading.current?.abort();
          updateTopic(() => ({ progress }));
        }}
      />
      <TopicObjectives
        slug={topic.slug}
        objectives={topic.learningObjectives}
        onEdited={(change) =>
          contentEdited(({ learningObjectives }) => ({
            learningObjectives: change(learningObjectives),
          }))
        }
      />
      <TopicResources
        slug={topic.slug}
        resources={topic.learningResources}
        onStatusSaved={resourceSaved}
        onEdited={(change) =>
          contentEdited(({ learningResources }) => ({
            learningResources: change(learningResources),
          }))
        }
        onRemoved={(id) => {
          contentEdited(({ learningResources }) => ({
            learningResources: learningResources.filter((resource) => resource.id !== id),
          }));
          setRemovedResources((current) => current + 1);
        }}
      />
      {/* O progresso do Topic é derivado no servidor: busca de novo, sem sair da tela. */}
      <TopicActivities
        slug={topic.slug}
        removedResources={removedResources}
        onStatusSaved={() => setAttempt((current) => current + 1)}
      />
      <StartSession
        origin={{ topicSlug: topic.slug }}
        open={starting}
        onOpenChange={setStarting}
      >
        Iniciar Study Session neste Topic
      </StartSession>
      <TopicNotes topicSlug={topic.slug} />
    </article>
  );
}
