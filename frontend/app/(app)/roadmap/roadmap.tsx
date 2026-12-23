"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { useReloadMastery } from "@/components/mastery";
import { fetchCurriculumTree, type LearningTrack } from "./curriculum-api";
import { RefreshTreeContext } from "./refresh-tree";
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

  const reloadMastery = useReloadMastery();
  const lastRefresh = useRef(0);
  const refreshTree = useCallback(async () => {
    const refresh = ++lastRefresh.current;
    try {
      // O Mastery vem junto, para que uma Skill nova já apareça com o estado dela.
      const [tracks] = await Promise.all([fetchCurriculumTree(), reloadMastery()]);
      // Uma resposta antiga não pode desfazer a de uma busca iniciada depois.
      if (refresh === lastRefresh.current) setState({ kind: "loaded", tracks });
      return true;
    } catch {
      return false;
    }
  }, [reloadMastery]);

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
    <RefreshTreeContext value={refreshTree}>
      <div className={styles.roadmap}>
        <TrackGroup
          title="Currículo técnico"
          tracks={tracks.filter((track) => track.kind !== "ENGLISH")}
        />
        <TrackGroup title="Inglês" tracks={tracks.filter((track) => track.kind === "ENGLISH")} />
      </div>
    </RefreshTreeContext>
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
