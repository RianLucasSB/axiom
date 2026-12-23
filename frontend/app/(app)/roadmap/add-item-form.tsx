"use client";

import { useId, useState, type ReactNode, type SubmitEvent } from "react";
import type { Difficulty } from "./curriculum-api";
import { createItem, type CreateError, type NewItem } from "./curriculum-edit-api";
import { DIFFICULTY_LABELS } from "./messages";
import styles from "./add-item.module.css";

/** Onde criar: o tipo do item e o pai dele. */
export type AddTarget = { kind: NewItem["kind"]; parentSlug: string; parentTitle: string };

export const KIND_LABELS: Record<NewItem["kind"], string> = {
  skill: "Skill",
  module: "Module",
  topic: "Topic",
};

// Os mesmos limites da API ("Editar o currículo" em backend/README.md).
const MAX_TITLE = 200;
const MAX_SLUG = 100;
const MAX_DESCRIPTION = 2000;
const MAX_HOURS = 1000;
const SLUG = /^[a-z0-9]+(-[a-z0-9]+)*$/;

type Field = "title" | "slug" | "estimatedHours";
type Errors = Partial<Record<Field, string>>;

const ERROR_MESSAGES: Record<Exclude<CreateError, "slug_taken">, string> = {
  unauthenticated: "Sua sessão terminou. Entre de novo para continuar.",
  invalid_request: "Algum campo é inválido. Revise os dados e tente de novo.",
  invalid_parent: "O item em que você está adicionando não existe mais. Recarregue a página.",
  unavailable: "Não foi possível concluir agora. Tente de novo.",
};

type Props = {
  target: AddTarget;
  /** Chamado depois de criar. O formulário segue em "Salvando…" até a promessa terminar. */
  onCreated: () => Promise<void>;
  onCancel: () => void;
};

export function AddItemForm({ target, onCreated, onCancel }: Props) {
  const { kind, parentTitle } = target;
  const [title, setTitle] = useState("");
  /** null enquanto o usuário não o editar: até lá, acompanha o título. */
  const [editedSlug, setEditedSlug] = useState<string | null>(null);
  const [errors, setErrors] = useState<Errors>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);
  const id = useId();

  const slug = editedSlug ?? suggestSlug(title);
  const name = `Adicionar ${KIND_LABELS[kind]} em ${parentTitle}`;

  async function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const data = new FormData(form);
    const text = (field: string) => String(data.get(field) ?? "").trim();

    function reject(found: Errors) {
      setErrors(found);
      const first = (["title", "slug", "estimatedHours"] as const).find((field) => found[field]);
      if (first) (form.elements.namedItem(first) as HTMLElement | null)?.focus();
    }

    setFormError(null);
    const hours = kind === "topic" ? text("estimatedHours") : null;
    const found = validate(text("title"), text("slug"), hours);
    reject(found);
    if (Object.keys(found).length > 0) return;

    setPending(true);
    const error = await createItem(newItem(target, text));
    if (error === null) {
      await onCreated();
      return;
    }
    setPending(false);
    if (error === "slug_taken") {
      const other = kind === "skill" ? "outra" : "outro";
      reject({ slug: `Este slug já está em uso por ${other} ${KIND_LABELS[kind]}. Escolha outro.` });
    } else {
      setFormError(ERROR_MESSAGES[error]);
    }
  }

  /** Atributos que ligam o campo ao erro (e à dica) dele. */
  const described = (field: Field, hint?: string) => ({
    "aria-invalid": errors[field] !== undefined,
    "aria-describedby":
      [errors[field] && `${id}-${field}-error`, hint].filter(Boolean).join(" ") || undefined,
  });
  const errorOf = (field: Field): ReactNode =>
    errors[field] && (
      <p id={`${id}-${field}-error`} className={styles.fieldError}>
        {errors[field]}
      </p>
    );

  return (
    // `noValidate`: os erros aparecem junto dos campos, e não nos balões do navegador.
    <form className={styles.form} aria-label={name} noValidate onSubmit={handleSubmit}>
      <strong>{name}</strong>
      <div className={styles.field}>
        <label htmlFor={`${id}-title`}>Título</label>
        <input
          id={`${id}-title`}
          name="title"
          value={title}
          onChange={(event) => setTitle(event.target.value)}
          maxLength={MAX_TITLE}
          required
          autoFocus
          {...described("title")}
        />
        {errorOf("title")}
      </div>
      <div className={styles.field}>
        <label htmlFor={`${id}-slug`}>Slug</label>
        <input
          id={`${id}-slug`}
          name="slug"
          value={slug}
          onChange={(event) => setEditedSlug(event.target.value)}
          maxLength={MAX_SLUG}
          required
          autoCapitalize="none"
          spellCheck={false}
          {...described("slug", `${id}-slug-hint`)}
        />
        <p id={`${id}-slug-hint`} className={styles.hint}>
          Identificador único, que não muda depois. Letras minúsculas sem acento, números e hífens.
        </p>
        {errorOf("slug")}
      </div>
      {kind === "skill" && (
        <div className={styles.field}>
          <label htmlFor={`${id}-description`}>Descrição (opcional)</label>
          <textarea
            id={`${id}-description`}
            name="description"
            maxLength={MAX_DESCRIPTION}
            rows={3}
          />
        </div>
      )}
      {kind === "topic" && (
        <div className={styles.row}>
          <div className={styles.field}>
            <label htmlFor={`${id}-difficulty`}>Dificuldade</label>
            <select id={`${id}-difficulty`} name="difficulty">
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
              min={1}
              max={MAX_HOURS}
              required
              {...described("estimatedHours")}
            />
            {errorOf("estimatedHours")}
          </div>
        </div>
      )}
      {formError && (
        <p role="alert" className="form-error">
          {formError}
        </p>
      )}
      <div className={styles.actions}>
        <button type="submit" className="button" disabled={pending}>
          {pending ? "Salvando…" : `Criar ${KIND_LABELS[kind]}`}
        </button>
        <button type="button" className="button" disabled={pending} onClick={onCancel}>
          Cancelar
        </button>
      </div>
    </form>
  );
}

function validate(title: string, slug: string, hours: string | null): Errors {
  const errors: Errors = {};
  if (!title) errors.title = "Informe um título.";
  if (!slug) errors.slug = "Informe um slug.";
  else if (!SLUG.test(slug)) {
    errors.slug = "Use só letras minúsculas sem acento, números e hífens, como em redes-neurais.";
  }
  if (hours !== null) {
    const value = Number(hours);
    if (!Number.isInteger(value) || value < 1 || value > MAX_HOURS) {
      errors.estimatedHours = `Informe um número inteiro de 1 a ${MAX_HOURS}.`;
    }
  }
  return errors;
}

function newItem({ kind, parentSlug }: AddTarget, text: (field: string) => string): NewItem {
  const common = { slug: text("slug"), title: text("title") };
  switch (kind) {
    case "skill":
      return {
        kind,
        learningTrackSlug: parentSlug,
        ...common,
        description: text("description") || null,
      };
    case "module":
      return { kind, skillSlug: parentSlug, ...common };
    case "topic":
      return {
        kind,
        moduleSlug: parentSlug,
        ...common,
        difficulty: text("difficulty") as Difficulty,
        estimatedHours: Number(text("estimatedHours")),
      };
  }
}

function suggestSlug(title: string): string {
  return title
    .normalize("NFD")
    .replace(/\p{Diacritic}/gu, "")
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .slice(0, MAX_SLUG)
    .replace(/^-+|-+$/g, "");
}
