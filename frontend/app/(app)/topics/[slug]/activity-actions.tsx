"use client";

import { useState } from "react";
import type { Activity } from "./activity-api";
import { deleteActivity, type ActivityEditError } from "./activity-edit-api";
import { ACTIVITY_EDIT_ERROR_MESSAGES } from "./activity-edit-messages";
import styles from "./activity-edit.module.css";

type Props = {
  activity: Activity;
  /** Há outro formulário ou confirmação aberto. */
  disabled: boolean;
  confirming: boolean;
  onEdit: () => void;
  onRemove: () => void;
  onRemoved: () => void;
  onCancelRemove: () => void;
};

/** Editar e remover uma Activity da lista. */
export function ActivityActions({
  activity,
  disabled,
  confirming,
  onEdit,
  onRemove,
  onRemoved,
  onCancelRemove,
}: Props) {
  if (confirming) {
    return (
      <RemovalConfirmation activity={activity} onRemoved={onRemoved} onCancel={onCancelRemove} />
    );
  }
  return (
    <div className={styles.itemActions}>
      <button
        type="button"
        className={styles.small}
        aria-label={`Editar ${activity.title}`}
        disabled={disabled}
        onClick={onEdit}
      >
        Editar
      </button>
      <button
        type="button"
        className={styles.small}
        aria-label={`Remover ${activity.title}`}
        disabled={disabled}
        onClick={onRemove}
      >
        Remover
      </button>
    </div>
  );
}

function RemovalConfirmation({
  activity,
  onRemoved,
  onCancel,
}: {
  activity: Activity;
  onRemoved: () => void;
  onCancel: () => void;
}) {
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<ActivityEditError | null>(null);

  async function handleConfirm() {
    setPending(true);
    setError(null);
    const failure = await deleteActivity(activity.id);
    if (!failure) {
      onRemoved();
      return;
    }
    setError(failure);
    setPending(false);
  }

  return (
    <div role="group" aria-label="Confirmar remoção" className={styles.confirmation}>
      <p>
        Remover esta Activity? Não dá para desfazer. O tempo das suas Study Sessions e as Tasks do
        seu plano continuam salvos, sem a ligação com ela.
      </p>
      {error && (
        <p role="alert" className="form-error">
          {ACTIVITY_EDIT_ERROR_MESSAGES[error]}
        </p>
      )}
      <div className={styles.actions}>
        <button
          type="button"
          className={`button ${styles.danger}`}
          disabled={pending}
          onClick={handleConfirm}
        >
          {pending ? "Removendo…" : "Confirmar remoção"}
        </button>
        <button type="button" className="button" autoFocus disabled={pending} onClick={onCancel}>
          Cancelar
        </button>
      </div>
    </div>
  );
}
