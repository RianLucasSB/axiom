"use client";

import { useState, type ReactNode } from "react";
import editStyles from "./activity-edit.module.css";
import type { ContentError } from "./content-api";
import { CONTENT_ERROR_MESSAGES } from "./content-validation";

/** O que está aberto na lista. Só uma coisa por vez, para não descartar um rascunho. */
export type OpenContent = { kind: "new" } | { kind: "edit" | "remove"; id: number } | null;

type ActionsProps = {
  /** Identifica o item para leitores de tela, ex.: "recurso Livro X". */
  name: string;
  /** Há outro formulário ou confirmação aberto. */
  disabled: boolean;
  onEdit: () => void;
  onRemove: () => void;
};

/** Editar e excluir um objetivo ou recurso da lista. */
export function ContentActions({ name, disabled, onEdit, onRemove }: ActionsProps) {
  return (
    <div className={editStyles.actions}>
      <button
        type="button"
        className={editStyles.small}
        aria-label={`Editar ${name}`}
        disabled={disabled}
        onClick={onEdit}
      >
        Editar
      </button>
      <button
        type="button"
        className={editStyles.small}
        aria-label={`Excluir ${name}`}
        disabled={disabled}
        onClick={onRemove}
      >
        Excluir
      </button>
    </div>
  );
}

type RemovalProps = {
  /** O que a exclusão leva junto. */
  children: ReactNode;
  remove: () => Promise<ContentError | null>;
  onRemoved: () => void;
  onCancel: () => void;
};

export function ContentRemoval({ children, remove, onRemoved, onCancel }: RemovalProps) {
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<ContentError | null>(null);

  async function handleConfirm() {
    setPending(true);
    setError(null);
    const failure = await remove();
    if (!failure) {
      onRemoved();
      return;
    }
    setError(failure);
    setPending(false);
  }

  return (
    <div role="group" aria-label="Confirmar exclusão" className={editStyles.confirmation}>
      <p>{children}</p>
      {error && (
        <p role="alert" className="form-error">
          {CONTENT_ERROR_MESSAGES[error]}
        </p>
      )}
      <div className={editStyles.actions}>
        <button
          type="button"
          className={`button ${editStyles.danger}`}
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
