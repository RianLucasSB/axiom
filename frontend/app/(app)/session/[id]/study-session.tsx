"use client";

import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import { StudyNotes } from "@/components/study-notes";
import { formatMinutes } from "./format";
import { ACTION_ERROR_MESSAGES, STATUS_LABELS } from "./messages";
import {
  changeSession,
  fetchSession,
  type ActionError,
  type Reading,
  type SessionAction,
} from "./session-api";
import { SessionNotFound } from "./session-not-found";
import { SessionSummary } from "./session-summary";
import { SessionTimer } from "./session-timer";
import styles from "./session.module.css";

type State =
  | { kind: "loading" }
  | { kind: "loaded"; reading: Reading }
  | { kind: "not_found" }
  | { kind: "error" };

/**
 * Outra aba pode mudar a sessão, e `performance.now()` pode parar enquanto o computador dorme.
 * Reler de tempos em tempos corrige os dois casos.
 */
const REFRESH_MS = 30_000;

const toState = (reading: Reading | null): State =>
  reading ? { kind: "loaded", reading } : { kind: "not_found" };

/** O estado vem sempre do servidor; aqui só se soma o tempo desde a última resposta. */
export function StudySession({ id }: { id: string }) {
  const [state, setState] = useState<State>({ kind: "loading" });
  const [attempt, setAttempt] = useState(0);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<Exclude<ActionError, "not_found"> | null>(null);
  // Muda no início e no fim de cada ação: uma leitura que cruzou com ela pode trazer o estado
  // anterior e é descartada.
  const actionMarks = useRef(0);

  useEffect(() => {
    let controller = new AbortController();
    let settled = false;

    function refresh() {
      controller.abort();
      controller = new AbortController();
      const { signal } = controller;
      const mark = actionMarks.current;
      const isStale = () => signal.aborted || mark !== actionMarks.current;
      fetchSession(id, signal).then(
        (reading) => {
          if (isStale()) return;
          settled = !reading || reading.session.status === "completed";
          setState(toState(reading));
        },
        () => {
          if (isStale()) return;
          // Uma falha passageira não tira da tela o cronômetro já carregado.
          setState((current) => (current.kind === "loaded" ? current : { kind: "error" }));
        },
      );
    }
    function refreshIfVisible() {
      if (!settled && document.visibilityState === "visible") refresh();
    }

    refresh();
    const interval = setInterval(refreshIfVisible, REFRESH_MS);
    document.addEventListener("visibilitychange", refreshIfVisible);
    return () => {
      controller.abort();
      clearInterval(interval);
      document.removeEventListener("visibilitychange", refreshIfVisible);
    };
  }, [id, attempt]);

  async function change(action: SessionAction) {
    setSaving(true);
    setError(null);
    actionMarks.current++;
    const result = await changeSession(id, action);
    if (result.kind === "ok") {
      setState(toState(result.reading));
    } else if (result.error === "not_found") {
      setState({ kind: "not_found" });
    } else if (result.error === "conflict") {
      try {
        setState(toState(await fetchSession(id)));
        setError("conflict");
      } catch {
        setError("unavailable");
      }
    } else {
      setError(result.error);
    }
    actionMarks.current++;
    setSaving(false);
  }

  if (state.kind === "loading") return <p>Carregando Study Session…</p>;
  if (state.kind === "not_found") return <SessionNotFound />;
  if (state.kind === "error") {
    return (
      <>
        <p role="alert" className="form-error">
          Não foi possível carregar a Study Session.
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

  const { session } = state.reading;
  const paused = session.status === "paused";

  return (
    <article className={styles.session}>
      <header className={styles.section}>
        <h1>Study Session</h1>
        <p role="status">
          <strong>{STATUS_LABELS[session.status]}</strong>
        </p>
        <dl className={styles.details}>
          <div>
            <dt>Topic</dt>
            <dd>
              <Link href={`/topics/${session.topicSlug}`}>{session.topicTitle}</Link>
            </dd>
          </div>
          {session.activityTitle !== null && (
            <div>
              <dt>Activity</dt>
              <dd>{session.activityTitle}</dd>
            </div>
          )}
          {session.status !== "completed" && session.plannedDurationMinutes !== null && (
            <div>
              <dt>Planejado</dt>
              <dd>{formatMinutes(session.plannedDurationMinutes)}</dd>
            </div>
          )}
        </dl>
      </header>
      {session.status === "completed" ? (
        <SessionSummary session={session} />
      ) : (
        <section aria-label="Cronômetro" className={styles.section}>
          <SessionTimer reading={state.reading} />
          <div className={styles.actions}>
            <button
              type="button"
              className="button"
              disabled={saving}
              onClick={() => change(paused ? "resume" : "pause")}
            >
              {paused ? "Retomar" : "Pausar"}
            </button>
            <button
              type="button"
              className="button"
              disabled={saving}
              onClick={() => change("finish")}
            >
              Concluir sessão
            </button>
          </div>
        </section>
      )}
      {error && (
        <p role="alert" className="form-error">
          {ACTION_ERROR_MESSAGES[error]}
        </p>
      )}
      {/* Sempre montado, em qualquer estado da sessão: desmontar perderia o rascunho da nota. */}
      <section aria-labelledby="session-notes" className={styles.section}>
        <h2 id="session-notes">Notas desta sessão</h2>
        <StudyNotes topicSlug={session.topicSlug} studySessionId={session.id} />
      </section>
    </article>
  );
}
