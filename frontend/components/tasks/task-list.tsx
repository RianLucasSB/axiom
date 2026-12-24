"use client";

import { useState, type ReactNode } from "react";
import { TASK_ERROR_MESSAGES } from "./messages";
import { deleteTask, saveTaskStatus, type Task, type TaskError } from "./tasks-api";
import styles from "./task-list.module.css";

type Props = {
  tasks: Task[];
  /** Recebe a Task como o backend a gravou. */
  onSaved: (task: Task) => void;
  /** Sem ele, a lista não oferece remover. */
  onRemoved?: (task: Task) => void;
  /** O que mais dá para fazer com a Task, além de concluir e remover. */
  renderAction?: (task: Task) => ReactNode;
};

/** Checklist de Tasks. Grava cada mudança e avisa quem guarda a lista; não busca dados. */
export function TaskList({ tasks, ...item }: Props) {
  return (
    <ul className={styles.tasks}>
      {tasks.map((task) => (
        <TaskItem key={task.id} task={task} {...item} />
      ))}
    </ul>
  );
}

/** Cada item salva por conta própria: dá para marcar outro enquanto um ainda está salvando. */
function TaskItem({
  task,
  onSaved,
  onRemoved,
  renderAction,
}: { task: Task } & Omit<Props, "tasks">) {
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<TaskError | null>(null);
  const [reopened, setReopened] = useState(false);
  const linked = task.sourceActivityId !== null;
  const action = renderAction?.(task);

  async function toggle(done: boolean) {
    setSaving(true);
    setError(null);
    setReopened(false);
    const result = await saveTaskStatus(task.id, done ? "DONE" : "PENDING");
    if (result.kind === "ok") {
      onSaved(result.task);
      setReopened(result.task.status === "PENDING");
    } else {
      setError(result.error);
    }
    setSaving(false);
  }

  async function remove() {
    setSaving(true);
    setError(null);
    const failure = await deleteTask(task.id);
    if (!failure) {
      onRemoved?.(task);
      return;
    }
    setError(failure);
    setSaving(false);
  }

  return (
    <li className={styles.task}>
      <label className={styles.label}>
        <input
          type="checkbox"
          checked={task.status === "DONE"}
          disabled={saving}
          onChange={(event) => toggle(event.target.checked)}
        />
        <span className={task.status === "DONE" ? styles.done : undefined}>{task.title}</span>
        <span className={styles.muted}>{linked ? "Vinculada a uma Activity" : "Task avulsa"}</span>
      </label>
      {onRemoved && (
        <button
          type="button"
          className="button"
          aria-label={`Remover ${task.title}`}
          disabled={saving}
          onClick={remove}
        >
          Remover
        </button>
      )}
      {action && <div className={styles.action}>{action}</div>}
      {linked && reopened && (
        <p role="status" className={`${styles.message} ${styles.muted}`}>
          Task reaberta. A Activity continua concluída; para reabri-la, abra o Topic dela.
        </p>
      )}
      {error && (
        <p role="alert" className={`${styles.message} form-error`}>
          {TASK_ERROR_MESSAGES[error]}
        </p>
      )}
    </li>
  );
}
