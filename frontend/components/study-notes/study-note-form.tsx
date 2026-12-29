"use client";

import { useState, type SubmitEvent } from "react";
import { MarkdownEditor } from "@/components/markdown-editor";
import { useStudyNoteDraft } from "./drafts";
import { NOTE_TYPE_LABELS, SAVE_ERROR_MESSAGES } from "./messages";
import {
  createStudyNote,
  updateStudyNote,
  type StudyNote,
  type StudyNoteScope,
  type StudyNoteType,
  type StudyNoteValues,
} from "./study-notes-api";
import styles from "./study-notes.module.css";

type Props = StudyNoteScope & {
  /** A nota em edição; ausente ao criar. */
  note?: StudyNote;
  onSaved: (note: StudyNote) => void;
  onCancel: () => void;
};

/**
 * Cria ou edita uma nota. O texto só se perde depois de salvo ou de um descarte confirmado: a cada
 * mudança ele vai para o rascunho da página, de onde o formulário volta se o Next o desmontar.
 */
export function StudyNoteForm({ topicSlug, studySessionId, note, onSaved, onCancel }: Props) {
  const draft = useStudyNoteDraft({ topicSlug, studySessionId });
  const [restored] = useState(draft.read);
  const [values, setValues] = useState<StudyNoteValues>({
    type: restored?.type ?? note?.type ?? "summary",
    content: restored?.content ?? note?.content ?? "",
  });
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [discarding, setDiscarding] = useState(false);

  const title = note ? "Editar nota" : "Nova nota";
  const dirty = isDirty(values, note);

  function change(next: StudyNoteValues) {
    setValues(next);
    draft.write(isDirty(next, note) ? { ...next, note } : null);
  }

  async function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    if (values.content.trim() === "") {
      setError("Escreva algo antes de salvar.");
      return;
    }
    setPending(true);
    setError(null);
    const result = note
      ? await updateStudyNote(note.id, values)
      : await createStudyNote({ topicSlug, studySessionId }, values);
    if (result.kind === "ok") {
      draft.write(null);
      onSaved(result.note);
      return;
    }
    setError(SAVE_ERROR_MESSAGES[result.error]);
    setPending(false);
  }

  return (
    <form className={`${styles.card} ${styles.form}`} aria-label={title} onSubmit={handleSubmit}>
      <h3>{title}</h3>
      {/* Desabilitado ao salvar: o que fosse digitado nessa hora se perderia. */}
      <fieldset className={styles.fields} disabled={pending || discarding}>
        <label>
          Tipo
          <select
            value={values.type}
            onChange={(event) => change({ ...values, type: event.target.value as StudyNoteType })}
            // Ao voltar para a página, o foco rolaria a tela até a nota.
            autoFocus={!restored}
          >
            {Object.entries(NOTE_TYPE_LABELS).map(([value, label]) => (
              <option key={value} value={value}>
                {label}
              </option>
            ))}
          </select>
        </label>
        <div className={styles.markdown}>
          <MarkdownEditor
            label="Conteúdo da nota"
            placeholder="Escreva em markdown"
            value={values.content}
            onChange={(content) => change({ ...values, content })}
          />
        </div>
      </fieldset>
      {error && (
        <p role="alert" className="form-error">
          {error}
        </p>
      )}
      {discarding ? (
        <div role="group" aria-label="Confirmar descarte" className={styles.confirmation}>
          <p>Descartar o que você escreveu? Não dá para desfazer.</p>
          <div className={styles.actions}>
            <button
              type="button"
              className="button"
              autoFocus
              onClick={() => setDiscarding(false)}
            >
              Continuar editando
            </button>
            <button
              type="button"
              className={`button ${styles.danger}`}
              onClick={() => {
                draft.write(null);
                onCancel();
              }}
            >
              Descartar
            </button>
          </div>
        </div>
      ) : (
        <div className={styles.actions}>
          <button type="submit" className="button" disabled={pending}>
            {pending ? "Salvando…" : "Salvar nota"}
          </button>
          <button
            type="button"
            className="button"
            disabled={pending}
            onClick={() => (dirty ? setDiscarding(true) : onCancel())}
          >
            Cancelar
          </button>
        </div>
      )}
    </form>
  );
}

function isDirty(values: StudyNoteValues, note?: StudyNote): boolean {
  return note
    ? values.content !== note.content || values.type !== note.type
    : values.content.trim() !== "";
}
