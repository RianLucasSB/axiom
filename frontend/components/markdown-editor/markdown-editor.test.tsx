import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { useState } from "react";
import { afterEach, describe, expect, it } from "vitest";
import { MarkdownEditor } from "./markdown-editor";
import { MarkdownPreview } from "./markdown-preview";

afterEach(cleanup);

function Host({ initial }: { initial: string }) {
  const [value, setValue] = useState(initial);
  return <MarkdownEditor label="Nota" value={value} onChange={setValue} />;
}

const click = (name: string) => fireEvent.click(screen.getByRole("button", { name }));
const textarea = () =>
  screen.getByLabelText<HTMLTextAreaElement>("Nota", { selector: "textarea" });

describe("barra de formatação", () => {
  it.each([
    ["Negrito", "**texto**", "strong"],
    ["Itálico", "*texto*", "em"],
    ["Heading", "## texto", "h2"],
    ["Lista", "- texto", "ul > li"],
    ["Código", "`texto`", "code"],
  ])("%s gera %s e renderiza como <%s>", (button, markdown, selector) => {
    render(<Host initial="texto" />);
    textarea().setSelectionRange(0, 5);
    click(button);
    expect(textarea().value).toBe(markdown);

    click("Visualizar");
    const preview = screen.getByRole("region", { name: "Visualização: Nota" });
    expect(preview.querySelector(selector)?.textContent).toBe("texto");
  });
});

describe("toggle de visualização", () => {
  it("alterna entre edição e renderizado sem perder o texto", () => {
    render(<Host initial="**oi**" />);
    expect(screen.queryByRole("region")).toBeNull();

    click("Visualizar");
    expect(textarea().hidden).toBe(true);
    expect(screen.getByRole("region").querySelector("strong")?.textContent).toBe("oi");
    expect(screen.getByRole<HTMLButtonElement>("button", { name: "Negrito" }).disabled).toBe(true);

    click("Editar");
    expect(screen.queryByRole("region")).toBeNull();
    expect(textarea().hidden).toBe(false);
    expect(textarea().value).toBe("**oi**");
  });

  it("mostra estado vazio", () => {
    render(<Host initial="  " />);
    click("Visualizar");
    expect(screen.getByRole("region").textContent).toBe("Nada para visualizar.");
  });
});

describe("sanitização", () => {
  it.each([
    "<script>alert(1)</script>",
    '<img src=x onerror="alert(1)">',
    'texto <svg onload="alert(1)"></svg> texto',
    '<iframe src="javascript:alert(1)"></iframe>',
    '<a href="javascript:alert(1)">x</a>',
  ])("HTML vira texto: %s", (html) => {
    const { container } = render(<MarkdownPreview value={html} />);
    expect(container.querySelector("script, img, svg, iframe, a")).toBeNull();
    expect(container.textContent).toContain(html);
  });

  it.each([
    "[x](javascript:alert(1))",
    "[x](JaVaScRiPt:alert(1))",
    "[x](&#106;avascript:alert(1))",
    "[x](data:text/html,<script>alert(1)</script>)",
    "[x](vbscript:msgbox(1))",
    "[x][r]\n\n[r]: javascript:alert(1)",
  ])("link com protocolo inseguro não vira <a>: %s", (markdown) => {
    const { container } = render(<MarkdownPreview value={markdown} />);
    expect(container.querySelector("a")).toBeNull();
    expect(container.textContent).toContain("x");
  });

  it("imagem com protocolo inseguro perde a URL", () => {
    const { container } = render(<MarkdownPreview value="![x](javascript:alert(1))" />);
    expect(container.innerHTML).not.toContain("javascript:");
  });

  it("link http(s) continua funcionando, em outra aba", () => {
    const { container } = render(<MarkdownPreview value="[x](https://example.com)" />);
    const link = container.querySelector("a");
    expect(link?.getAttribute("href")).toBe("https://example.com");
    expect(link?.getAttribute("rel")).toBe("noopener noreferrer");
  });
});
