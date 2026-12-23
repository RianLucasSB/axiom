"use client";

import { useState } from "react";
import { MarkdownPreview } from "@/components/markdown-editor";
import { deleteErrorMessage, NOTE_TYPE_LABELS } from "./messages";
import { deleteStudyNote, type StudyNote } from "./study-notes-api";
import styles from "./study-notes.module.css";

type Props = {
  note: StudyNote;
  disabled: boolean;
  confirming: boolean;
  onEdit: () => void;
  onDelete: () => void;
  onDeleted: () => void;
  onCancelDelete: () => void;
};

export function StudyNoteCard({
  note,
  disabled,
  confirming,
  onEdit,
  onDelete,
  onDeleted,
  onCancelDelete,
}: Props) {
  const createdAt = formatInstant(note.createdAt);
  const name = `${NOTE_TYPE_LABELS[note.type]} de ${createdAt}`;

  return (
    <article className={styles.card} aria-label={name}>
      <div className={styles.meta}>
        <span className={styles.type}>{NOTE_TYPE_LABELS[note.type]}</span>
        <time dateTime={note.createdAt}>{createdAt}</time>
      </div>
      <div className={styles.markdown}>
        <MarkdownPreview value={note.content} />
      </div>
      {confirming ? (
        <DeleteConfirmation id={note.id} onDeleted={onDeleted} onCancel={onCancelDelete} />
      ) : (
        <div className={styles.actions}>
          <button
            type="button"
            className="button"
            aria-label={`Editar ${name}`}
            disabled={disabled}
            onClick={onEdit}
          >
            Editar
          </button>
          <button
            type="button"
            className="button"
            aria-label={`Excluir ${name}`}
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
  id,
  onDeleted,
  onCancel,
}: {
  id: string;
  onDeleted: () => void;
  onCancel: () => void;
}) {
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function handleConfirm() {
    setPending(true);
    setError(null);
    const failure = await deleteStudyNote(id);
    if (!failure) {
      onDeleted();
      return;
    }
    setError(deleteErrorMessage(failure));
    setPending(false);
  }

  return (
    <div role="group" aria-label="Confirmar exclusão" className={styles.confirmation}>
      <p>Excluir esta nota? Não dá para desfazer.</p>
      {error && (
        <p role="alert" className="form-error">
          {error}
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

/** Data e hora no fuso do navegador. */
function formatInstant(instant: string): string {
  return new Intl.DateTimeFormat("pt-BR", { dateStyle: "short", timeStyle: "short" }).format(
    new Date(instant),
  );
}
