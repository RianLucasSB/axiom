import { AddItem } from "./add-item";
import type { Module } from "./curriculum-api";
import { MoveButtons } from "./move-buttons";
import styles from "./roadmap.module.css";
import { TopicItem } from "./topic-item";

type Props = { module: Module; position: number; count: number };

export function ModuleNode({ module, position, count }: Props) {
  return (
    <div className={styles.moduleNode}>
      {/* Fora do `<summary>`, que já é um botão. Antes do `<details>`, para que o Tab passe por
          aqui antes de entrar nos Topics; o CSS os põe à direita do título. */}
      <MoveButtons
        kind="module"
        slug={module.slug}
        title={module.title}
        position={position}
        count={count}
      />
      <details open className={styles.module}>
        <summary>
          <h5>{module.title}</h5>
        </summary>
        {module.topics.length === 0 ? (
          <p className={styles.muted}>Nenhum Topic neste Module.</p>
        ) : (
          <ul className={styles.topics}>
            {module.topics.map((topic, index) => (
              <TopicItem
                key={topic.id}
                topic={topic}
                position={index + 1}
                count={module.topics.length}
              />
            ))}
          </ul>
        )}
        <div className={styles.children}>
          <AddItem kind="topic" parentSlug={module.slug} parentTitle={module.title} />
        </div>
      </details>
    </div>
  );
}
