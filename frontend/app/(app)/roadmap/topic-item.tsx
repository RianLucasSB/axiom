import Link from "next/link";
import type { Difficulty, Topic } from "./curriculum-api";
import { PendingPrerequisites } from "./pending-prerequisites";
import styles from "./roadmap.module.css";

const DIFFICULTY_LABELS: Record<Difficulty, string> = {
  FOUNDATIONAL: "Fundamental",
  INTERMEDIATE: "Intermediário",
  ADVANCED: "Avançado",
};

export function TopicItem({ topic }: { topic: Topic }) {
  return (
    <li className={styles.topic}>
      <Link href={`/topics/${topic.slug}`}>{topic.title}</Link>
      <span className={styles.muted}>
        {DIFFICULTY_LABELS[topic.difficulty]} · {topic.estimatedHours} h
      </span>
      <PendingPrerequisites prerequisites={topic.prerequisites} />
    </li>
  );
}
