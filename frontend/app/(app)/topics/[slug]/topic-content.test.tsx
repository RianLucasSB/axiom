import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { urlError } from "./content-validation";
import type { LearningResource, Topic } from "./topic-api";
import { TopicDetail } from "./topic-detail";

vi.mock("next/navigation", () => ({ useRouter: () => ({ push: vi.fn() }) }));

const video: LearningResource = {
  id: 5,
  type: "VIDEO",
  title: "Série",
  url: "https://example.com/video",
  priority: "PRIMARY",
  notes: "Gratuito",
  status: "done",
};

const topic: Topic = {
  id: 1,
  slug: "nn",
  title: "Redes neurais",
  difficulty: "INTERMEDIATE",
  estimatedHours: 6,
  learningTrack: { id: 1, slug: "ai", title: "AI" },
  skill: { id: 1, slug: "ml", title: "ML" },
  module: { id: 1, slug: "nn", title: "Introdução" },
  learningObjectives: [{ id: 3, description: "Explicar backprop" }],
  learningResources: [video],
  prerequisites: [],
  progress: { status: "not_started", startedAt: null, completedAt: null },
};

const activity = {
  id: 7,
  type: "VIDEO",
  title: "Série",
  estimatedDurationMinutes: 60,
  priority: "HIGH",
  status: "NOT_STARTED",
};

const fetchMock = vi.fn<typeof fetch>();
const json = (body: object, status = 200) => new Response(JSON.stringify(body), { status });

/** O que o "backend" tem: a tela busca o Topic de novo depois de cada mudança. */
let stored: Topic;
let activities: object[];
/** Quando definida, é a resposta de toda escrita. */
let failure: { status: number; error: string } | null;

beforeEach(() => {
  stored = structuredClone(topic);
  activities = [activity];
  failure = null;
  document.cookie = "XSRF-TOKEN=token";
  vi.stubGlobal("fetch", fetchMock);
  fetchMock.mockImplementation(async (input, init) => {
    const path = String(input);
    if (!init?.method) {
      if (path.endsWith("/activities")) return json(activities);
      return json(path.startsWith("/api/topics/") ? stored : []);
    }
    if (failure) return json({ error: failure.error }, failure.status);
    const key = path.includes("objectives") ? "learningObjectives" : "learningResources";
    const items = stored[key] as { id: number }[];
    const id = Number(path.split("/")[3]);
    if (init.method === "DELETE") {
      Object.assign(stored, { [key]: items.filter((item) => item.id !== id) });
      if (key === "learningResources") activities = [];
      return new Response(null, { status: 204 });
    }
    const values = JSON.parse(String(init.body)) as object;
    if (init.method === "POST") {
      const extra = key === "learningResources" ? { status: "not_started" } : {};
      Object.assign(stored, { [key]: [...items, { id: 9, ...values, ...extra }] });
      return json({ id: 9, ...values }, 201);
    }
    Object.assign(stored, {
      [key]: items.map((item) => (item.id === id ? { ...item, ...values } : item)),
    });
    return json({ id, ...values });
  });
});

afterEach(() => {
  cleanup();
  vi.resetAllMocks();
  vi.unstubAllGlobals();
});

const button = (name: string) => screen.getByRole<HTMLButtonElement>("button", { name });
const field = (label: string) => screen.getByLabelText<HTMLInputElement>(label);
const type = (label: string, value: string) =>
  fireEvent.change(field(label), { target: { value } });
const writes = () => fetchMock.mock.calls.filter(([, init]) => init?.method);
const region = (name: string) => within(screen.getByRole("region", { name }));

async function open(name: string) {
  render(<TopicDetail slug="nn" />);
  fireEvent.click(await screen.findByRole("button", { name }));
}

const OBJECTIVE = "O que saber fazer ou explicar ao final";

describe("objetivos", () => {
  it("cria a partir da lista vazia", async () => {
    stored.learningObjectives = [];
    await open("Novo objetivo");
    type(OBJECTIVE, "  Implementar uma rede ");
    fireEvent.click(button("Criar objetivo"));

    expect(await screen.findByText("Implementar uma rede")).toBeTruthy();
    expect(screen.queryByRole("form")).toBeNull();
    expect(writes()[0]).toMatchObject([
      "/api/topics/nn/objectives",
      { method: "POST", body: JSON.stringify({ description: "Implementar uma rede" }) },
    ]);
  });

  it("vazio não é enviado", async () => {
    await open("Novo objetivo");
    type(OBJECTIVE, "  ");
    fireEvent.click(button("Criar objetivo"));
    expect(screen.getByRole("alert").textContent).toBe("Descreva o objetivo.");
    expect(writes()).toHaveLength(0);
  });

  it("edita a partir do texto atual, e uma falha mantém o rascunho", async () => {
    failure = { status: 500, error: "x" };
    await open("Editar objetivo Explicar backprop");
    expect(field(OBJECTIVE).value).toBe("Explicar backprop");
    type(OBJECTIVE, "Explicar SGD");
    fireEvent.click(button("Salvar"));
    expect((await screen.findByRole("alert")).textContent).toContain("Tente de novo");
    expect(field(OBJECTIVE).value).toBe("Explicar SGD");

    failure = null;
    fireEvent.click(button("Salvar"));
    expect(await screen.findByRole("button", { name: "Editar objetivo Explicar SGD" })).toBeTruthy();
    expect(writes().at(-1)?.[0]).toBe("/api/objectives/3");
  });

  it("só exclui depois de confirmar", async () => {
    await open("Excluir objetivo Explicar backprop");
    fireEvent.click(region("Objetivos de aprendizagem").getByRole("button", { name: "Cancelar" }));
    expect(writes()).toHaveLength(0);
    fireEvent.click(button("Excluir objetivo Explicar backprop"));
    fireEvent.click(button("Confirmar exclusão"));
    expect(await screen.findByText("Este Topic ainda não tem objetivos.")).toBeTruthy();
    expect(writes()).toMatchObject([["/api/objectives/3", { method: "DELETE" }]]);
  });
});

describe("recursos", () => {
  it("cria com URL, tipo e prioridade", async () => {
    stored.learningResources = [];
    await open("Novo recurso");
    type("Título", "Livro");
    type("URL (opcional)", " https://example.com/livro ");
    type("Tipo", "BOOK");
    type("Prioridade", "PRACTICE");
    fireEvent.click(button("Criar recurso"));

    const link = await screen.findByRole("link", { name: "Livro" });
    expect(link.getAttribute("href")).toBe("https://example.com/livro");
    expect(field("Status de Livro").value).toBe("not_started");
    expect(JSON.parse(String(writes()[0][1]?.body))).toEqual({
      type: "BOOK",
      title: "Livro",
      url: "https://example.com/livro",
      priority: "PRACTICE",
      notes: null,
    });
  });

  it("URL inválida não é enviada e o erro fica no campo", async () => {
    await open("Novo recurso");
    type("Título", "Livro");
    type("URL (opcional)", "javascript:alert(1)");
    fireEvent.click(button("Criar recurso"));
    const url = field("URL (opcional)");
    expect(url.getAttribute("aria-invalid")).toBe("true");
    expect(document.getElementById(url.getAttribute("aria-describedby")!)?.textContent).toContain(
      "http:// ou https://",
    );
    expect(document.activeElement).toBe(url);
    expect(writes()).toHaveLength(0);
  });

  it("URL recusada só pela API também aparece no campo", async () => {
    failure = { status: 400, error: "invalid_url" };
    await open("Editar recurso Série");
    fireEvent.click(button("Salvar"));
    await waitFor(() =>
      expect(field("URL (opcional)").getAttribute("aria-invalid")).toBe("true"),
    );
    expect(button("Salvar").disabled).toBe(false);
  });

  it("edita mantendo o status, e apagar a URL tira o link", async () => {
    await open("Editar recurso Série");
    expect(field("URL (opcional)").value).toBe("https://example.com/video");
    type("Título", "Série nova");
    type("URL (opcional)", "");
    fireEvent.click(button("Salvar"));
    await screen.findByRole("button", { name: "Editar recurso Série nova" });
    expect(screen.queryByRole("link", { name: "Série nova" })).toBeNull();
    expect(field("Status de Série nova").value).toBe("done");
    expect(writes()[0]).toMatchObject(["/api/resources/5", { method: "PUT" }]);
  });

  it("exclui depois de confirmar e busca as Activities de novo", async () => {
    await open("Excluir recurso Série");
    expect(await screen.findByRole("checkbox", { name: /Série/ })).toBeTruthy();
    // Um formulário aberto na Activity que sai junto não pode travar a lista dela.
    fireEvent.click(button("Editar Série"));
    fireEvent.click(button("Confirmar exclusão"));
    expect(await screen.findByText("Este Topic ainda não tem recursos.")).toBeTruthy();
    expect(await screen.findByText("Este Topic ainda não tem Activities.")).toBeTruthy();
    expect(button("Nova Activity").disabled).toBe(false);
  });

  it("falha ao excluir mantém o recurso, com aviso", async () => {
    failure = { status: 409, error: "in_use" };
    await open("Excluir recurso Série");
    fireEvent.click(button("Confirmar exclusão"));
    expect((await screen.findByRole("alert")).textContent).toContain("dependem deste item");
    expect(screen.getByRole("link", { name: "Série" })).toBeTruthy();
  });
});

describe("urlError", () => {
  it.each(["", "https://example.com", "http://localhost:3000/a?b=c#d", "https://medium.com/@x/y"])(
    "aceita %j",
    (url) => expect(urlError(url)).toBeUndefined(),
  );

  it.each([
    "example.com",
    "ftp://example.com",
    "javascript:alert(1)",
    "https:example.com",
    "https:///a",
    "https://a b.com",
    "https://example.com/a b",
    "https://known.com@example.com",
    "https://example.com:99999",
  ])("recusa %j", (url) => expect(urlError(url)).toBeDefined());
});
