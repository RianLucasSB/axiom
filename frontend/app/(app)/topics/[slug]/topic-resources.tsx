import { RESOURCE_PRIORITY_LABELS, RESOURCE_TYPE_LABELS } from "./messages";
import type { LearningResource } from "./topic-api";
import styles from "./topic.module.css";

export function TopicResources({ resources }: { resources: LearningResource[] }) {
  return (
    <section aria-labelledby="topic-resources" className={styles.section}>
      <h2 id="topic-resources">Recursos</h2>
      {resources.length === 0 ? (
        <p className={styles.muted}>Este Topic ainda não tem recursos.</p>
      ) : (
        <ul className={styles.resources}>
          {resources.map((resource) => (
            <ResourceItem key={resource.id} resource={resource} />
          ))}
        </ul>
      )}
    </section>
  );
}

function ResourceItem({ resource: { type, title, url, priority, notes } }: { resource: LearningResource }) {
  return (
    <li className={styles.resource}>
      {url ? (
        <a href={url} target="_blank" rel="noreferrer">
          {title}
        </a>
      ) : (
        <span>{title}</span>
      )}
      <div className={styles.tags}>
        <span className={styles.tag}>{RESOURCE_PRIORITY_LABELS[priority]}</span>
        <span className={styles.tag}>{RESOURCE_TYPE_LABELS[type]}</span>
      </div>
      {notes && <p className={styles.muted}>{notes}</p>}
    </li>
  );
}
