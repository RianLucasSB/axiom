import Link from "next/link";
import type { Topic } from "./curriculum-api";
import { DIFFICULTY_LABELS } from "./messages";
import { MoveButtons } from "./move-buttons";
import { PendingPrerequisites } from "./pending-prerequisites";
import styles from "./roadmap.module.css";

type Props = { topic: Topic; position: number; count: number };

export function TopicItem({ topic, position, count }: Props) {
  return (
    <li className={styles.topic}>
      <Link href={`/topics/${topic.slug}`}>{topic.title}</Link>
      <span className={`${styles.muted} ${styles.details}`}>
        {DIFFICULTY_LABELS[topic.difficulty]} · {topic.estimatedHours} h
      </span>
      <MoveButtons
        kind="topic"
        slug={topic.slug}
        title={topic.title}
        position={position}
        count={count}
      />
      <PendingPrerequisites prerequisites={topic.prerequisites} />
    </li>
  );
}
