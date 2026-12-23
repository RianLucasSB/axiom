import type { LearningObjective } from "./topic-api";
import styles from "./topic.module.css";

export function TopicObjectives({ objectives }: { objectives: LearningObjective[] }) {
  return (
    <section aria-labelledby="topic-objectives" className={styles.section}>
      <h2 id="topic-objectives">Objetivos de aprendizagem</h2>
      {objectives.length === 0 ? (
        <p className={styles.muted}>Este Topic ainda não tem objetivos.</p>
      ) : (
        <ul className={styles.objectives}>
          {objectives.map(({ id, description }) => (
            <li key={id}>{description}</li>
          ))}
        </ul>
      )}
    </section>
  );
}
