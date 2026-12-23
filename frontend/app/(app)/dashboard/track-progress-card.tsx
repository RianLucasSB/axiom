"use client";

import { useEffect, useState } from "react";
import cardStyles from "./dashboard.module.css";
import { fetchTrackProgress, type TrackProgress } from "./track-progress-api";
import styles from "./track-progress-card.module.css";

type State =
  | { kind: "loading" }
  | { kind: "loaded"; tracks: TrackProgress[] }
  | { kind: "error" };

export function TrackProgressCard() {
  const [state, setState] = useState<State>({ kind: "loading" });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    fetchTrackProgress(controller.signal).then(
      (tracks) => {
        if (!controller.signal.aborted) setState({ kind: "loaded", tracks });
      },
      () => {
        if (controller.signal.aborted) return;
        // Uma falha ao atualizar não tira da tela o progresso já carregado.
        setState((current) => (current.kind === "loaded" ? current : { kind: "error" }));
      },
    );
    return () => controller.abort();
  }, [attempt]);

  function retry() {
    setState({ kind: "loading" });
    setAttempt((current) => current + 1);
  }

  return (
    <section className={cardStyles.card} aria-labelledby="track-progress-title">
      <div>
        <h2 id="track-progress-title">Progresso de conteúdo por trilha</h2>
        <p className={styles.note}>Topics concluídos. Não mede o domínio das Skills.</p>
      </div>
      {state.kind === "loading" && <p>Carregando progresso…</p>}
      {state.kind === "error" && (
        <>
          <p role="alert" className="form-error">
            Não foi possível carregar o progresso.
          </p>
          <div>
            <button type="button" className="button" onClick={retry}>
              Tentar de novo
            </button>
          </div>
        </>
      )}
      {state.kind === "loaded" && <Tracks tracks={state.tracks} />}
    </section>
  );
}

/** O Inglês fica em um grupo próprio: nunca se mistura às trilhas técnicas (CONTEXT.md). */
function Tracks({ tracks }: { tracks: TrackProgress[] }) {
  if (tracks.length === 0) return <p>O currículo ainda não foi importado.</p>;
  return (
    <>
      <TrackGroup title="Trilhas técnicas" tracks={tracks.filter((t) => t.kind === "TECHNICAL")} />
      <TrackGroup title="Inglês" tracks={tracks.filter((t) => t.kind === "ENGLISH")} />
    </>
  );
}

function TrackGroup({ title, tracks }: { title: string; tracks: TrackProgress[] }) {
  if (tracks.length === 0) return null;
  return (
    <div className={styles.group}>
      <h3>{title}</h3>
      <ul className={styles.list}>
        {tracks.map((track) => (
          <TrackBar key={track.id} track={track} />
        ))}
      </ul>
    </div>
  );
}

function TrackBar({ track }: { track: TrackProgress }) {
  const { title, doneTopics, totalTopics } = track;
  const percent = percentDone(doneTopics, totalTopics);
  const count = `${doneTopics} de ${totalTopics} ${totalTopics === 1 ? "Topic" : "Topics"}`;
  return (
    <li className={styles.track}>
      <span className={styles.name}>{title}</span>
      <span className={styles.value}>
        <span className={styles.count}>{count}</span> {percent}%
      </span>
      <div
        role="progressbar"
        aria-label={title}
        aria-valuemin={0}
        aria-valuemax={100}
        aria-valuenow={percent}
        aria-valuetext={`${percent}%, ${count}`}
        className={styles.bar}
      >
        <div className={styles.fill} style={{ width: `${percent}%` }} />
      </div>
    </li>
  );
}

/** Arredonda para baixo, para que 100% signifique sempre trilha completa. */
function percentDone(done: number, total: number): number {
  return total === 0 ? 0 : Math.floor((done * 100) / total);
}
