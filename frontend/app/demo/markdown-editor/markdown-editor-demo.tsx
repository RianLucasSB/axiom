"use client";

import { useState } from "react";
import { MarkdownEditor } from "@/components/markdown-editor";

export function MarkdownEditorDemo() {
  const [value, setValue] = useState("");

  return (
    <>
      <MarkdownEditor
        label="Nota"
        placeholder="Escreva sua nota em markdown…"
        value={value}
        onChange={setValue}
      />
      <h2>Markdown gerado</h2>
      <pre data-testid="markdown-output" style={{ whiteSpace: "pre-wrap" }}>
        {value === "" ? "(vazio)" : value}
      </pre>
    </>
  );
}
