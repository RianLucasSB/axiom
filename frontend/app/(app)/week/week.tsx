"use client";

import { useSearchParams } from "next/navigation";
import { isDay, useToday, weekOf } from "@/components/tasks";
import { LoadError } from "../plan/load-error";
import { WeekNavigation } from "./week-navigation";
import { WeekPlan } from "./week-plan";

/**
 * A semana vem da URL (`/week?date=AAAA-MM-DD`, com qualquer dia dela); sem a data, ou com uma
 * inválida, é a semana de hoje no fuso do usuário.
 */
export function Week() {
  const requested = useSearchParams().get("date");
  const { state, retry } = useToday();

  if (state.kind === "loading") return <p>Carregando semana…</p>;
  if (state.kind === "error") {
    return <LoadError message="Não foi possível carregar a semana." onRetry={retry} />;
  }

  const { today } = state;
  const days = weekOf(requested !== null && isDay(requested) ? requested : today);
  const [monday] = days;
  return (
    <>
      <WeekNavigation today={today} isCurrent={days.includes(today)} />
      {/* A key descarta tudo da semana anterior, inclusive respostas que ainda não chegaram. */}
      <WeekPlan key={monday} days={days} today={today} />
    </>
  );
}
