"use client";

import { useRef, useState } from "react";
import {
  RESOURCE_PRIORITY_LABELS,
  RESOURCE_STATUS_ERROR_MESSAGES,
  RESOURCE_TYPE_LABELS,
  STATUS_LABELS,
} from "./messages";
import {
  saveResourceStatus,
  type LearningResource,
  type ProgressError,
  type TopicStatus,
} from "./topic-api";
import styles from "./topic.module.css";

type StatusSaved = (id: number, status: TopicStatus) => void;

type Props = { resources: LearningResource[]; onStatusSaved: StatusSaved };

export function TopicResources({ resources, onStatusSaved }: Props) {
  return (
    <section aria-labelledby="topic-resources" className={styles.section}>
      <h2 id="topic-resources">Recursos</h2>
      {resources.length === 0 ? (
        <p className={styles.muted}>Este Topic ainda não tem recursos.</p>
      ) : (
        <>
          <ul className={styles.resources}>
            {resources.map((resource) => (
              <ResourceItem key={resource.id} resource={resource} onStatusSaved={onStatusSaved} />
            ))}
          </ul>
          <p className={styles.muted}>
            Marcar um recurso não conclui o Topic nem altera o Mastery da Skill.
          </p>
        </>
      )}
    </section>
  );
}

type ItemProps = { resource: LearningResource; onStatusSaved: StatusSaved };

function ResourceItem({ resource, onStatusSaved }: ItemProps) {
  const { type, title, url, priority, notes } = resource;
  return (
    <li className={styles.resource}>
      {url ? (
        <a href={url} target="_blank" rel="noreferrer">
          {title}
        </a>
      ) : (
        <span>{title}</span>
      )}
      <div className={styles.tags}>
        <span className={styles.tag}>{RESOURCE_PRIORITY_LABELS[priority]}</span>
        <span className={styles.tag}>{RESOURCE_TYPE_LABELS[type]}</span>
      </div>
      {notes && <p className={styles.muted}>{notes}</p>}
      <ResourceStatus resource={resource} onSaved={onStatusSaved} />
    </li>
  );
}

function ResourceStatus({
  resource: { id, title, status },
  onSaved,
}: {
  resource: LearningResource;
  onSaved: StatusSaved;
}) {
  // A escolha ainda não confirmada. `status` só muda com a resposta da API, então
  // descartar a escolha é o rollback.
  const [choice, setChoice] = useState<TopicStatus | null>(null);
  const [error, setError] = useState<ProgressError | null>(null);
  const latest = useRef<TopicStatus>(status);
  const saving = useRef(false);

  /**
   * Uma requisição por vez em cada recurso: em paralelo, o servidor poderia aplicá-las fora
   * de ordem. Escolhas feitas durante a gravação esperam, e só a última delas é enviada.
   */
  async function choose(next: TopicStatus) {
    latest.current = next;
    setChoice(next);
    setError(null);
    if (saving.current) return;

    saving.current = true;
    let sent: TopicStatus;
    let failure: ProgressError | null;
    do {
      sent = latest.current;
      const result = await saveResourceStatus(id, sent);
      failure = result.kind === "error" ? result.error : null;
      if (result.kind === "ok") onSaved(id, result.saved.status);
    } while (latest.current !== sent);
    saving.current = false;
    setChoice(null);
    setError(failure);
  }

  return (
    <>
      <label className={styles.resourceStatus}>
        Status
        <select
          aria-label={`Status de ${title}`}
          value={choice ?? status}
          onChange={(event) => choose(event.target.value as TopicStatus)}
        >
          {Object.entries(STATUS_LABELS).map(([value, label]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </select>
      </label>
      {error && (
        <p role="alert" className="form-error">
          {RESOURCE_STATUS_ERROR_MESSAGES[error]}
        </p>
      )}
    </>
  );
}
