"use client";

import { useState } from "react";
import { addDays, isDay } from "@/components/tasks";
import styles from "./plan.module.css";

type Props = { day: string; today: string };

export function DayNavigation({ day, today }: Props) {
  // O campo tem estado próprio: a URL muda numa transição, e até lá o React devolveria o
  // valor antigo ao campo, atrapalhando quem digita a data.
  const [draft, setDraft] = useState(day);
  const [shownDay, setShownDay] = useState(day);
  if (day !== shownDay) {
    setShownDay(day);
    setDraft(day);
  }

  /** Lê a URL, que já mudou, e não `day`: dois cliques rápidos precisam andar dois dias. */
  function step(amount: number) {
    const current = new URLSearchParams(window.location.search).get("date");
    goTo(addDays(current !== null && isDay(current) ? current : today, amount));
  }

  function pick(value: string) {
    setDraft(value);
    // Ao digitar o ano, o campo passa por valores como 0002 e 0020.
    if (isDay(value) && value >= "1000") goTo(value);
  }

  return (
    <nav aria-label="Dia do plano" className={styles.navigation}>
      <button type="button" className="button" onClick={() => step(-1)}>
        Dia anterior
      </button>
      <input
        type="date"
        aria-label="Escolher o dia"
        value={draft}
        max="9999-12-31"
        onChange={(event) => pick(event.target.value)}
      />
      <button type="button" className="button" onClick={() => step(1)}>
        Próximo dia
      </button>
      <button type="button" className="button" disabled={day === today} onClick={() => goTo(today)}>
        Hoje
      </button>
    </nav>
  );
}

/** Troca a URL sem ir ao servidor. O Next atualiza `useSearchParams` a partir dela. */
function goTo(day: string) {
  window.history.replaceState(null, "", `?date=${day}`);
}
