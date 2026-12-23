"use client";

import { useEffect, useState } from "react";
import cardStyles from "./dashboard.module.css";
import { fetchWeekHours, type WeekHours } from "./week-hours-api";
import styles from "./week-hours-card.module.css";

type State = { kind: "loading" } | { kind: "loaded"; week: WeekHours } | { kind: "error" };

export function WeekHoursCard() {
  const [state, setState] = useState<State>({ kind: "loading" });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    fetchWeekHours(controller.signal).then(
      (week) => {
        if (!controller.signal.aborted) setState({ kind: "loaded", week });
      },
      () => {
        if (controller.signal.aborted) return;
        // Uma falha ao atualizar não tira da tela as horas já carregadas.
        setState((current) => (current.kind === "loaded" ? current : { kind: "error" }));
      },
    );
    return () => controller.abort();
  }, [attempt]);

  function retry() {
    setState({ kind: "loading" });
    setAttempt((current) => current + 1);
  }

  return (
    <section className={cardStyles.card} aria-labelledby="week-hours-title">
      <div>
        <h2 id="week-hours-title">Horas estudadas na semana</h2>
        <p className={styles.note}>
          Sessões concluídas
          {state.kind === "loaded" &&
            `, de segunda ${dayAndMonth(state.week.weekStart)} a domingo ${dayAndMonth(state.week.weekEnd)}`}
          .
        </p>
      </div>
      {state.kind === "loading" && <p>Carregando horas estudadas…</p>}
      {state.kind === "error" && (
        <>
          <p role="alert" className="form-error">
            Não foi possível carregar as horas estudadas.
          </p>
          <div>
            <button type="button" className="button" onClick={retry}>
              Tentar de novo
            </button>
          </div>
        </>
      )}
      {state.kind === "loaded" && <Hours week={state.week} />}
    </section>
  );
}

/** O Inglês aparece à parte: nunca se mistura à carga técnica (CONTEXT.md). */
function Hours({ week }: { week: WeekHours }) {
  // O minuto que se perde ao arredondar cada parte fica no Inglês, para a soma fechar com o total.
  const rest = wholeMinutes(week.totalSeconds) - wholeMinutes(week.technicalSeconds);
  return (
    <>
      <p className={styles.total}>{formatDuration(week.totalSeconds)}</p>
      {week.totalSeconds > 0 && (
        <dl className={styles.split}>
          <div>
            <dt>Trilhas técnicas</dt>
            <dd>{formatDuration(week.technicalSeconds)}</dd>
          </div>
          <div>
            <dt>Inglês</dt>
            <dd>{formatDuration(rest * 60 || week.englishSeconds)}</dd>
          </div>
        </dl>
      )}
    </>
  );
}

function wholeMinutes(seconds: number): number {
  return Math.floor(seconds / 60);
}

/** Minutos inteiros, para baixo. Menos de um minuto não vira 0h, que significa nenhum estudo. */
function formatDuration(seconds: number): string {
  if (seconds === 0) return "0h";
  const minutes = wholeMinutes(seconds);
  if (minutes === 0) return "menos de 1min";
  const hours = Math.floor(minutes / 60);
  return [hours > 0 && `${hours}h`, minutes % 60 > 0 && `${minutes % 60}min`]
    .filter(Boolean)
    .join(" ");
}

/** Sem `Date`, que mudaria o dia conforme o fuso do browser. */
function dayAndMonth(date: string): string {
  const [, month, day] = date.split("-");
  return `${day}/${month}`;
}
