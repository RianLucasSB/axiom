"use client";

import { useState, type SubmitEvent } from "react";
import { saveGoal, type CareerTrack, type Goal, type GoalPriority } from "./goals-api";
import styles from "./goals.module.css";
import { ERROR_MESSAGES, PRIORITY_LABELS } from "./messages";

type Props = {
  /** O Goal em edição; ausente ao criar. */
  goal?: Goal;
  careerTracks: CareerTrack[];
  onSaved: (goal: Goal) => void;
  onCancel: () => void;
};

export function GoalForm({ goal, careerTracks, onSaved, onCancel }: Props) {
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const text = (name: string) => String(form.get(name)).trim();
    const title = text("title");
    // `required` aceita um título só com espaços.
    if (!title) {
      setError("Informe um título.");
      return;
    }
    setPending(true);
    setError(null);
    const result = await saveGoal(
      {
        title,
        description: text("description") || null,
        priority: text("priority") as GoalPriority,
        targetDate: text("targetDate") || null,
        careerTrackId: text("careerTrackId"),
      },
      goal?.id,
    );
    if (result.kind === "ok") {
      onSaved(result.goal);
      return;
    }
    setError(ERROR_MESSAGES[result.error]);
    setPending(false);
  }

  return (
    <form
      className={`${styles.card} ${styles.form}`}
      aria-label={goal ? "Editar Goal" : "Novo Goal"}
      onSubmit={handleSubmit}
    >
      <h2>{goal ? "Editar Goal" : "Novo Goal"}</h2>
      <label>
        Título
        <input name="title" defaultValue={goal?.title} maxLength={200} required autoFocus />
      </label>
      <label>
        Descrição (opcional)
        <textarea
          name="description"
          defaultValue={goal?.description ?? ""}
          maxLength={2000}
          rows={3}
        />
      </label>
      <label>
        Career Track
        {/* Ao criar, vale o primeiro da lista: FDE/AI Engineer é o padrão sugerido (docs/flows.md). */}
        <select name="careerTrackId" defaultValue={goal?.careerTrackId} required>
          {careerTracks.map((track) => (
            <option key={track.id} value={track.id}>
              {track.name}
            </option>
          ))}
        </select>
      </label>
      <div className={styles.row}>
        <label>
          Prioridade
          <select name="priority" defaultValue={goal?.priority ?? "MEDIUM"}>
            {Object.entries(PRIORITY_LABELS).map(([value, label]) => (
              <option key={value} value={value}>
                {label}
              </option>
            ))}
          </select>
        </label>
        <label>
          Data-alvo (opcional)
          {/* Sem `max`, o navegador aceita anos de seis dígitos, que o backend recusa. */}
          <input
            name="targetDate"
            type="date"
            defaultValue={goal?.targetDate ?? ""}
            max="9999-12-31"
          />
        </label>
      </div>
      {error && (
        <p role="alert" className="form-error">
          {error}
        </p>
      )}
      <div className={styles.actions}>
        <button type="submit" className="button" disabled={pending}>
          {pending ? "Salvando…" : goal ? "Salvar" : "Criar Goal"}
        </button>
        <button type="button" className="button" disabled={pending} onClick={onCancel}>
          Cancelar
        </button>
      </div>
    </form>
  );
}
