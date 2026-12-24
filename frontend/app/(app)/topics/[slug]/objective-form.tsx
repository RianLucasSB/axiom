"use client";

import { useId, useState, type SubmitEvent } from "react";
import styles from "../../roadmap/add-item.module.css";
import { saveObjective } from "./content-api";
import { CONTENT_ERROR_MESSAGES, MAX_OBJECTIVE } from "./content-validation";
import type { LearningObjective } from "./topic-api";

type Props = {
  topicSlug: string;
  /** O objetivo em edição; ausente ao criar. */
  objective?: LearningObjective;
  onSaved: (objective: LearningObjective) => void;
  onCancel: () => void;
};

export function ObjectiveForm({ topicSlug, objective, onSaved, onCancel }: Props) {
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const id = useId();

  async function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    const description = String(new FormData(event.currentTarget).get("description")).trim();
    if (!description) {
      setError("Descreva o objetivo.");
      return;
    }
    setPending(true);
    setError(null);
    const result = await saveObjective(topicSlug, description, objective?.id);
    if (result.kind === "ok") {
      onSaved(result.saved);
      return;
    }
    setError(CONTENT_ERROR_MESSAGES[result.error]);
    setPending(false);
  }

  return (
    <form
      className={styles.form}
      aria-label={objective ? "Editar objetivo" : "Novo objetivo"}
      noValidate
      onSubmit={handleSubmit}
    >
      <div className={styles.field}>
        <label htmlFor={`${id}-description`}>O que saber fazer ou explicar ao final</label>
        <textarea
          id={`${id}-description`}
          name="description"
          rows={2}
          defaultValue={objective?.description}
          maxLength={MAX_OBJECTIVE}
          required
          autoFocus
        />
      </div>
      {error && (
        <p role="alert" className="form-error">
          {error}
        </p>
      )}
      <div className={styles.actions}>
        <button type="submit" className="button" disabled={pending}>
          {pending ? "Salvando…" : objective ? "Salvar" : "Criar objetivo"}
        </button>
        <button type="button" className="button" disabled={pending} onClick={onCancel}>
          Cancelar
        </button>
      </div>
    </form>
  );
}
