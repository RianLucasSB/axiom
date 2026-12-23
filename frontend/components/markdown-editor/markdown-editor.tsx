"use client";

import { useRef, useState } from "react";
import { applyFormat, type EditorState, type Format } from "./format";
import styles from "./markdown-editor.module.css";
import { MarkdownPreview } from "./markdown-preview";

const FORMATS: { format: Format; label: string; icon: React.ReactNode }[] = [
  { format: "bold", label: "Negrito", icon: <strong>B</strong> },
  { format: "italic", label: "Itálico", icon: <em>I</em> },
  { format: "heading", label: "Heading", icon: "H" },
  { format: "list", label: "Lista", icon: "• Lista" },
  { format: "code", label: "Código", icon: <code>{"</>"}</code> },
];

type Props = {
  /** Markdown puro (`StudyNote.content`). */
  value: string;
  onChange: (value: string) => void;
  /** Nome acessível do campo. */
  label: string;
  placeholder?: string;
};

/** Editor markdown mínimo, controlado. Usado no Topic Detail e na Study Session. */
export function MarkdownEditor({ value, onChange, label, placeholder }: Props) {
  const textareaRef = useRef<HTMLTextAreaElement>(null);
  const [preview, setPreview] = useState(false);

  function format(kind: Format) {
    const textarea = textareaRef.current;
    if (!textarea) return;
    const next = applyFormat(textarea, kind);
    textarea.focus();
    replaceText(textarea, next);
    textarea.setSelectionRange(next.selectionStart, next.selectionEnd);
  }

  return (
    <div className={styles.editor}>
      <div className={styles.toolbar} role="group" aria-label={`Formatação: ${label}`}>
        {FORMATS.map(({ format: kind, label: name, icon }) => (
          <button
            key={kind}
            type="button"
            aria-label={name}
            title={name}
            disabled={preview}
            onClick={() => format(kind)}
          >
            {icon}
          </button>
        ))}
        <button
          type="button"
          className={styles.toggle}
          onClick={() => setPreview((current) => !current)}
        >
          {preview ? "Editar" : "Visualizar"}
        </button>
      </div>
      {/* Escondido, não desmontado: preserva seleção e histórico de desfazer. */}
      <textarea
        ref={textareaRef}
        className={styles.input}
        aria-label={label}
        placeholder={placeholder}
        value={value}
        onChange={(event) => onChange(event.target.value)}
        hidden={preview}
        rows={10}
      />
      {preview && (
        <div
          className={styles.preview}
          role="region"
          aria-label={`Visualização: ${label}`}
        >
          <MarkdownPreview value={value} />
        </div>
      )}
    </div>
  );
}

/**
 * Troca o texto do textarea como se fosse digitação: `insertText` mantém o
 * Ctrl+Z do navegador e dispara o `input` que o React entrega em `onChange`.
 */
function replaceText(textarea: HTMLTextAreaElement, next: EditorState) {
  const current = textarea.value;
  if (current === next.value) return;

  // Só o trecho que mudou, para o desfazer não selecionar o texto inteiro.
  const max = Math.min(current.length, next.value.length);
  let prefix = 0;
  while (prefix < max && current[prefix] === next.value[prefix]) prefix++;
  let suffix = 0;
  while (
    suffix < max - prefix &&
    current[current.length - 1 - suffix] === next.value[next.value.length - 1 - suffix]
  ) {
    suffix++;
  }
  const end = current.length - suffix;
  const text = next.value.slice(prefix, next.value.length - suffix);

  textarea.setSelectionRange(prefix, end);
  // execCommand é marcado como obsoleto, mas segue sendo a única API que
  // preserva o histórico de desfazer de um textarea.
  const inserted =
    typeof document.execCommand === "function" &&
    (text === ""
      ? document.execCommand("delete")
      : document.execCommand("insertText", false, text));
  if (!inserted) {
    textarea.setRangeText(text, prefix, end, "end");
    textarea.dispatchEvent(new Event("input", { bubbles: true }));
  }
}
