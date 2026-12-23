"use client";

import { useEffect, useState } from "react";
import { createTask, TASK_ERROR_MESSAGES, type Task, type TaskError } from "@/components/tasks";
import { formatMinutes } from "../session/[id]/format";
import { fetchActivities, type Activity } from "../topics/[slug]/activity-api";
import { LoadError } from "./load-error";
import styles from "./plan.module.css";
import type { TopicChoice } from "./use-topic-choice";

type AddProps = {
  day: string;
  /** Ids das Activities que já estão no plano do dia. */
  planned: number[];
  onAdded: (task: Task) => void;
  /** A Activity já estava no plano: a lista na tela está desatualizada. */
  onConflict: () => void;
};

type Props = AddProps & {
  topicChoice: TopicChoice;
  /** Muda quando uma Task vinculada é concluída, porque isso conclui a Activity. */
  completions: number;
};

export function ActivityPicker({ topicChoice, completions, ...addProps }: Props) {
  const { state, selected, select, retry } = topicChoice;
  return (
    <section aria-labelledby="activity-picker-title" className={styles.section}>
      <h2 id="activity-picker-title">Adicionar Activity</h2>
      {state.kind === "loading" && <p className={styles.muted}>Carregando Topics…</p>}
      {state.kind === "error" && (
        <LoadError message="Não foi possível carregar os Topics." onRetry={retry} />
      )}
      {state.kind === "loaded" && selected === null && (
        <p className={styles.muted}>Não há Topics no currículo.</p>
      )}
      {state.kind === "loaded" && selected !== null && (
        <>
          <label className={styles.field}>
            Topic
            <select value={selected} onChange={(event) => select(event.target.value)}>
              {state.groups.map(({ label, topics }) => (
                <optgroup key={label} label={label}>
                  {topics.map(({ slug, title }) => (
                    <option key={slug} value={slug}>
                      {title}
                    </option>
                  ))}
                </optgroup>
              ))}
            </select>
          </label>
          {/* A key descarta as Activities do Topic anterior. */}
          <TopicActivities key={selected} slug={selected} completions={completions} {...addProps} />
        </>
      )}
    </section>
  );
}

type State = { kind: "loading" } | { kind: "loaded"; activities: Activity[] } | { kind: "error" };

function TopicActivities({
  slug,
  completions,
  planned,
  ...addProps
}: AddProps & { slug: string; completions: number }) {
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
        setState((current) => (current.kind === "loaded" ? current : { kind: "error" }));
      },
    );
    return () => controller.abort();
  }, [slug, attempt, completions]);

  if (state.kind === "loading") return <p className={styles.muted}>Carregando Activities…</p>;
  if (state.kind === "error") {
    return (
      <LoadError
        message="Não foi possível carregar as Activities."
        onRetry={() => {
          setState({ kind: "loading" });
          setAttempt((current) => current + 1);
        }}
      />
    );
  }
  if (state.activities.length === 0) {
    return (
      <p className={styles.muted}>
        Este Topic não tem Activities. Escolha outro Topic ou adicione uma Task avulsa.
      </p>
    );
  }
  return (
    <ul className={styles.activities}>
      {state.activities.map((activity) => (
        <ActivityOption
          key={activity.id}
          activity={activity}
          planned={planned.includes(activity.id)}
          {...addProps}
        />
      ))}
    </ul>
  );
}

function ActivityOption({
  activity,
  planned,
  day,
  onAdded,
  onConflict,
}: Omit<AddProps, "planned"> & { activity: Activity; planned: boolean }) {
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<TaskError | null>(null);
  const { id, title, estimatedDurationMinutes, status } = activity;

  async function add() {
    setPending(true);
    setError(null);
    const result = await createTask({ date: day, sourceActivityId: id });
    if (result.kind === "ok") {
      onAdded(result.task);
    } else {
      setError(result.error);
      if (result.error === "activity_already_planned") onConflict();
    }
    setPending(false);
  }

  return (
    <li className={styles.activity}>
      <div>
        {title}{" "}
        <span className={styles.muted}>
          ({formatMinutes(estimatedDurationMinutes)}
          {status === "DONE" && " · Activity já concluída"})
        </span>
      </div>
      <button
        type="button"
        className="button"
        aria-label={planned ? `${title} já está no plano` : `Adicionar ${title}`}
        disabled={planned || pending}
        onClick={add}
      >
        {planned ? "No plano" : pending ? "Adicionando…" : "Adicionar"}
      </button>
      {error && (
        <p role="alert" className="form-error">
          {TASK_ERROR_MESSAGES[error]}
        </p>
      )}
    </li>
  );
}
