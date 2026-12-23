"use client";

import { useEffect, useState, type SubmitEvent } from "react";
import { MarkdownEditor } from "@/components/markdown-editor";
import { NOTE_TYPE_LABELS, SAVE_ERROR_MESSAGES } from "./messages";
import {
  createStudyNote,
  updateStudyNote,
  type StudyNote,
  type StudyNoteScope,
  type StudyNoteType,
} from "./study-notes-api";
import styles from "./study-notes.module.css";

type Props = StudyNoteScope & {
  /** A nota em edição; ausente ao criar. */
  note?: StudyNote;
  onSaved: (note: StudyNote) => void;
  onCancel: () => void;
};

/** Cria ou edita uma nota. O texto só sai da tela depois de salvo ou de um descarte confirmado. */
export function StudyNoteForm({ topicSlug, studySessionId, note, onSaved, onCancel }: Props) {
  const [type, setType] = useState<StudyNoteType>(note?.type ?? "summary");
  const [content, setContent] = useState(note?.content ?? "");
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [discarding, setDiscarding] = useState(false);

  const title = note ? "Editar nota" : "Nova nota";
  const dirty = note ? content !== note.content || type !== note.type : content.trim() !== "";

  // Recarregar ou fechar a aba também descartaria o texto.
  useEffect(() => {
    if (!dirty) return;
    const warn = (event: BeforeUnloadEvent) => event.preventDefault();
    window.addEventListener("beforeunload", warn);
    return () => window.removeEventListener("beforeunload", warn);
  }, [dirty]);

  async function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    if (content.trim() === "") {
      setError("Escreva algo antes de salvar.");
      return;
    }
    setPending(true);
    setError(null);
    const values = { type, content };
    const result = note
      ? await updateStudyNote(note.id, values)
      : await createStudyNote({ topicSlug, studySessionId }, values);
    if (result.kind === "ok") {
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
            value={type}
            onChange={(event) => setType(event.target.value as StudyNoteType)}
            autoFocus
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
            value={content}
            onChange={setContent}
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
            <button type="button" className={`button ${styles.danger}`} onClick={onCancel}>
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
