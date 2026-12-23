"use client";

import { addDays, isDay, weekOf } from "@/components/tasks";
import styles from "./week.module.css";

type Props = { today: string; isCurrent: boolean };

export function WeekNavigation({ today, isCurrent }: Props) {
  /** Lê a URL, que já mudou, e não uma prop: dois cliques rápidos precisam andar duas semanas. */
  function step(amount: number) {
    const current = new URLSearchParams(window.location.search).get("date");
    const [monday] = weekOf(current !== null && isDay(current) ? current : today);
    goTo(addDays(monday, amount * 7));
  }

  return (
    <nav aria-label="Semana do checklist" className={styles.navigation}>
      <button type="button" className="button" onClick={() => step(-1)}>
        Semana anterior
      </button>
      <button type="button" className="button" onClick={() => step(1)}>
        Próxima semana
      </button>
      <button type="button" className="button" disabled={isCurrent} onClick={() => goTo(today)}>
        Semana atual
      </button>
    </nav>
  );
}

/** Troca a URL sem ir ao servidor. O Next atualiza `useSearchParams` a partir dela. */
function goTo(day: string) {
  window.history.replaceState(null, "", `?date=${day}`);
}
