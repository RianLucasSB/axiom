"use client";

import { useEffect, useState } from "react";
import { useStudyNoteDraft } from "./drafts";
import { StudyNoteCard } from "./study-note-card";
import { StudyNoteForm } from "./study-note-form";
import { fetchStudyNotes, type StudyNote, type StudyNoteScope } from "./study-notes-api";
import styles from "./study-notes.module.css";

type State = { kind: "loading" } | { kind: "loaded"; notes: StudyNote[] } | { kind: "error" };

/** O que está aberto na tela. Só uma coisa por vez, para não descartar um rascunho. */
type Open = { kind: "new" } | { kind: "edit" | "delete"; note: StudyNote } | null;

/**
 * Lista, cria, edita e exclui as Study Notes do Topic. Com `studySessionId`, só as da sessão, e a
 * nota nova fica ligada aos dois. Para trocar de Topic ou de sessão, use `key`.
 * Nota não é Evidence: nada aqui altera Mastery.
 */
export function StudyNotes({ topicSlug, studySessionId }: StudyNoteScope) {
  const [state, setState] = useState<State>({ kind: "loading" });
  const [version, setVersion] = useState(0);
  const { read: readDraft } = useStudyNoteDraft({ topicSlug, studySessionId });
  // Uma nota não salva reabre com a página.
  const [open, setOpen] = useState<Open>(() => {
    const draft = readDraft();
    if (!draft) return null;
    return draft.note ? { kind: "edit", note: draft.note } : { kind: "new" };
  });

  useEffect(() => {
    const controller = new AbortController();
    fetchStudyNotes({ topicSlug, studySessionId }, controller.signal).then(
      (notes) => {
        if (!controller.signal.aborted) setState({ kind: "loaded", notes });
      },
      () => {
        if (controller.signal.aborted) return;
        // Uma falha ao atualizar não tira da tela a lista já carregada.
        setState((current) => (current.kind === "loaded" ? current : { kind: "error" }));
      },
    );
    return () => controller.abort();
  }, [topicSlug, studySessionId, version]);

  const reload = () => setVersion((current) => current + 1);

  function close() {
    setOpen(null);
    reload();
  }

  /** Mostra a mudança na hora e busca a lista de novo. */
  function finish(change: (notes: StudyNote[]) => StudyNote[]) {
    setState((current) =>
      current.kind === "loaded" ? { kind: "loaded", notes: change(current.notes) } : current,
    );
    close();
  }

  if (state.kind === "loading") return <p>Carregando notas…</p>;
  if (state.kind === "error") {
    return (
      <>
        <p role="alert" className="form-error">
          Não foi possível carregar as notas.
        </p>
        <div>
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
        </div>
      </>
    );
  }

  // Se a nota em edição sumiu da lista (excluída em outra aba), o formulário continua com o texto.
  const editing = open?.kind === "edit" ? open.note : null;
  const notes =
    editing && !state.notes.some((note) => note.id === editing.id)
      ? [editing, ...state.notes]
      : state.notes;

  return (
    <div className={styles.notes}>
      {open?.kind === "new" ? (
        <StudyNoteForm
          topicSlug={topicSlug}
          studySessionId={studySessionId}
          onSaved={(note) => finish((current) => [note, ...current])}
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
            + Nova nota
          </button>
        </div>
      )}
      {notes.length === 0 ? (
        open?.kind !== "new" && (
          <p className={styles.empty}>
            Nenhuma nota ainda. Registre um resumo, uma explicação própria, uma dúvida ou um exemplo.
          </p>
        )
      ) : (
        <ul className={styles.list}>
          {notes.map((note) => (
            <li key={note.id}>
              {editing?.id === note.id ? (
                <StudyNoteForm
                  topicSlug={topicSlug}
                  studySessionId={studySessionId}
                  note={editing}
                  onSaved={(saved) =>
                    finish((current) => current.map((item) => (item.id === saved.id ? saved : item)))
                  }
                  onCancel={close}
                />
              ) : (
                <StudyNoteCard
                  note={note}
                  disabled={open !== null}
                  confirming={open?.kind === "delete" && open.note.id === note.id}
                  onEdit={() => setOpen({ kind: "edit", note })}
                  onDelete={() => setOpen({ kind: "delete", note })}
                  onDeleted={() =>
                    finish((current) => current.filter((item) => item.id !== note.id))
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
