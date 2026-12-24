"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { fetchCurrentUser } from "@/app/auth";
import { fetchTasksOfDay, formatDay, TaskList, todayIn, type Task } from "@/components/tasks";
import { StartSession } from "../session/start-session";
import cardStyles from "./dashboard.module.css";
import styles from "./today-plan-card.module.css";

/** `day` é o hoje do usuário, no fuso dele, quando o plano foi buscado. */
type Plan = { timezone: string; day: string; tasks: Task[] };

type State = { kind: "loading" } | ({ kind: "loaded" } & Plan) | { kind: "error" };

type Props = {
  /** Uma Task vinculada foi concluída e, com ela, a Activity de origem. */
  onActivityDone: () => void;
};

export function TodayPlanCard({ onActivityDone }: Props) {
  const [state, setState] = useState<State>({ kind: "loading" });
  const [attempt, setAttempt] = useState(0);
  /** A Task com o formulário de iniciar sessão aberto. Só uma por vez. */
  const [starting, setStarting] = useState<string | null>(null);

  useEffect(() => {
    const controller = new AbortController();
    fetchPlan(controller.signal).then(
      (plan) => {
        // Sem sessão, quem redireciona ao login é o app-shell.
        if (controller.signal.aborted || !plan) return;
        setState({ kind: "loaded", ...plan });
        // Se a Task do formulário aberto saiu do plano, os outros botões não podem ficar travados.
        setStarting((current) =>
          plan.tasks.some(({ id, sourceActivityId }) => id === current && sourceActivityId !== null)
            ? current
            : null,
        );
      },
      () => {
        if (controller.signal.aborted) return;
        // Uma falha ao atualizar não tira da tela o plano já carregado, se ele ainda for o de hoje.
        setState((current) => (isCurrent(current) ? current : { kind: "error" }));
      },
    );
    return () => controller.abort();
  }, [attempt]);

  // Uma aba aberta de um dia para o outro passa para o novo dia quando o usuário volta a ela.
  useEffect(() => {
    function checkDay() {
      if (state.kind === "loaded" && !isCurrent(state)) reload();
    }
    window.addEventListener("focus", checkDay);
    return () => window.removeEventListener("focus", checkDay);
  }, [state]);

  function reload() {
    setState({ kind: "loading" });
    setAttempt((current) => current + 1);
  }

  function replace(saved: Task) {
    setState((current) =>
      current.kind === "loaded"
        ? { ...current, tasks: current.tasks.map((task) => (task.id === saved.id ? saved : task)) }
        : current,
    );
    if (saved.status === "DONE" && saved.sourceActivityId !== null) onActivityDone();
  }

  /** Abrir espera uma resposta da API: nesse meio tempo, outro formulário pode ter sido aberto. */
  function changeStarting(id: string, open: boolean) {
    setStarting((current) => (open ? (current ?? id) : current === id ? null : current));
  }

  return (
    <section className={cardStyles.card} aria-labelledby="today-plan-title">
      <div>
        <h2 id="today-plan-title">Plano de hoje</h2>
        {state.kind === "loaded" && <p className={styles.muted}>{formatDay(state.day)}</p>}
      </div>
      {state.kind === "loading" && <p>Carregando plano de hoje…</p>}
      {state.kind === "error" && (
        <>
          <p role="alert" className="form-error">
            Não foi possível carregar o plano de hoje.
          </p>
          <div>
            <button type="button" className="button" onClick={reload}>
              Tentar de novo
            </button>
          </div>
        </>
      )}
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
    </section>
  );
}

/** Null quando não há sessão. Lança em qualquer falha. */
async function fetchPlan(signal: AbortSignal): Promise<Plan | null> {
  const user = await fetchCurrentUser(signal);
  if (!user) return null;
  const day = todayIn(user.timezone);
  return { timezone: user.timezone, day, tasks: await fetchTasksOfDay(day, signal) };
}

function isCurrent(state: State): boolean {
  return state.kind === "loaded" && state.day === todayIn(state.timezone);
}

function summary(tasks: Task[]): string {
  const done = tasks.filter(({ status }) => status === "DONE").length;
  return `${done} de ${tasks.length} ${tasks.length === 1 ? "concluída" : "concluídas"}`;
}
