"use client";

import { useSearchParams } from "next/navigation";
import { isDay, useToday } from "@/components/tasks";
import { DayNavigation } from "./day-navigation";
import { DayPlan } from "./day-plan";
import { LoadError } from "./load-error";
import { useTopicChoice } from "./use-topic-choice";

/**
 * O dia vem da URL (`/plan?date=AAAA-MM-DD`); sem ele, ou com uma data inválida, é hoje no fuso
 * do usuário.
 */
export function Plan() {
  const requested = useSearchParams().get("date");
  const { state, retry } = useToday();
  // Fica aqui, e não no plano do dia, para a escolha do Topic sobreviver à troca de dia.
  const topicChoice = useTopicChoice();

  if (state.kind === "loading") return <p>Carregando plano…</p>;
  if (state.kind === "error") {
    return <LoadError message="Não foi possível carregar o plano." onRetry={retry} />;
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
