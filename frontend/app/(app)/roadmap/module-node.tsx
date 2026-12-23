import { AddItem } from "./add-item";
import type { Module } from "./curriculum-api";
import styles from "./roadmap.module.css";
import { TopicItem } from "./topic-item";

export function ModuleNode({ module }: { module: Module }) {
  return (
    <details open className={styles.module}>
      <summary>
        <h5>{module.title}</h5>
      </summary>
      {module.topics.length === 0 ? (
        <p className={styles.muted}>Nenhum Topic neste Module.</p>
      ) : (
        <ul className={styles.topics}>
          {module.topics.map((topic) => (
            <TopicItem key={topic.id} topic={topic} />
          ))}
        </ul>
      )}
      <div className={styles.children}>
        <AddItem kind="topic" parentSlug={module.slug} parentTitle={module.title} />
      </div>
    </details>
  );
}
