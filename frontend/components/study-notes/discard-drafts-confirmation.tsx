import Link from "next/link";
import styles from "./study-notes.module.css";

type Props = {
  /** Páginas com nota não salva, de `pagesWithDraft`. */
  pages: string[];
  onDiscard: () => void;
  onCancel: () => void;
};

/** Pergunta antes de sair da conta, que descarta os rascunhos. */
export function DiscardDraftsConfirmation({ pages, onDiscard, onCancel }: Props) {
  return (
    <div role="group" aria-label="Confirmar saída" className={styles.confirmation}>
      <p>Há nota não salva. Sair descarta o que você escreveu.</p>
      <ul className={styles.pages}>
        {pages.map((page) => (
          <li key={page}>
            <Link href={page} onClick={onCancel}>
              {page.startsWith("/session/")
                ? "Ver nota da Study Session"
                : `Ver nota do Topic ${page.slice("/topics/".length)}`}
            </Link>
          </li>
        ))}
      </ul>
      <div className={styles.actions}>
        <button type="button" className="button" autoFocus onClick={onCancel}>
          Continuar na conta
        </button>
        <button type="button" className={`button ${styles.danger}`} onClick={onDiscard}>
          Descartar e sair
        </button>
      </div>
    </div>
  );
}
