"use client";

import { useId, useState, type ReactNode, type SubmitEvent } from "react";
import styles from "../../roadmap/add-item.module.css";
import { hoursError, MAX_HOURS, MAX_TITLE, titleError } from "../../roadmap/curriculum-validation";
import { DIFFICULTY_LABELS } from "./messages";
import type { Difficulty } from "./topic-api";
import { saveTopic, type TopicEditError, type TopicValues } from "./topic-edit-api";

const ERROR_MESSAGES: Record<TopicEditError, string> = {
  unauthenticated: "Sua sessão terminou. Entre de novo para continuar.",
  not_found: "Este Topic não existe mais.",
  invalid_request: "Algum campo é inválido. Revise os dados e tente de novo.",
  unavailable: "Não foi possível salvar o Topic agora. Tente de novo.",
};

type Field = "title" | "estimatedHours";
type Errors = Partial<Record<Field, string>>;

type Props = {
  slug: string;
  /** Os valores gravados, de onde a edição parte. */
  values: TopicValues;
  onSaved: (values: TopicValues) => void;
  onCancel: () => void;
};

/** Modo edição do Topic. O rascunho só existe aqui: cancelar desmonta o formulário e o descarta. */
export function TopicEditForm({ slug, values, onSaved, onCancel }: Props) {
  const [errors, setErrors] = useState<Errors>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);
  const id = useId();

  async function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const data = new FormData(form);
    const title = String(data.get("title")).trim();
    const hours = String(data.get("estimatedHours"));

    const found: Errors = { title: titleError(title), estimatedHours: hoursError(hours) };
    setErrors(found);
    setFormError(null);
    const first = (["title", "estimatedHours"] as const).find((field) => found[field]);
    if (first) {
      (form.elements.namedItem(first) as HTMLElement | null)?.focus();
      return;
    }

    setPending(true);
    const result = await saveTopic(slug, {
      title,
      difficulty: data.get("difficulty") as Difficulty,
      estimatedHours: Number(hours),
    });
    if (result.kind === "ok") {
      onSaved(result.values);
      return;
    }
    setFormError(ERROR_MESSAGES[result.error]);
    setPending(false);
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
    <form className={styles.form} aria-label="Editar Topic" noValidate onSubmit={handleSubmit}>
      <div className={styles.field}>
        <label htmlFor={`${id}-title`}>Título</label>
        <input
          id={`${id}-title`}
          name="title"
          defaultValue={values.title}
          maxLength={MAX_TITLE}
          required
          autoFocus
          {...described("title")}
        />
        {errorOf("title")}
      </div>
      <div className={styles.row}>
        <div className={styles.field}>
          <label htmlFor={`${id}-difficulty`}>Dificuldade</label>
          <select id={`${id}-difficulty`} name="difficulty" defaultValue={values.difficulty}>
            {Object.entries(DIFFICULTY_LABELS).map(([value, label]) => (
              <option key={value} value={value}>
                {label}
              </option>
            ))}
          </select>
        </div>
        <div className={styles.field}>
          <label htmlFor={`${id}-estimatedHours`}>Duração estimada (horas)</label>
          <input
            id={`${id}-estimatedHours`}
            name="estimatedHours"
            type="number"
            defaultValue={values.estimatedHours}
            min={1}
            max={MAX_HOURS}
            required
            {...described("estimatedHours")}
          />
          {errorOf("estimatedHours")}
        </div>
      </div>
      {formError && (
        <p role="alert" className="form-error">
          {formError}
        </p>
      )}
      <div className={styles.actions}>
        <button type="submit" className="button" disabled={pending}>
          {pending ? "Salvando…" : "Salvar"}
        </button>
        <button type="button" className="button" disabled={pending} onClick={onCancel}>
          Cancelar
        </button>
      </div>
    </form>
  );
}
