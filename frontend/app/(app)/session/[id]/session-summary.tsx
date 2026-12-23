import Link from "next/link";
import { formatMinutes } from "./format";
import type { StudySession } from "./session-api";
import styles from "./session.module.css";

/** O texto não pode sugerir que concluir a sessão conclui a Activity ou altera o Mastery. */
export function SessionSummary({ session }: { session: StudySession }) {
  const { plannedDurationMinutes: planned, actualDurationMinutes: actual } = session;
  return (
    <section aria-labelledby="session-summary" className={styles.section}>
      <h2 id="session-summary">Planejado e realizado</h2>
      <dl className={styles.comparison}>
        <div>
          <dt>Planejado</dt>
          <dd>{planned === null ? "Sem duração planejada" : formatMinutes(planned)}</dd>
        </div>
        <div>
          <dt>Realizado</dt>
          <dd>{formatMinutes(actual ?? 0)}</dd>
        </div>
      </dl>
      <p className={styles.muted}>
        O realizado não inclui as pausas. A sessão registra tempo de estudo: não conclui a Activity
        nem o Topic e não altera o Mastery da Skill.
      </p>
      <p>
        <Link href={`/topics/${session.topicSlug}`} className="button">
          Voltar ao Topic
        </Link>
      </p>
    </section>
  );
}
