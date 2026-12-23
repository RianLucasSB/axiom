"use client";

import { useState, type SubmitEvent } from "react";
import { createTask, TASK_ERROR_MESSAGES, type Task } from "@/components/tasks";
import styles from "./plan.module.css";

type Props = { day: string; onAdded: (task: Task) => void };

export function NewTaskForm({ day, onAdded }: Props) {
  const [title, setTitle] = useState("");
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    // `required` aceita um título só com espaços.
    if (!title.trim()) {
      setError("Informe um título.");
      return;
    }
    setPending(true);
    setError(null);
    const result = await createTask({ date: day, title: title.trim() });
    if (result.kind === "ok") {
      setTitle("");
      onAdded(result.task);
    } else {
      setError(TASK_ERROR_MESSAGES[result.error]);
    }
    setPending(false);
  }

  return (
    <section aria-labelledby="new-task-title" className={styles.section}>
      <h2 id="new-task-title">Adicionar Task avulsa</h2>
      <form className={styles.form} onSubmit={handleSubmit}>
        <label className={styles.field}>
          Título
          <input
            value={title}
            maxLength={200}
            required
            readOnly={pending}
            onChange={(event) => setTitle(event.target.value)}
          />
        </label>
        <button type="submit" className="button" disabled={pending}>
          {pending ? "Adicionando…" : "Adicionar Task"}
        </button>
      </form>
      {error && (
        <p role="alert" className="form-error">
          {error}
        </p>
      )}
    </section>
  );
}
