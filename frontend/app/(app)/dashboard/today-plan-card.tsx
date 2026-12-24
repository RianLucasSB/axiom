"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import {
  fetchTasksOfDay,
  formatDay,
  summary,
  TaskList,
  useToday,
  type Task,
} from "@/components/tasks";
import { StartSession } from "../session/start-session";
import cardStyles from "./dashboard.module.css";
import styles from "./today-plan-card.module.css";

type Props = {
  /** Uma Task vinculada foi concluída e, com ela, a Activity de origem. */
  onActivityDone: () => void;
};

export function TodayPlanCard({ onActivityDone }: Props) {
  const { state, retry } = useToday();
  return (
    <section className={cardStyles.card} aria-labelledby="today-plan-title">
      <div>
        <h2 id="today-plan-title">Plano de hoje</h2>
        {state.kind === "loaded" && <p className={styles.muted}>{formatDay(state.today)}</p>}
      </div>
      {state.kind === "loading" && <Loading />}
      {state.kind === "error" && <LoadError onRetry={retry} />}
      {state.kind === "loaded" && (
        // A key descarta tudo do dia anterior quando o dia vira.
        <TodayTasks key={state.today} day={state.today} onActivityDone={onActivityDone} />
      )}
    </section>
  );
}

type State = { kind: "loading" } | { kind: "loaded"; tasks: Task[] } | { kind: "error" };

function TodayTasks({ day, onActivityDone }: { day: string } & Props) {
  const [state, setState] = useState<State>({ kind: "loading" });
  const [attempt, setAttempt] = useState(0);
  /** A Task com o formulário de iniciar sessão aberto. Só uma por vez. */
  const [starting, setStarting] = useState<string | null>(null);

  useEffect(() => {
    const controller = new AbortController();
    fetchTasksOfDay(day, controller.signal).then(
      (tasks) => {
        if (controller.signal.aborted) return;
        setState({ kind: "loaded", tasks });
        // Se a Task do formulário aberto saiu do plano, os outros botões não podem ficar travados.
        setStarting((current) =>
          tasks.some(({ id, sourceActivityId }) => id === current && sourceActivityId !== null)
            ? current
            : null,
        );
      },
      () => {
        if (controller.signal.aborted) return;
        // Uma falha ao atualizar não tira da tela o plano já carregado.
        setState((current) => (current.kind === "loaded" ? current : { kind: "error" }));
      },
    );
    return () => controller.abort();
  }, [day, attempt]);

  function retry() {
    setState({ kind: "loading" });
    setAttempt((current) => current + 1);
  }

  function replace(saved: Task) {
    setState((current) =>
      current.kind === "loaded"
        ? { kind: "loaded", tasks: current.tasks.map((task) => (task.id === saved.id ? saved : task)) }
        : current,
    );
    if (saved.status === "DONE" && saved.sourceActivityId !== null) onActivityDone();
  }

  /** Abrir espera uma resposta da API: nesse meio tempo, outro formulário pode ter sido aberto. */
  function changeStarting(id: string, open: boolean) {
    setStarting((current) => (open ? (current ?? id) : current === id ? null : current));
  }

  return (
    <>
      {state.kind === "loading" && <Loading />}
      {state.kind === "error" && <LoadError onRetry={retry} />}
      {state.kind === "loaded" && state.tasks.length === 0 && (
        <>
          <p>
            Nada planejado para hoje. Escolha Activities do currículo ou crie Tasks avulsas para
            montar o plano.
          </p>
          <div>
            <Link href="/plan" className="button">
              Planejar o dia
            </Link>
          </div>
        </>
      )}
      {state.kind === "loaded" && state.tasks.length > 0 && (
        <>
          <p>{summary(state.tasks)}</p>
          <TaskList
            tasks={state.tasks}
            onSaved={replace}
            renderAction={({ id, title, sourceActivityId }) =>
              // Uma sessão precisa de um Topic ou de uma Activity, e a Task avulsa não tem nenhum.
              sourceActivityId !== null && (
                <StartSession
                  origin={{ activityId: sourceActivityId }}
                  label={`Iniciar sessão: ${title}`}
                  open={starting === id}
                  onOpenChange={(open) => changeStarting(id, open)}
                  disabled={starting !== null}
                >
                  Iniciar sessão
                </StartSession>
              )
            }
          />
          <p className={styles.muted}>
            Concluir uma Task vinculada também conclui a Activity. Isso não altera o Mastery da
            Skill.
          </p>
          <p>
            <Link href="/plan">Abrir o plano do dia</Link>
          </p>
        </>
      )}
    </>
  );
}

function Loading() {
  return <p>Carregando plano de hoje…</p>;
}

function LoadError({ onRetry }: { onRetry: () => void }) {
  return (
    <>
      <p role="alert" className="form-error">
        Não foi possível carregar o plano de hoje.
      </p>
      <div>
        <button type="button" className="button" onClick={onRetry}>
          Tentar de novo
        </button>
      </div>
    </>
  );
}
