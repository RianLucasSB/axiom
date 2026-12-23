"use client";

import { useState, type SubmitEvent } from "react";
import type { Activity } from "./activity-api";
import { saveActivity } from "./activity-edit-api";
import { ACTIVITY_EDIT_ERROR_MESSAGES, ACTIVITY_PRIORITY_LABELS } from "./activity-edit-messages";
import styles from "./activity-edit.module.css";
import { RESOURCE_TYPE_LABELS } from "./messages";

/** O limite do backend: 1000 horas. */
const MAX_MINUTES = 60_000;

type Props = {
  topicSlug: string;
  /** A Activity em edição; ausente ao criar. */
  activity?: Activity;
  onSaved: (activity: Activity) => void;
  onCancel: () => void;
};

export function ActivityForm({ topicSlug, activity, onSaved, onCancel }: Props) {
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const title = String(form.get("title")).trim();
    if (!title) {
      setError("Informe um título.");
      return;
    }
    const minutes = Number(form.get("minutes"));
    if (!Number.isInteger(minutes) || minutes <= 0) {
      setError("A duração precisa ser um número inteiro de minutos maior que zero.");
      return;
    }
    if (minutes > MAX_MINUTES) {
      setError("A duração pode ter no máximo 60.000 minutos (1.000 horas).");
      return;
    }
    setPending(true);
    setError(null);
    const result = await saveActivity(
      topicSlug,
      {
        type: form.get("type") as Activity["type"],
        title,
        estimatedDurationMinutes: minutes,
        priority: form.get("priority") as Activity["priority"],
      },
      activity?.id,
    );
    if (result.kind === "ok") {
      onSaved(result.activity);
      return;
    }
    setError(ACTIVITY_EDIT_ERROR_MESSAGES[result.error]);
    setPending(false);
  }

  const name = activity ? "Editar Activity" : "Nova Activity";

  return (
    // `noValidate`: as mensagens são as daqui, em português, e não as do navegador.
    <form className={styles.form} aria-label={name} noValidate onSubmit={handleSubmit}>
      <h3>{name}</h3>
      <label>
        Título
        <input name="title" defaultValue={activity?.title} maxLength={200} required autoFocus />
      </label>
      <div className={styles.row}>
        <label>
          Tipo
          <select name="type" defaultValue={activity?.type ?? "PRACTICE"}>
            <Options labels={RESOURCE_TYPE_LABELS} />
          </select>
        </label>
        <label>
          Duração (minutos)
          <input
            name="minutes"
            type="number"
            defaultValue={activity?.estimatedDurationMinutes}
            min={1}
            max={MAX_MINUTES}
            required
          />
        </label>
        <label>
          Prioridade
          <select name="priority" defaultValue={activity?.priority ?? "MEDIUM"}>
            <Options labels={ACTIVITY_PRIORITY_LABELS} />
          </select>
        </label>
      </div>
      {error && (
        <p role="alert" className="form-error">
          {error}
        </p>
      )}
      <div className={styles.actions}>
        <button type="submit" className="button" disabled={pending}>
          {pending ? "Salvando…" : activity ? "Salvar" : "Criar Activity"}
        </button>
        <button type="button" className="button" disabled={pending} onClick={onCancel}>
          Cancelar
        </button>
      </div>
    </form>
  );
}

function Options({ labels }: { labels: Record<string, string> }) {
  return Object.entries(labels).map(([value, label]) => (
    <option key={value} value={value}>
      {label}
    </option>
  ));
}
