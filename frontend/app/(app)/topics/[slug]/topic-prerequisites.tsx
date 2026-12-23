import Link from "next/link";
import { STATUS_LABELS } from "./messages";
import type { Prerequisite } from "./topic-api";
import styles from "./topic.module.css";

/** Um pré-requisito está pendente enquanto não for concluído. Ele avisa, mas não bloqueia. */
export function TopicPrerequisites({ prerequisites }: { prerequisites: Prerequisite[] }) {
  return (
    <section aria-labelledby="topic-prerequisites" className={styles.section}>
      <h2 id="topic-prerequisites">Pré-requisitos</h2>
      {prerequisites.length === 0 ? (
        <p className={styles.muted}>Este Topic não tem pré-requisitos.</p>
      ) : (
        <ul className={styles.prerequisites}>
          {prerequisites.map(({ id, slug, title, status }) => (
            <li key={id}>
              <Link href={`/topics/${slug}`}>{title}</Link>
              {status === "done" ? (
                <span className={styles.tag}>{STATUS_LABELS.done}</span>
              ) : (
                <span className={`${styles.tag} ${styles.pending}`}>
                  {/* U+FE0E pede o símbolo como texto, na cor do aviso, e não como emoji. */}
                  <span aria-hidden="true">{"\u26A0\uFE0E"}</span> Pendente · {STATUS_LABELS[status]}
                </span>
              )}
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
