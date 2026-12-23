"use client";

import { useSearchParams } from "next/navigation";
import { useEffect, useState } from "react";
import { fetchCurrentUser } from "@/app/auth";
import { isDay, todayIn } from "@/components/tasks";
import { DayNavigation } from "./day-navigation";
import { DayPlan } from "./day-plan";
import { LoadError } from "./load-error";
import { useTopicChoice } from "./use-topic-choice";

type State =
  | { kind: "loading" }
  | { kind: "loaded"; timezone: string; today: string }
  | { kind: "error" };

/**
 * O dia vem da URL (`/plan?date=AAAA-MM-DD`); sem ele, ou com uma data inválida, é hoje no fuso
 * do usuário.
 */
export function Plan() {
  const requested = useSearchParams().get("date");
  const [state, setState] = useState<State>({ kind: "loading" });
  const [attempt, setAttempt] = useState(0);
  // Fica aqui, e não no plano do dia, para a escolha do Topic sobreviver à troca de dia.
  const topicChoice = useTopicChoice();

  useEffect(() => {
    const controller = new AbortController();
    fetchCurrentUser(controller.signal).then(
      (user) => {
        // Sem sessão, quem redireciona ao login é o app-shell.
        if (controller.signal.aborted || !user) return;
        setState({ kind: "loaded", timezone: user.timezone, today: todayIn(user.timezone) });
      },
      () => {
        if (controller.signal.aborted) return;
        setState((current) => (current.kind === "loaded" ? current : { kind: "error" }));
      },
    );
    return () => controller.abort();
  }, [attempt]);

  // Uma aba aberta de um dia para o outro atualiza o "hoje" quando o usuário volta a ela.
  useEffect(() => {
    function refreshToday() {
      setState((current) =>
        current.kind === "loaded" ? { ...current, today: todayIn(current.timezone) } : current,
      );
    }
    window.addEventListener("focus", refreshToday);
    return () => window.removeEventListener("focus", refreshToday);
  }, []);

  if (state.kind === "loading") return <p>Carregando plano…</p>;
  if (state.kind === "error") {
    return (
      <LoadError
        message="Não foi possível carregar o plano."
        onRetry={() => {
          setState({ kind: "loading" });
          setAttempt((current) => current + 1);
        }}
      />
    );
  }

  const { today } = state;
  const day = requested !== null && isDay(requested) ? requested : today;
  return (
    <>
      <DayNavigation day={day} today={today} />
      {/* A key descarta tudo do dia anterior, inclusive respostas que ainda não chegaram. */}
      <DayPlan key={day} day={day} isToday={day === today} topicChoice={topicChoice} />
    </>
  );
}
