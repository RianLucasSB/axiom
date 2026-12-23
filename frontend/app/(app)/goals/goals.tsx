"use client";

import { useEffect, useLayoutEffect, useState } from "react";
import { GoalCard } from "./goal-card";
import { GoalForm } from "./goal-form";
import {
  fetchCareerTracks,
  fetchGoals,
  type CareerTrack,
  type Goal,
} from "./goals-api";
import styles from "./goals.module.css";

type State =
  | { kind: "loading" }
  | { kind: "loaded"; goals: Goal[]; careerTracks: CareerTrack[] }
  | { kind: "error" };

/** O que está aberto na tela. Só uma coisa por vez, para não descartar um rascunho. */
type Open = { kind: "new" } | { kind: "edit" | "delete"; id: string } | null;

type Props = {
  /** Recebe a quantidade de Goals a cada carga ou mudança. Precisa ser estável entre renders. */
  onCountChange?: (count: number) => void;
};

export function Goals({ onCountChange }: Props) {
  const [state, setState] = useState<State>({ kind: "loading" });
  const [version, setVersion] = useState(0);
  const [open, setOpen] = useState<Open>(null);

  useEffect(() => {
    const controller = new AbortController();
    Promise.all([fetchGoals(controller.signal), fetchCareerTracks(controller.signal)]).then(
      ([goals, careerTracks]) => {
        if (!controller.signal.aborted) setState({ kind: "loaded", goals, careerTracks });
      },
      () => {
        if (controller.signal.aborted) return;
        // Uma falha ao atualizar não tira da tela a lista já carregada.
        setState((current) => (current.kind === "loaded" ? current : { kind: "error" }));
      },
    );
    return () => controller.abort();
  }, [version]);

  const count = state.kind === "loaded" ? state.goals.length : null;
  // Antes da pintura: quem usa a contagem não pode mostrar um valor diferente da lista.
  useLayoutEffect(() => {
    if (count !== null) onCountChange?.(count);
  }, [count, onCountChange]);

  const reload = () => setVersion((current) => current + 1);

  /** Mostra a mudança na hora e busca a lista de novo, porque a ordem vem do backend. */
  function finish(change: (goals: Goal[]) => Goal[]) {
    setState((current) =>
      current.kind === "loaded" ? { ...current, goals: change(current.goals) } : current,
    );
    close();
  }

  function close() {
    setOpen(null);
    reload();
  }

  if (state.kind === "loading") return <p>Carregando Goals…</p>;
  if (state.kind === "error") {
    return (
      <>
        <p role="alert" className="form-error">
          Não foi possível carregar os Goals.
        </p>
        <p>
          <button
            type="button"
            className="button"
            onClick={() => {
              setState({ kind: "loading" });
              reload();
            }}
          >
            Tentar de novo
          </button>
        </p>
      </>
    );
  }

  const { goals, careerTracks } = state;

  if (goals.length === 0 && open?.kind !== "new") {
    return (
      <section className={styles.empty}>
        <h2>Você ainda não tem Goals</h2>
        <p>
          Um Goal é um objetivo profissional, como conseguir uma vaga de FDE. Crie o primeiro e
          associe-o ao Career Track que você quer seguir.
        </p>
        <button type="button" className="button" onClick={() => setOpen({ kind: "new" })}>
          Criar primeiro Goal
        </button>
      </section>
    );
  }

  return (
    <div className={styles.goals}>
      {open?.kind === "new" ? (
        <GoalForm
          careerTracks={careerTracks}
          onSaved={(goal) => finish((current) => [...current, goal])}
          onCancel={close}
        />
      ) : (
        <div>
          <button
            type="button"
            className="button"
            disabled={open !== null}
            onClick={() => setOpen({ kind: "new" })}
          >
            Novo Goal
          </button>
        </div>
      )}
      {goals.length > 0 && (
        <ul className={styles.list}>
          {goals.map((goal) => (
            <li key={goal.id}>
              {open?.kind === "edit" && open.id === goal.id ? (
                <GoalForm
                  goal={goal}
                  careerTracks={careerTracks}
                  onSaved={(saved) =>
                    finish((current) => current.map((item) => (item.id === saved.id ? saved : item)))
                  }
                  onCancel={close}
                />
              ) : (
                <GoalCard
                  goal={goal}
                  careerTrack={careerTracks.find((track) => track.id === goal.careerTrackId)?.name}
                  disabled={open !== null}
                  confirming={open?.kind === "delete" && open.id === goal.id}
                  onEdit={() => setOpen({ kind: "edit", id: goal.id })}
                  onDelete={() => setOpen({ kind: "delete", id: goal.id })}
                  onDeleted={() =>
                    finish((current) => current.filter((item) => item.id !== goal.id))
                  }
                  onCancelDelete={close}
                />
              )}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
