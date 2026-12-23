import Link from "next/link";
import styles from "./session.module.css";

export function SessionNotFound() {
  return (
    <section className={styles.empty}>
      <p className={styles.muted}>404</p>
      <h1>Study Session não encontrada</h1>
      <p className={styles.muted}>O endereço pode estar errado, ou a sessão não existe mais.</p>
      <Link href="/session" className="button">
        Ver a sessão atual
      </Link>
    </section>
  );
}
