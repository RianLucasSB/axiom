"use client";

import { useEffect, useState } from "react";
import { StartSession } from "../../session/start-session";
import {
  fetchActivities,
  saveActivityStatus,
  type Activity,
  type ActivityStatus,
} from "./activity-api";
import { ACTIVITY_ERROR_MESSAGES, RESOURCE_TYPE_LABELS } from "./messages";
import type { ProgressError } from "./topic-api";
import styles from "./topic.module.css";

type Props = {
  slug: string;
  /** Uma Activity mudou de status, o que pode mudar o progresso do Topic. */
  onStatusSaved: () => void;
};

type State =
  | { kind: "loading" }
  | { kind: "loaded"; activities: Activity[] }
  | { kind: "error" };

export function TopicActivities({ slug, onStatusSaved }: Props) {
  const [state, setState] = useState<State>({ kind: "loading" });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    fetchActivities(slug, controller.signal).then(
      (activities) => {
        if (!controller.signal.aborted) setState({ kind: "loaded", activities });
      },
      () => {
        if (controller.signal.aborted) return;
        // Como no Topic: uma falha ao voltar para a página não tira a lista da tela.
        setState((current) => (current.kind === "loaded" ? current : { kind: "error" }));
      },
    );
    return () => controller.abort();
  }, [slug, attempt]);

  function updateStatus(id: number, status: ActivityStatus) {
    setState((current) =>
      current.kind === "loaded"
        ? {
            kind: "loaded",
            activities: current.activities.map((activity) =>
              activity.id === id ? { ...activity, status } : activity,
            ),
          }
        : current,
    );
    onStatusSaved();
  }

  return (
    <section aria-labelledby="topic-activities" className={styles.section}>
      <h2 id="topic-activities">Activities</h2>
      {state.kind === "loading" && <p className={styles.muted}>Carregando Activities…</p>}
      {state.kind === "error" && (
        <>
          <p role="alert" className="form-error">
            Não foi possível carregar as Activities.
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
      )}
      {state.kind === "loaded" && (
        <ActivityList activities={state.activities} onSaved={updateStatus} />
      )}
    </section>
  );
}

type ListProps = {
  activities: Activity[];
  onSaved: (id: number, status: ActivityStatus) => void;
};

function ActivityList({ activities, onSaved }: ListProps) {
  if (activities.length === 0) {
    return <p className={styles.muted}>Este Topic ainda não tem Activities.</p>;
  }
  const done = activities.filter(({ status }) => status === "DONE").length;
  return (
    <>
      <p>
        {done} de {activities.length} {activities.length === 1 ? "concluída" : "concluídas"}
      </p>
      <ul className={styles.activities}>
        {activities.map((activity) => (
          <ActivityItem key={activity.id} activity={activity} onSaved={onSaved} />
        ))}
      </ul>
      <p className={styles.muted}>
        Começar uma Activity deixa o Topic em andamento. Concluir todas não conclui o Topic, nem
        altera o Mastery da Skill. A Study Session só registra tempo de estudo: iniciar uma não muda
        o status da Activity nem do Topic.
      </p>
    </>
  );
}

/** Cada item salva por conta própria: dá para marcar outro enquanto um ainda está salvando. */
function ActivityItem({ activity, onSaved }: { activity: Activity } & Pick<ListProps, "onSaved">) {
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<ProgressError | null>(null);
  const { id, type, title, estimatedDurationMinutes, status } = activity;

  async function save(next: ActivityStatus) {
    setSaving(true);
    setError(null);
    const result = await saveActivityStatus(id, next);
    if (result.kind === "ok") onSaved(id, result.status);
    else setError(result.error);
    setSaving(false);
  }

  return (
    <li className={styles.activityItem}>
      <label className={styles.activity}>
        <input
          type="checkbox"
          checked={status === "DONE"}
          disabled={saving}
          onChange={(event) => save(event.target.checked ? "DONE" : "NOT_STARTED")}
        />
        <span>{title}</span>
        <span className={styles.muted}>
          {RESOURCE_TYPE_LABELS[type]} · {formatDuration(estimatedDurationMinutes)}
          {status === "IN_PROGRESS" && " · Em andamento"}
        </span>
      </label>
      {error && (
        <p role="alert" className="form-error">
          {ACTIVITY_ERROR_MESSAGES[error]}
        </p>
      )}
      <StartSession origin={{ activityId: id }} label={`Iniciar Study Session: ${title}`}>
        Iniciar Study Session
      </StartSession>
    </li>
  );
}

function formatDuration(minutes: number): string {
  const hours = Math.floor(minutes / 60);
  const rest = minutes % 60;
  return [hours > 0 && `${hours} h`, rest > 0 && `${rest} min`].filter(Boolean).join(" ");
}
