"use client";

import { useId, useState, type ReactNode, type SubmitEvent } from "react";
import styles from "../../roadmap/add-item.module.css";
import { MAX_TITLE, titleError } from "../../roadmap/curriculum-validation";
import { saveResource, type ResourceDefinition } from "./content-api";
import { CONTENT_ERROR_MESSAGES, MAX_NOTES, MAX_URL, urlError } from "./content-validation";
import { RESOURCE_PRIORITY_LABELS, RESOURCE_TYPE_LABELS } from "./messages";
import type { LearningResource } from "./topic-api";

type Field = "title" | "url";
type Errors = Partial<Record<Field, string>>;

type Props = {
  topicSlug: string;
  /** O recurso em edição; ausente ao criar. */
  resource?: LearningResource;
  onSaved: (resource: ResourceDefinition) => void;
  onCancel: () => void;
};

export function ResourceForm({ topicSlug, resource, onSaved, onCancel }: Props) {
  const [errors, setErrors] = useState<Errors>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);
  const id = useId();

  async function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const data = new FormData(form);
    const text = (name: string) => String(data.get(name)).trim();
    const title = text("title");
    const url = text("url");

    const show = (found: Errors) => {
      setErrors(found);
      const first = (["title", "url"] as const).find((field) => found[field]);
      if (first) (form.elements.namedItem(first) as HTMLElement | null)?.focus();
      return first !== undefined;
    };
    setFormError(null);
    if (show({ title: titleError(title), url: urlError(url) })) return;

    setPending(true);
    const result = await saveResource(
      topicSlug,
      {
        type: data.get("type") as LearningResource["type"],
        title,
        url: url || null,
        priority: data.get("priority") as LearningResource["priority"],
        notes: text("notes") || null,
      },
      resource?.id,
    );
    if (result.kind === "ok") {
      onSaved(result.saved);
      return;
    }
    setPending(false);
    const message = CONTENT_ERROR_MESSAGES[result.error];
    if (result.error === "invalid_url") show({ url: message });
    else setFormError(message);
  }

  /** Atributos que ligam o campo ao erro dele. */
  const described = (field: Field) => ({
    "aria-invalid": errors[field] !== undefined,
    "aria-describedby": errors[field] && `${id}-${field}-error`,
  });
  const errorOf = (field: Field): ReactNode =>
    errors[field] && (
      <p id={`${id}-${field}-error`} className={styles.fieldError}>
        {errors[field]}
      </p>
    );

  return (
    // `noValidate`: os erros aparecem junto dos campos, e não nos balões do navegador.
    <form
      className={styles.form}
      aria-label={resource ? "Editar recurso" : "Novo recurso"}
      noValidate
      onSubmit={handleSubmit}
    >
      <div className={styles.field}>
        <label htmlFor={`${id}-title`}>Título</label>
        <input
          id={`${id}-title`}
          name="title"
          defaultValue={resource?.title}
          maxLength={MAX_TITLE}
          required
          autoFocus
          {...described("title")}
        />
        {errorOf("title")}
      </div>
      <div className={styles.field}>
        <label htmlFor={`${id}-url`}>URL (opcional)</label>
        <input
          id={`${id}-url`}
          name="url"
          type="url"
          defaultValue={resource?.url ?? ""}
          maxLength={MAX_URL}
          placeholder="https://"
          {...described("url")}
        />
        {errorOf("url")}
      </div>
      <div className={styles.row}>
        <div className={styles.field}>
          <label htmlFor={`${id}-type`}>Tipo</label>
          <select id={`${id}-type`} name="type" defaultValue={resource?.type ?? "ARTICLE"}>
            <Options labels={RESOURCE_TYPE_LABELS} />
          </select>
        </div>
        <div className={styles.field}>
          <label htmlFor={`${id}-priority`}>Prioridade</label>
          <select
            id={`${id}-priority`}
            name="priority"
            defaultValue={resource?.priority ?? "COMPLEMENTARY"}
          >
            <Options labels={RESOURCE_PRIORITY_LABELS} />
          </select>
        </div>
      </div>
      <div className={styles.field}>
        <label htmlFor={`${id}-notes`}>Descrição (opcional)</label>
        <textarea
          id={`${id}-notes`}
          name="notes"
          rows={2}
          defaultValue={resource?.notes ?? ""}
          maxLength={MAX_NOTES}
        />
      </div>
      {formError && (
        <p role="alert" className="form-error">
          {formError}
        </p>
      )}
      <div className={styles.actions}>
        <button type="submit" className="button" disabled={pending}>
          {pending ? "Salvando…" : resource ? "Salvar" : "Criar recurso"}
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
