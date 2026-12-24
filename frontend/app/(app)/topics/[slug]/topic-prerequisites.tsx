"use client";

import Link from "next/link";
import { useRef, useState } from "react";
import styles from "./topic.module.css";
import editStyles from "./activity-edit.module.css";
import { STATUS_LABELS } from "./messages";
import type { Prerequisite } from "./topic-api";
import { PREREQUISITE_ERROR_MESSAGES, TopicPrerequisiteForm } from "./topic-prerequisite-form";
import { removePrerequisite, type PrerequisiteError } from "./topic-prerequisites-api";

type Props = {
  slug: string;
  prerequisites: Prerequisite[];
  /** Os pré-requisitos gravados mudaram. Recebe os atuais: outra gravação pode terminar no meio. */
  onChange: (change: (current: Prerequisite[]) => Prerequisite[]) => void;
};

/** Um pré-requisito está pendente enquanto não for concluído. Ele avisa, mas não bloqueia. */
export function TopicPrerequisites({ slug, prerequisites, onChange }: Props) {
  const [mode, setMode] = useState<"initial" | "adding" | "closed">("initial");
  const [removing, setRemoving] = useState<string | null>(null);
  const [error, setError] = useState<PrerequisiteError | null>(null);
  const heading = useRef<HTMLHeadingElement>(null);

  async function handleRemove(prerequisiteSlug: string) {
    setRemoving(prerequisiteSlug);
    setError(null);
    const failure = await removePrerequisite(slug, prerequisiteSlug);
    setRemoving(null);
    if (failure) {
      setError(failure);
      return;
    }
    // O botão usado some com a linha: o foco não pode se perder.
    heading.current?.focus();
    onChange((current) => current.filter((item) => item.slug !== prerequisiteSlug));
  }

  return (
    <section aria-labelledby="topic-prerequisites" className={styles.section}>
      <h2 id="topic-prerequisites" ref={heading} tabIndex={-1}>
        Pré-requisitos
      </h2>
      {prerequisites.length === 0 ? (
        <p className={styles.muted}>Este Topic não tem pré-requisitos.</p>
      ) : (
        <ul className={styles.prerequisites}>
          {prerequisites.map(({ id, slug: prerequisiteSlug, title, status }) => (
            <li key={id}>
              <Link href={`/topics/${prerequisiteSlug}`}>{title}</Link>
              {status === "done" ? (
                <span className={styles.tag}>{STATUS_LABELS.done}</span>
              ) : (
                <span className={`${styles.tag} ${styles.pending}`}>
                  {/* U+FE0E pede o símbolo como texto, na cor do aviso, e não como emoji. */}
                  <span aria-hidden="true">{"\u26A0\uFE0E"}</span> Pendente · {STATUS_LABELS[status]}
                </span>
              )}
              <button
                type="button"
                className={editStyles.small}
                aria-label={`Remover pré-requisito ${title}`}
                disabled={removing !== null}
                onClick={() => handleRemove(prerequisiteSlug)}
              >
                {removing === prerequisiteSlug ? "Removendo…" : "Remover"}
              </button>
            </li>
          ))}
        </ul>
      )}
      {error && (
        <p role="alert" className="form-error">
          {PREREQUISITE_ERROR_MESSAGES[error]}
        </p>
      )}
      {mode === "adding" ? (
        <TopicPrerequisiteForm
          slug={slug}
          prerequisites={prerequisites}
          onAdded={(added) => {
            onChange(() => added);
            setMode("closed");
          }}
          onCancel={() => setMode("closed")}
        />
      ) : (
        <div className={styles.actions}>
          <button
            type="button"
            className="button"
            // Ao fechar o formulário, o foco volta para o botão que o abriu.
            autoFocus={mode === "closed"}
            onClick={() => {
              setError(null);
              setMode("adding");
            }}
          >
            Adicionar pré-requisito
          </button>
        </div>
      )}
    </section>
  );
}
