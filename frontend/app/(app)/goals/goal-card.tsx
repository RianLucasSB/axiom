"use client";

import { useState } from "react";
import { deleteGoal, type Goal, type GoalError } from "./goals-api";
import styles from "./goals.module.css";
import { ERROR_MESSAGES, PRIORITY_LABELS } from "./messages";

type Props = {
  goal: Goal;
  careerTrack: string | undefined;
  disabled: boolean;
  confirming: boolean;
  onEdit: () => void;
  onDelete: () => void;
  onDeleted: () => void;
  onCancelDelete: () => void;
};

export function GoalCard({
  goal,
  careerTrack,
  disabled,
  confirming,
  onEdit,
  onDelete,
  onDeleted,
  onCancelDelete,
}: Props) {
  return (
    <article className={styles.card}>
      <h2>{goal.title}</h2>
      {goal.description && <p className={styles.description}>{goal.description}</p>}
      <dl className={styles.details}>
        <div>
          <dt>Career Track</dt>
          <dd>{careerTrack ?? goal.careerTrackId}</dd>
        </div>
        <div>
          <dt>Prioridade</dt>
          <dd>{PRIORITY_LABELS[goal.priority]}</dd>
        </div>
        <div>
          <dt>Data-alvo</dt>
          <dd>{goal.targetDate ? formatDate(goal.targetDate) : "Sem data"}</dd>
        </div>
      </dl>
      {confirming ? (
        <DeleteConfirmation goal={goal} onDeleted={onDeleted} onCancel={onCancelDelete} />
      ) : (
        <div className={styles.actions}>
          <button
            type="button"
            className="button"
            aria-label={`Editar ${goal.title}`}
            disabled={disabled}
            onClick={onEdit}
          >
            Editar
          </button>
          <button
            type="button"
            className="button"
            aria-label={`Excluir ${goal.title}`}
            disabled={disabled}
            onClick={onDelete}
          >
            Excluir
          </button>
        </div>
      )}
    </article>
  );
}

function DeleteConfirmation({
  goal,
  onDeleted,
  onCancel,
}: {
  goal: Goal;
  onDeleted: () => void;
  onCancel: () => void;
}) {
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<GoalError | null>(null);

  async function handleConfirm() {
    setPending(true);
    setError(null);
    const failure = await deleteGoal(goal.id);
    if (!failure) {
      onDeleted();
      return;
    }
    setError(failure);
    setPending(false);
  }

  return (
    <div role="group" aria-label="Confirmar exclusão" className={styles.confirmation}>
      <p>Excluir este Goal? Não dá para desfazer.</p>
      {error && (
        <p role="alert" className="form-error">
          {ERROR_MESSAGES[error]}
        </p>
      )}
      <div className={styles.actions}>
        <button
          type="button"
          className={`button ${styles.danger}`}
          disabled={pending}
          onClick={handleConfirm}
        >
          {pending ? "Excluindo…" : "Confirmar exclusão"}
        </button>
        <button type="button" className="button" autoFocus disabled={pending} onClick={onCancel}>
          Cancelar
        </button>
      </div>
    </div>
  );
}

/** A data não tem fuso: AAAA-MM-DD é lida e formatada em UTC para não mudar de dia. */
function formatDate(date: string): string {
  return new Intl.DateTimeFormat("pt-BR", { timeZone: "UTC" }).format(new Date(date));
}
