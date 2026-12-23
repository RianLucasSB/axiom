import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { StudyNotes } from "./study-notes";
import type { StudyNote } from "./study-notes-api";

const note = (id: string, values: Partial<StudyNote> = {}): StudyNote => ({
  id,
  type: "summary",
  content: `nota ${id}`,
  topicSlug: "python",
  studySessionId: null,
  createdAt: "2026-12-20T15:00:00Z",
  ...values,
});

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status });

/** O que `GET /api/notes` devolve; as escritas usam `respond`. */
let notes: StudyNote[];
let respond: () => Response | Promise<Response>;
const fetchMock = vi.fn<typeof fetch>(async (_, init) => (init?.method ? respond() : json(notes)));

beforeEach(() => {
  document.cookie = "XSRF-TOKEN=token";
  notes = [];
  respond = () => json({}, 500);
  vi.stubGlobal("fetch", fetchMock);
});

afterEach(() => {
  cleanup();
  fetchMock.mockClear();
  vi.unstubAllGlobals();
});

const click = (name: string | RegExp) => fireEvent.click(screen.getByRole("button", { name }));
const textarea = () =>
  screen.getByLabelText<HTMLTextAreaElement>("Conteúdo da nota", { selector: "textarea" });
const write = (value: string) => fireEvent.change(textarea(), { target: { value } });
const writes = () => fetchMock.mock.calls.filter(([, init]) => init?.method);
const lastBody = () => JSON.parse(String(writes().at(-1)![1]!.body)) as object;

async function open(name: string | RegExp) {
  render(<StudyNotes topicSlug="python" />);
  await screen.findByRole("button", { name: "+ Nova nota" });
  click(name);
}

describe("lista", () => {
  it("mostra tipo, data e markdown renderizado, na ordem da API", async () => {
    notes = [
      note("a", { type: "question", content: "## Título\n\n- **item**" }),
      note("b", { type: "explanation" }),
    ];
    render(<StudyNotes topicSlug="python" />);
    const [first, second] = await screen.findAllByRole("article");
    expect(within(first).getByText("Dúvida")).toBeTruthy();
    expect(first.querySelector("time")?.dateTime).toBe("2026-12-20T15:00:00Z");
    expect(within(first).getByRole("heading", { name: "Título" })).toBeTruthy();
    expect(first.querySelector("li strong")?.textContent).toBe("item");
    expect(within(second).getByText("Explicação própria")).toBeTruthy();
    expect(fetchMock.mock.calls[0][0]).toBe("/api/notes?topicSlug=python");
  });

  it("vazia, avisa e permite criar", async () => {
    render(<StudyNotes topicSlug="python" />);
    expect(await screen.findByText(/Nenhuma nota ainda/)).toBeTruthy();
    expect(screen.getByRole("button", { name: "+ Nova nota" })).toBeTruthy();
  });

  it("falha ao carregar não parece lista vazia e permite tentar de novo", async () => {
    fetchMock.mockResolvedValueOnce(json({}, 500));
    render(<StudyNotes topicSlug="python" />);
    expect((await screen.findByRole("alert")).textContent).toContain("carregar as notas");
    expect(screen.queryByText(/Nenhuma nota ainda/)).toBeNull();
    click("Tentar de novo");
    expect(await screen.findByText(/Nenhuma nota ainda/)).toBeTruthy();
  });
});

describe("criar, editar e excluir", () => {
  it("cria com o tipo escolhido e o texto sem alteração", async () => {
    await open("+ Nova nota");
    fireEvent.change(screen.getByLabelText("Tipo"), { target: { value: "example" } });
    write("  código\n");
    const created = note("a", { type: "example", content: "  código\n" });
    respond = () => {
      notes = [created];
      return json(created, 201);
    };
    click("Salvar nota");
    expect(await screen.findByRole("article")).toBeTruthy();
    expect(screen.queryByRole("form")).toBeNull();
    expect(writes()[0]).toMatchObject(["/api/notes", { method: "POST" }]);
    expect(lastBody()).toEqual({ topicSlug: "python", type: "example", content: "  código\n" });
  });

  it("numa sessão, lista só as notas dela e liga a nova nota aos dois", async () => {
    render(<StudyNotes topicSlug="python" studySessionId="s1" />);
    await screen.findByRole("button", { name: "+ Nova nota" });
    expect(fetchMock.mock.calls[0][0]).toBe("/api/notes?topicSlug=python&studySessionId=s1");
    click("+ Nova nota");
    write("texto");
    click("Salvar nota");
    await screen.findByRole("alert");
    expect(lastBody()).toMatchObject({ topicSlug: "python", studySessionId: "s1" });
  });

  it("edita tipo e conteúdo da nota existente", async () => {
    notes = [note("a")];
    await open(/^Editar Resumo/);
    expect(textarea().value).toBe("nota a");
    write("novo texto");
    respond = () => {
      notes = [note("a", { content: "novo texto" })];
      return json(notes[0]);
    };
    click("Salvar nota");
    expect(await screen.findByText("novo texto", { selector: "p" })).toBeTruthy();
    expect(writes()[0]).toMatchObject(["/api/notes/a", { method: "PUT" }]);
    expect(lastBody()).toEqual({ type: "summary", content: "novo texto" });
  });

  it("exclui só depois de confirmar", async () => {
    notes = [note("a")];
    await open(/^Excluir Resumo/);
    expect(writes()).toHaveLength(0);
    respond = () => {
      notes = [];
      return new Response(null, { status: 204 });
    };
    click("Confirmar exclusão");
    expect(await screen.findByText(/Nenhuma nota ainda/)).toBeTruthy();
    expect(writes()[0]).toMatchObject(["/api/notes/a", { method: "DELETE" }]);
  });

  it("falha ao excluir mantém a nota e avisa", async () => {
    notes = [note("a")];
    await open(/^Excluir Resumo/);
    click("Confirmar exclusão");
    expect((await screen.findByRole("alert")).textContent).toContain("excluir a nota");
    expect(screen.getByText("nota a")).toBeTruthy();
  });
});

describe("o texto não se perde", () => {
  it.each([
    ["HTTP 500", () => json({}, 500), "tente de novo"],
    ["HTTP 401", () => json({ error: "unauthenticated" }, 401), "sessão terminou"],
    ["texto longo", () => json({ error: "content_too_long" }, 400), "20.000"],
    ["resposta que não é JSON", () => new Response("<html>", { status: 502 }), "tente de novo"],
    ["rede fora", () => Promise.reject(new TypeError("rede")), "tente de novo"],
  ])("ao falhar com %s", async (_, response, message) => {
    await open("+ Nova nota");
    write("meu texto");
    respond = response;
    click("Salvar nota");
    expect((await screen.findByRole("alert")).textContent).toContain(message);
    expect(textarea().value).toBe("meu texto");
    expect(screen.getByRole<HTMLButtonElement>("button", { name: "Salvar nota" }).disabled).toBe(false);
  });

  it("nota vazia é recusada sem chamar a API", async () => {
    await open("+ Nova nota");
    write("  \n");
    click("Salvar nota");
    expect(screen.getByRole("alert").textContent).toContain("Escreva algo");
    expect(writes()).toHaveLength(0);
  });

  it("cancelar com texto pede confirmação", async () => {
    await open("+ Nova nota");
    write("meu texto");
    click("Cancelar");
    click("Continuar editando");
    expect(textarea().value).toBe("meu texto");
    click("Cancelar");
    click("Descartar");
    expect(screen.queryByRole("form")).toBeNull();
    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2));
  });

  it("cancelar sem mudanças fecha direto", async () => {
    notes = [note("a")];
    await open(/^Editar Resumo/);
    click("Cancelar");
    expect(screen.queryByRole("form")).toBeNull();
    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(2));
  });

  it("sair da página com texto não salvo pede confirmação do navegador", async () => {
    await open("+ Nova nota");
    const leave = () => window.dispatchEvent(new Event("beforeunload", { cancelable: true }));
    expect(leave()).toBe(true);
    write("meu texto");
    expect(leave()).toBe(false);
  });

  it("nota excluída em outra aba não fecha a edição", async () => {
    notes = [note("a"), note("b")];
    const { rerender } = render(<StudyNotes topicSlug="python" />);
    await screen.findAllByRole("article");
    fireEvent.click(screen.getAllByRole("button", { name: /^Editar/ })[0]);
    write("meu texto");
    // Recarrega a lista, como ao voltar para a página.
    notes = [note("c")];
    rerender(<StudyNotes topicSlug="python" studySessionId="s1" />);
    await screen.findByText("nota c");
    expect(textarea().value).toBe("meu texto");
  });
});
