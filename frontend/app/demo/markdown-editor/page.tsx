import type { Metadata } from "next";
import { MarkdownEditorDemo } from "./markdown-editor-demo";

export const metadata: Metadata = { title: "Demo: editor markdown — Axiom" };

export default function MarkdownEditorDemoPage() {
  return (
    <>
      <h1>Editor markdown</h1>
      <p>
        Demonstração do componente compartilhado pelo Topic Detail e pela Study
        Session. Nada aqui é salvo.
      </p>
      <MarkdownEditorDemo />
    </>
  );
}
