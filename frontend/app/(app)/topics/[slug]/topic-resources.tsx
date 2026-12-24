"use client";

import { useRef, useState } from "react";
import { ContentActions, ContentRemoval, type OpenContent } from "./content-actions";
import { deleteContent } from "./content-api";
import {
  RESOURCE_PRIORITY_LABELS,
  RESOURCE_STATUS_ERROR_MESSAGES,
  RESOURCE_TYPE_LABELS,
  STATUS_LABELS,
} from "./messages";
import { ResourceForm } from "./resource-form";
import {
  saveResourceStatus,
  type LearningResource,
  type ProgressError,
  type TopicStatus,
} from "./topic-api";
import styles from "./topic.module.css";

type StatusSaved = (id: number, status: TopicStatus) => void;

/** Recebe a mudança, e não a lista pronta: outra gravação pode terminar no meio. */
type Edited = (change: (resources: LearningResource[]) => LearningResource[]) => void;

type Props = {
  slug: string;
  resources: LearningResource[];
  onStatusSaved: StatusSaved;
  onEdited: Edited;
  /** Além de sair da lista, o recurso pode levar junto a Activity gerada dele. */
  onRemoved: (id: number) => void;
};

export function TopicResources({ slug, resources, onStatusSaved, onEdited, onRemoved }: Props) {
  const [open, setOpen] = useState<OpenContent>(null);
  const close = () => setOpen(null);

  return (
    <section aria-labelledby="topic-resources" className={styles.section}>
      <h2 id="topic-resources">Recursos</h2>
      {resources.length === 0 ? (
        <p className={styles.muted}>Este Topic ainda não tem recursos.</p>
      ) : (
        <>
          <ul className={styles.resources}>
            {resources.map((resource) => (
              <ResourceItem
                key={resource.id}
                slug={slug}
                resource={resource}
                open={open}
                onOpen={setOpen}
                onStatusSaved={onStatusSaved}
                onEdited={onEdited}
                onRemoved={onRemoved}
              />
            ))}
          </ul>
          <p className={styles.muted}>
            Marcar um recurso não conclui o Topic nem altera o Mastery da Skill.
          </p>
        </>
      )}
      {open?.kind === "new" ? (
        <ResourceForm
          topicSlug={slug}
          onSaved={(created) => {
            onEdited((current) => [...current, { ...created, status: "not_started" }]);
            close();
          }}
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
            Novo recurso
          </button>
        </div>
      )}
    </section>
  );
}

type ItemProps = Omit<Props, "resources"> & {
  resource: LearningResource;
  open: OpenContent;
  onOpen: (open: OpenContent) => void;
};

function ResourceItem({
  slug,
  resource,
  open,
  onOpen,
  onStatusSaved,
  onEdited,
  onRemoved,
}: ItemProps) {
  const { id, type, title, url, priority, notes } = resource;
  const mine = open !== null && open.kind !== "new" && open.id === id ? open.kind : null;
  const close = () => onOpen(null);

  if (mine === "edit") {
    return (
      <li>
        <ResourceForm
          topicSlug={slug}
          resource={resource}
          onSaved={(saved) => {
            onEdited((current) =>
              current.map((item) => (item.id === id ? { ...item, ...saved } : item)),
            );
            close();
          }}
          onCancel={close}
        />
      </li>
    );
  }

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
      {mine === "remove" ? (
        <ContentRemoval
          remove={() => deleteContent("resources", id)}
          onRemoved={() => {
            onRemoved(id);
            close();
          }}
          onCancel={close}
        >
          Excluir este recurso? Ele sai do Topic para todos os usuários, com o status que cada um
          marcou, e não dá para desfazer. A Activity gerada dele também sai, a menos que alguém já a
          tenha usado: nesse caso ela e o histórico de estudo ficam.
        </ContentRemoval>
      ) : (
        <ContentActions
          name={`recurso ${title}`}
          disabled={open !== null}
          onEdit={() => onOpen({ kind: "edit", id })}
          onRemove={() => onOpen({ kind: "remove", id })}
        />
      )}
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
