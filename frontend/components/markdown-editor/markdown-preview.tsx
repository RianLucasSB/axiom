import Markdown, { type Components } from "react-markdown";
import styles from "./markdown-editor.module.css";

const components: Components = {
  // Abre em outra aba para não descartar uma nota ainda não salva. URL com
  // protocolo inseguro chega vazia do react-markdown: vira texto, não link.
  a: ({ href, title, children }) =>
    href ? (
      <a href={href} title={title} target="_blank" rel="noopener noreferrer">
        {children}
      </a>
    ) : (
      <span>{children}</span>
    ),
};

/**
 * Renderiza markdown não confiável. A segurança vem do react-markdown: ele cria
 * elementos React (sem `dangerouslySetInnerHTML`), mostra HTML embutido como
 * texto e descarta URLs com protocolo inseguro. Não adicionar `rehype-raw` nem
 * trocar o `urlTransform` padrão sem incluir um sanitizador.
 */
export function MarkdownPreview({ value }: { value: string }) {
  if (value.trim() === "") {
    return <p className={styles.empty}>Nada para visualizar.</p>;
  }
  return <Markdown components={components}>{value}</Markdown>;
}
