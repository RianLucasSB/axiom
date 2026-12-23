import Link from "next/link";
import styles from "./topic.module.css";

export function TopicNotFound() {
  return (
    <section className={styles.empty}>
      <p className={styles.muted}>404</p>
      <h1>Topic não encontrado</h1>
      <p className={styles.muted}>
        O endereço pode estar errado, ou o Topic saiu do currículo. Procure-o no Roadmap.
      </p>
      <Link href="/roadmap" className="button">
        Ir para o Roadmap
      </Link>
    </section>
  );
}
