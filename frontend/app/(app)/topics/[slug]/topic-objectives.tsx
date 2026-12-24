"use client";

import { useState } from "react";
import { ContentActions, ContentRemoval, type OpenContent } from "./content-actions";
import { deleteContent } from "./content-api";
import { ObjectiveForm } from "./objective-form";
import type { LearningObjective } from "./topic-api";
import styles from "./topic.module.css";

type Props = {
  slug: string;
  objectives: LearningObjective[];
  /** Recebe a mudança, e não a lista pronta: outra gravação pode terminar no meio. */
  onEdited: (change: (objectives: LearningObjective[]) => LearningObjective[]) => void;
};

export function TopicObjectives({ slug, objectives, onEdited }: Props) {
  const [open, setOpen] = useState<OpenContent>(null);
  const close = () => setOpen(null);

  function edited(change: (objectives: LearningObjective[]) => LearningObjective[]) {
    onEdited(change);
    close();
  }

  return (
    <section aria-labelledby="topic-objectives" className={styles.section}>
      <h2 id="topic-objectives">Objetivos de aprendizagem</h2>
      {objectives.length === 0 ? (
        <p className={styles.muted}>Este Topic ainda não tem objetivos.</p>
      ) : (
        <ul className={styles.objectives}>
          {objectives.map((objective) => {
            const { id, description } = objective;
            const mine = open !== null && open.kind !== "new" && open.id === id ? open.kind : null;
            if (mine === "edit") {
              return (
                <li key={id}>
                  <ObjectiveForm
                    topicSlug={slug}
                    objective={objective}
                    onSaved={(saved) =>
                      edited((current) => current.map((item) => (item.id === id ? saved : item)))
                    }
                    onCancel={close}
                  />
                </li>
              );
            }
            return (
              <li key={id}>
                <div className={styles.objective}>
                  <span>{description}</span>
                  {mine === "remove" ? (
                    <ContentRemoval
                      remove={() => deleteContent("objectives", id)}
                      onRemoved={() =>
                        edited((current) => current.filter((item) => item.id !== id))
                      }
                      onCancel={close}
                    >
                      Excluir este objetivo? Ele sai do Topic para todos os usuários, e não dá para
                      desfazer.
                    </ContentRemoval>
                  ) : (
                    <ContentActions
                      name={`objetivo ${description}`}
                      disabled={open !== null}
                      onEdit={() => setOpen({ kind: "edit", id })}
                      onRemove={() => setOpen({ kind: "remove", id })}
                    />
                  )}
                </div>
              </li>
            );
          })}
        </ul>
      )}
      {open?.kind === "new" ? (
        <ObjectiveForm
          topicSlug={slug}
          onSaved={(created) => edited((current) => [...current, created])}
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
            Novo objetivo
          </button>
        </div>
      )}
    </section>
  );
}
