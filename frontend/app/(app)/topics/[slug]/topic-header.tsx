import { SkillMasteryBadge } from "@/components/mastery";
import { DIFFICULTY_LABELS } from "./messages";
import type { Topic } from "./topic-api";
import styles from "./topic.module.css";

export function TopicHeader({ topic }: { topic: Topic }) {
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
        <div>
          <dt>Dificuldade</dt>
          <dd>{DIFFICULTY_LABELS[topic.difficulty]}</dd>
        </div>
        <div>
          <dt>Duração estimada</dt>
          <dd>{topic.estimatedHours} h</dd>
        </div>
      </dl>
    </header>
  );
}
