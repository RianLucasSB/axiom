"use client";

import { useEffect, useState } from "react";
import { StartSession } from "../../session/start-session";
import { ActivityActions } from "./activity-actions";
import {
  fetchActivities,
  saveActivityStatus,
  type Activity,
  type ActivityStatus,
} from "./activity-api";
import { ActivityForm } from "./activity-form";
import { ACTIVITY_ERROR_MESSAGES, RESOURCE_TYPE_LABELS } from "./messages";
import type { ProgressError } from "./topic-api";
import styles from "./topic.module.css";

type Props = {
  slug: string;
  /** Quantos recursos foram excluídos nesta tela. Cada um pode ter levado a Activity gerada dele. */
  removedResources?: number;
  /** Uma Activity mudou de status ou foi removida, o que pode mudar o progresso do Topic. */
  onStatusSaved: () => void;
};

type State =
  | { kind: "loading" }
  | { kind: "loaded"; activities: Activity[] }
  | { kind: "error" };

/** O que está aberto na lista. Só uma coisa por vez, para não descartar um rascunho. */
type Open = { kind: "new" } | { kind: "edit" | "remove" | "start"; id: number } | null;

export function TopicActivities({ slug, removedResources, onStatusSaved }: Props) {
  const [state, setState] = useState<State>({ kind: "loading" });
  const [attempt, setAttempt] = useState(0);
  const [open, setOpen] = useState<Open>(null);

  useEffect(() => {
    const controller = new AbortController();
    fetchActivities(slug, controller.signal).then(
      (activities) => {
        if (controller.signal.aborted) return;
        setState({ kind: "loaded", activities });
        // O que estava aberto em uma Activity que saiu da lista não tem mais onde aparecer.
        setOpen((current) =>
          current && "id" in current && !activities.some(({ id }) => id === current.id)
            ? null
            : current,
        );
      },
      () => {
        if (controller.signal.aborted) return;
        // Como no Topic: uma falha ao voltar para a página não tira a lista da tela.
        setState((current) => (current.kind === "loaded" ? current : { kind: "error" }));
      },
    );
    return () => controller.abort();
  }, [slug, attempt, removedResources]);

  function change(update: (activities: Activity[]) => Activity[]) {
    setState((current) =>
      current.kind === "loaded"
        ? { kind: "loaded", activities: update(current.activities) }
        : current,
    );
  }

  function updateStatus(id: number, status: ActivityStatus) {
    change((activities) =>
      activities.map((activity) => (activity.id === id ? { ...activity, status } : activity)),
    );
    onStatusSaved();
  }

  /** Fecha o que está aberto e busca a lista de novo, porque a ordem vem do backend. */
  function close() {
    setOpen(null);
    setAttempt((current) => current + 1);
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
        <>
          <ActivityList
            slug={slug}
            activities={state.activities}
            open={open}
            onOpen={setOpen}
            onStartOpenChange={(id, starting) =>
              // Abrir espera uma resposta da API: nesse meio tempo, outra coisa pode ter sido aberta.
              setOpen((current) => {
                if (starting) return current ?? { kind: "start", id };
                return current?.kind === "start" && current.id === id ? null : current;
              })
            }
            onClose={close}
            onSaved={updateStatus}
            onEdited={(saved) => {
              change((activities) =>
                activities.map((activity) => (activity.id === saved.id ? saved : activity)),
              );
              close();
            }}
            onRemoved={(id) => {
              change((activities) => activities.filter((activity) => activity.id !== id));
              close();
              onStatusSaved();
            }}
          />
          {open?.kind === "new" ? (
            <ActivityForm
              topicSlug={slug}
              onSaved={(created) => {
                change((activities) => [...activities, created]);
                close();
              }}
              onCancel={close}
            />
          ) : (
            <div>
              <button
                type="button"
                className="button"
                disabled={open !== null}
                onClick={() => setOpen({ kind: "new" })}
              >
                Nova Activity
              </button>
            </div>
          )}
        </>
      )}
    </section>
  );
}

type ListProps = {
  slug: string;
  activities: Activity[];
  open: Open;
  onOpen: (open: Open) => void;
  onStartOpenChange: (id: number, open: boolean) => void;
  onClose: () => void;
  onSaved: (id: number, status: ActivityStatus) => void;
  onEdited: (activity: Activity) => void;
  onRemoved: (id: number) => void;
};

function ActivityList({ activities, ...item }: ListProps) {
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
          <ActivityItem key={activity.id} activity={activity} {...item} />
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
function ActivityItem({
  slug,
  activity,
  open,
  onOpen,
  onStartOpenChange,
  onClose,
  onSaved,
  onEdited,
  onRemoved,
}: { activity: Activity } & Omit<ListProps, "activities">) {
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

  if (open?.kind === "edit" && open.id === id) {
    return (
      <li>
        <ActivityForm topicSlug={slug} activity={activity} onSaved={onEdited} onCancel={onClose} />
      </li>
    );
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
      <StartSession
        origin={{ activityId: id }}
        label={`Iniciar Study Session: ${title}`}
        estimatedMinutes={estimatedDurationMinutes}
        open={open?.kind === "start" && open.id === id}
        onOpenChange={(starting) => onStartOpenChange(id, starting)}
        disabled={open !== null}
      >
        Iniciar Study Session
      </StartSession>
      <ActivityActions
        activity={activity}
        disabled={open !== null}
        confirming={open?.kind === "remove" && open.id === id}
        onEdit={() => onOpen({ kind: "edit", id })}
        onRemove={() => onOpen({ kind: "remove", id })}
        onRemoved={() => onRemoved(id)}
        onCancelRemove={onClose}
      />
    </li>
  );
}

function formatDuration(minutes: number): string {
  const hours = Math.floor(minutes / 60);
  const rest = minutes % 60;
  return [hours > 0 && `${hours} h`, rest > 0 && `${rest} min`].filter(Boolean).join(" ");
}
