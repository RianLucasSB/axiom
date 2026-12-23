"use client";

import { useEffect, useState } from "react";
import { fetchCurriculumTree, type LearningTrack } from "./curriculum-api";
import styles from "./roadmap.module.css";
import { TrackNode } from "./track-node";

type State =
  | { kind: "loading" }
  | { kind: "loaded"; tracks: LearningTrack[] }
  | { kind: "error" };

export function Roadmap() {
  const [state, setState] = useState<State>({ kind: "loading" });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    fetchCurriculumTree(controller.signal).then(
      (tracks) => {
        if (!controller.signal.aborted) setState({ kind: "loaded", tracks });
      },
      () => {
        if (controller.signal.aborted) return;
        // O efeito roda de novo ao voltar para a página: uma falha nessa hora
        // não tira da tela a árvore já carregada.
        setState((current) => (current.kind === "loaded" ? current : { kind: "error" }));
      },
    );
    return () => controller.abort();
  }, [attempt]);

  if (state.kind === "loading") return <p>Carregando currículo…</p>;
  if (state.kind === "error") {
    return (
      <>
        <p role="alert" className="form-error">
          Não foi possível carregar o currículo.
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

  const { tracks } = state;

  if (tracks.length === 0) {
    return (
      <section className={styles.empty}>
        <h2>Nenhum currículo importado</h2>
        <p>
          As Learning Tracks aparecem aqui depois que o currículo é importado, com o comando
          administrativo <code>import-curriculum</code>.
        </p>
      </section>
    );
  }

  // O Inglês é uma trilha independente, nunca misturada ao currículo técnico (CONTEXT.md).
  return (
    <div className={styles.roadmap}>
      <TrackGroup
        title="Currículo técnico"
        tracks={tracks.filter((track) => track.kind !== "ENGLISH")}
      />
      <TrackGroup title="Inglês" tracks={tracks.filter((track) => track.kind === "ENGLISH")} />
    </div>
  );
}

function TrackGroup({ title, tracks }: { title: string; tracks: LearningTrack[] }) {
  if (tracks.length === 0) return null;
  return (
    <section aria-label={title} className={styles.group}>
      <h2>{title}</h2>
      {tracks.map((track) => (
        <TrackNode key={track.id} track={track} />
      ))}
    </section>
  );
}
