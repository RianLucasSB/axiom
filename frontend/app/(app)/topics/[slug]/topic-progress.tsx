"use client";

import { useState } from "react";
import { PROGRESS_ERROR_MESSAGES, STATUS_LABELS } from "./messages";
import {
  saveTopicProgress,
  type ProgressError,
  type TopicProgress,
  type TopicStatus,
} from "./topic-api";
import styles from "./topic.module.css";

type Props = {
  slug: string;
  progress: TopicProgress;
  onChange: (progress: TopicProgress) => void;
};

/** Progresso de conteúdo. O texto não pode sugerir que concluir o Topic altera o Mastery. */
export function TopicProgressSection({ slug, progress, onChange }: Props) {
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<ProgressError | null>(null);

  async function mark(status: TopicStatus) {
    setSaving(true);
    setError(null);
    const result = await saveTopicProgress(slug, status);
    if (result.kind === "ok") onChange(result.progress);
    else setError(result.error);
    setSaving(false);
  }

  const { status, startedAt, completedAt } = progress;

  return (
    <section aria-labelledby="topic-progress" className={styles.section}>
      <h2 id="topic-progress">Progresso de conteúdo</h2>
      <p role="status">
        <strong>{STATUS_LABELS[status]}</strong>
        {startedAt && ` · iniciado em ${formatDate(startedAt)}`}
        {completedAt && ` · concluído em ${formatDate(completedAt)}`}
      </p>
      <div className={styles.actions}>
        {status !== "in_progress" && (
          <button
            type="button"
            className="button"
            disabled={saving}
            onClick={() => mark("in_progress")}
          >
            {status === "done" ? "Reabrir Topic" : "Marcar como iniciado"}
          </button>
        )}
        {status !== "done" && (
          <button type="button" className="button" disabled={saving} onClick={() => mark("done")}>
            Marcar como concluído
          </button>
        )}
      </div>
      {error && (
        <p role="alert" className="form-error">
          {PROGRESS_ERROR_MESSAGES[error]}
        </p>
      )}
      <p className={styles.muted}>
        Indica que você estudou o conteúdo. Não altera o Mastery da Skill, que depende de Evidence.
      </p>
    </section>
  );
}

/** Dia no fuso do navegador: ao contrário da data-alvo de um Goal, é um instante. */
function formatDate(instant: string): string {
  return new Intl.DateTimeFormat("pt-BR").format(new Date(instant));
}
