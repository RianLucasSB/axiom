"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { formatMinutes } from "../session/[id]/format";
import cardStyles from "./dashboard.module.css";
import { fetchRecentSessions, type RecentSession } from "./recent-sessions-api";
import styles from "./recent-sessions-card.module.css";

type State =
  | { kind: "loading" }
  | { kind: "loaded"; sessions: RecentSession[] }
  | { kind: "error" };

export function RecentSessionsCard() {
  const [state, setState] = useState<State>({ kind: "loading" });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    fetchRecentSessions(controller.signal).then(
      (sessions) => {
        if (!controller.signal.aborted) setState({ kind: "loaded", sessions });
      },
      () => {
        if (controller.signal.aborted) return;
        // Uma falha ao atualizar não tira da tela as sessões já carregadas.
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
    <section className={cardStyles.card} aria-labelledby="recent-sessions-title">
      <h2 id="recent-sessions-title">Sessões recentes</h2>
      {state.kind === "loading" && <p>Carregando sessões recentes…</p>}
      {state.kind === "error" && (
        <>
          <p role="alert" className="form-error">
            Não foi possível carregar as sessões recentes.
          </p>
          <div>
            <button type="button" className="button" onClick={retry}>
              Tentar de novo
            </button>
          </div>
        </>
      )}
      {state.kind === "loaded" && state.sessions.length === 0 && (
        <p>
          Nenhuma sessão concluída ainda. Escolha um Topic no <Link href="/roadmap">Roadmap</Link>{" "}
          para iniciar uma Study Session.
        </p>
      )}
      {state.kind === "loaded" && state.sessions.length > 0 && (
        <ol className={styles.sessions}>
          {state.sessions.map((session) => (
            <SessionItem key={session.id} session={session} />
          ))}
        </ol>
      )}
    </section>
  );
}

function SessionItem({ session }: { session: RecentSession }) {
  const { activityTitle, endedOn, plannedDurationMinutes: planned } = session;
  return (
    <li>
      <p className={styles.muted}>
        <time dateTime={endedOn}>{formatDate(endedOn)}</time>
      </p>
      <h3>
        <Link href={`/topics/${session.topicSlug}`}>{session.topicTitle}</Link>
      </h3>
      {activityTitle !== null && <p>Activity: {activityTitle}</p>}
      <dl className={styles.durations}>
        <div>
          <dt>Planejado</dt>
          <dd>{planned === null ? "Sem duração planejada" : formatMinutes(planned)}</dd>
        </div>
        <div>
          <dt>Realizado</dt>
          <dd>{formatMinutes(session.actualDurationMinutes)}</dd>
        </div>
      </dl>
    </li>
  );
}

/** Sem `Date`, que mudaria o dia conforme o fuso do browser. */
function formatDate(date: string): string {
  return date.split("-").reverse().join("/");
}
