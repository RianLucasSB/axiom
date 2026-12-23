import Link from "next/link";
import type { Topic } from "./curriculum-api";
import { DIFFICULTY_LABELS } from "./messages";
import { PendingPrerequisites } from "./pending-prerequisites";
import styles from "./roadmap.module.css";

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
