"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import {
  fetchTasksOfWeek,
  formatDay,
  formatWeek,
  summary,
  TaskList,
  type Task,
} from "@/components/tasks";
import { LoadError } from "../plan/load-error";
import styles from "./week.module.css";

/** `days` são os dias da semana, a partir da segunda. */
type Props = { days: string[]; today: string };

type State = { kind: "loading" } | { kind: "loaded"; tasks: Task[] } | { kind: "error" };

/** As Tasks de uma única semana. Quem usa troca a `key` ao trocar de semana. */
export function WeekPlan({ days, today }: Props) {
  const [monday] = days;
  const [state, setState] = useState<State>({ kind: "loading" });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    fetchTasksOfWeek(monday, controller.signal).then(
      (tasks) => {
        if (!controller.signal.aborted) setState({ kind: "loaded", tasks });
      },
      () => {
        if (controller.signal.aborted) return;
        // Uma falha ao atualizar não tira da tela a semana já carregada.
        setState((current) => (current.kind === "loaded" ? current : { kind: "error" }));
      },
    );
    return () => controller.abort();
  }, [monday, attempt]);

  function change(update: (tasks: Task[]) => Task[]) {
    setState((current) =>
      current.kind === "loaded" ? { kind: "loaded", tasks: update(current.tasks) } : current,
    );
  }

  return (
    <section aria-labelledby="week-title" className={styles.week}>
      <h2 id="week-title">{formatWeek(days)}</h2>
      {state.kind === "loading" && <p className={styles.muted}>Carregando Tasks…</p>}
      {state.kind === "error" && (
        <LoadError
          message="Não foi possível carregar as Tasks desta semana."
          onRetry={() => {
            setState({ kind: "loading" });
            setAttempt((current) => current + 1);
          }}
        />
      )}
      {state.kind === "loaded" && (
        <>
          <p>
            {state.tasks.length === 0
              ? "Nada planejado para esta semana. Abra um dia para montar o plano dele."
              : `Na semana: ${summary(state.tasks)}`}
          </p>
          <ol className={styles.days}>
            {days.map((day) => (
              <Day
                key={day}
                day={day}
                isToday={day === today}
                tasks={state.tasks.filter(({ date }) => date === day)}
                onSaved={(saved) =>
                  change((tasks) => tasks.map((task) => (task.id === saved.id ? saved : task)))
                }
                onRemoved={(removed) =>
                  change((tasks) => tasks.filter((task) => task.id !== removed.id))
                }
              />
            ))}
          </ol>
        </>
      )}
    </section>
  );
}

type DayProps = {
  day: string;
  isToday: boolean;
  tasks: Task[];
  onSaved: (task: Task) => void;
  onRemoved: (task: Task) => void;
};

function Day({ day, isToday, tasks, onSaved, onRemoved }: DayProps) {
  return (
    <li className={styles.day}>
      <div className={styles.dayHeader}>
        <h3>
          <Link href={`/plan?date=${day}`}>{formatDay(day)}</Link>
          {isToday && " (hoje)"}
        </h3>
        <p className={styles.muted}>{tasks.length === 0 ? "Nada planejado" : summary(tasks)}</p>
      </div>
      {tasks.length > 0 && <TaskList tasks={tasks} onSaved={onSaved} onRemoved={onRemoved} />}
    </li>
  );
}
