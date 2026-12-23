import { StudyNotes } from "@/components/study-notes";
import styles from "./topic.module.css";

export function TopicNotes({ topicSlug }: { topicSlug: string }) {
  return (
    <section aria-labelledby="topic-notes" className={styles.section}>
      <h2 id="topic-notes">Notas</h2>
      <StudyNotes topicSlug={topicSlug} />
    </section>
  );
}
