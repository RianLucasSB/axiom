"use client";

import { useState } from "react";
import { SkillMasteryBadge } from "@/components/mastery";
import { DIFFICULTY_LABELS } from "./messages";
import type { Topic } from "./topic-api";
import type { TopicValues } from "./topic-edit-api";
import { TopicEditForm } from "./topic-edit-form";
import styles from "./topic.module.css";

type Props = {
  topic: Topic;
  /** Os campos básicos foram gravados. */
  onEdited: (values: TopicValues) => void;
};

export function TopicHeader({ topic, onEdited }: Props) {
  const [mode, setMode] = useState<"initial" | "editing" | "closed">("initial");
  const editing = mode === "editing";

  return (
    <header className={styles.header}>
      <h1>{topic.title}</h1>
      <dl className={styles.details}>
        <div>
          <dt>Learning Track</dt>
          <dd>{topic.learningTrack.title}</dd>
        </div>
        <div>
          <dt>Skill</dt>
          <dd>
            {topic.skill.title} <SkillMasteryBadge skill={topic.skill.slug} />
          </dd>
        </div>
        <div>
          <dt>Module</dt>
          <dd>{topic.module.title}</dd>
        </div>
        {!editing && (
          <>
            <div>
              <dt>Dificuldade</dt>
              <dd>{DIFFICULTY_LABELS[topic.difficulty]}</dd>
            </div>
            <div>
              <dt>Duração estimada</dt>
              <dd>{topic.estimatedHours} h</dd>
            </div>
          </>
        )}
      </dl>
      {editing ? (
        <TopicEditForm
          slug={topic.slug}
          values={topic}
          onSaved={(values) => {
            onEdited(values);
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
            onClick={() => setMode("editing")}
          >
            Editar Topic
          </button>
        </div>
      )}
    </header>
  );
}
