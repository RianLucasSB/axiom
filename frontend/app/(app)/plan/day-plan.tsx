"use client";

import { useEffect, useState } from "react";
import { fetchTasksOfDay, formatDay, TaskList, type Task } from "@/components/tasks";
import { ActivityPicker } from "./activity-picker";
import { LoadError } from "./load-error";
import { NewTaskForm } from "./new-task-form";
import styles from "./plan.module.css";
import type { TopicChoice } from "./use-topic-choice";

type Props = { day: string; isToday: boolean; topicChoice: TopicChoice };

type State = { kind: "loading" } | { kind: "loaded"; tasks: Task[] } | { kind: "error" };

/** O plano de um único dia. Quem usa troca a `key` ao trocar de dia. */
export function DayPlan({ day, isToday, topicChoice }: Props) {
  const [state, setState] = useState<State>({ kind: "loading" });
  const [version, setVersion] = useState(0);
  const [completions, setCompletions] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    fetchTasksOfDay(day, controller.signal).then(
      (tasks) => {
        if (!controller.signal.aborted) setState({ kind: "loaded", tasks });
      },
      () => {
        if (controller.signal.aborted) return;
        // Uma falha ao atualizar não tira da tela o plano já carregado.
        setState((current) => (current.kind === "loaded" ? current : { kind: "error" }));
      },
    );
    return () => controller.abort();
  }, [day, version]);

  const reload = () => setVersion((current) => current + 1);

  function change(update: (tasks: Task[]) => Task[]) {
    setState((current) =>
      current.kind === "loaded" ? { kind: "loaded", tasks: update(current.tasks) } : current,
    );
  }

  const add = (task: Task) => change((tasks) => [...tasks, task]);

  function replace(saved: Task) {
    change((tasks) => tasks.map((task) => (task.id === saved.id ? saved : task)));
    if (saved.status === "DONE" && saved.sourceActivityId !== null) {
      setCompletions((current) => current + 1);
    }
  }

  return (
    <div className={styles.plan}>
      <section aria-labelledby="day-title" className={styles.section}>
        <h2 id="day-title">
          {formatDay(day)}
          {isToday && " (hoje)"}
        </h2>
        {state.kind === "loading" && <p className={styles.muted}>Carregando Tasks…</p>}
        {state.kind === "error" && (
          <LoadError
            message="Não foi possível carregar as Tasks deste dia."
            onRetry={() => {
              setState({ kind: "loading" });
              reload();
            }}
          />
        )}
        {state.kind === "loaded" && state.tasks.length === 0 && (
          <div className={styles.empty}>
            <h3>Nada planejado para este dia</h3>
            <p>
              Escolha abaixo uma Activity do currículo ou adicione uma Task avulsa para montar o
              plano.
            </p>
          </div>
        )}
        {state.kind === "loaded" && state.tasks.length > 0 && (
          <>
            <p>{summary(state.tasks)}</p>
            <TaskList
              tasks={state.tasks}
              onSaved={replace}
              onRemoved={(removed) =>
                change((tasks) => tasks.filter((task) => task.id !== removed.id))
              }
            />
            <p className={styles.muted}>
              Concluir uma Task vinculada também conclui a Activity. Reabrir ou remover a Task não
              reabre a Activity. Nada disso altera o Mastery da Skill.
            </p>
          </>
        )}
      </section>
      {/* Só depois de carregar: antes disso, não dá para saber o que já está no plano. */}
      {state.kind === "loaded" && (
        <>
          <ActivityPicker
            day={day}
            topicChoice={topicChoice}
            planned={state.tasks.flatMap(({ sourceActivityId }) => sourceActivityId ?? [])}
            completions={completions}
            onAdded={add}
            onConflict={reload}
          />
          <NewTaskForm day={day} onAdded={add} />
        </>
      )}
    </div>
  );
}

function summary(tasks: Task[]): string {
  const done = tasks.filter(({ status }) => status === "DONE").length;
  return `${done} de ${tasks.length} ${tasks.length === 1 ? "concluída" : "concluídas"}`;
}
