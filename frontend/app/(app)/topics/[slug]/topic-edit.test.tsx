import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Topic } from "./topic-api";
import { TopicDetail } from "./topic-detail";

vi.mock("next/navigation", () => ({ useRouter: () => ({ push: vi.fn() }) }));

const ref = { id: 1, slug: "x" };
const fetchMock = vi.fn<typeof fetch>();
const json = (body: object, status = 200) => new Response(JSON.stringify(body), { status });

/** O que o "backend" tem: a tela busca o Topic de novo depois de gravar. */
let stored: Topic;
/** Quando definida, é a resposta do PUT. */
let failure: [string, number] | null;

beforeEach(() => {
  failure = null;
  stored = {
    ...ref,
    slug: "neural-networks",
    title: "Redes neurais",
    difficulty: "INTERMEDIATE",
    estimatedHours: 6,
    learningTrack: { ...ref, title: "AI Foundations" },
    skill: { ...ref, title: "Fundamentos de ML" },
    module: { ...ref, title: "Introdução" },
    learningObjectives: [{ id: 1, description: "Explicar backpropagation" }],
    learningResources: [],
    prerequisites: [{ id: 2, slug: "python", title: "Python", status: "done" }],
    progress: { status: "done", startedAt: null, completedAt: null },
  };
  document.cookie = "XSRF-TOKEN=token";
  vi.stubGlobal("fetch", fetchMock);
  fetchMock.mockImplementation(async (path, init) => {
    if (init?.method === "PUT") {
      if (failure) return json({ error: failure[0] }, failure[1]);
      const values = JSON.parse(String(init.body)) as Partial<Topic>;
      stored = { ...stored, ...values };
      return json({ slug: stored.slug, moduleSlug: "x", sortOrder: 1, ...values });
    }
    return json(path === "/api/topics/neural-networks" ? stored : []);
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
const heading = () => screen.getByRole("heading", { level: 1 }).textContent;

async function edit() {
  render(<TopicDetail slug="neural-networks" />);
  fireEvent.click(await screen.findByRole("button", { name: "Editar Topic" }));
}

describe("editar o Topic", () => {
  it("parte dos valores atuais, grava só os campos básicos e mostra o que foi salvo", async () => {
    await edit();
    expect(field("Título").value).toBe("Redes neurais");
    expect(field("Dificuldade").value).toBe("INTERMEDIATE");
    expect(field("Duração estimada (horas)").value).toBe("6");
    type("Título", "  Redes neurais na prática ");
    type("Dificuldade", "ADVANCED");
    type("Duração estimada (horas)", "10");
    fireEvent.click(button("Salvar"));

    await waitFor(() => expect(heading()).toBe("Redes neurais na prática"));
    expect(screen.queryByRole("form")).toBeNull();
    expect(screen.getByText("Avançado")).toBeTruthy();
    expect(screen.getByText("10 h")).toBeTruthy();
    expect(document.activeElement).toBe(button("Editar Topic"));
    expect(screen.getByText("Explicar backpropagation")).toBeTruthy();
    expect(screen.getByRole("link", { name: "Python" })).toBeTruthy();
    expect(button("Reabrir Topic")).toBeTruthy();

    expect(writes()).toHaveLength(1);
    const [path, init] = writes()[0];
    expect(path).toBe("/api/topics/neural-networks");
    expect(JSON.parse(String(init?.body))).toEqual({
      title: "Redes neurais na prática",
      difficulty: "ADVANCED",
      estimatedHours: 10,
    });
  });

  it("cancelar descarta o rascunho sem gravar", async () => {
    await edit();
    type("Título", "Rascunho");
    type("Dificuldade", "ADVANCED");
    type("Duração estimada (horas)", "99");
    fireEvent.click(button("Cancelar"));
    expect(heading()).toBe("Redes neurais");
    expect(screen.getByText("Intermediário")).toBeTruthy();
    expect(screen.getByText("6 h")).toBeTruthy();
    fireEvent.click(button("Editar Topic"));
    expect(field("Título").value).toBe("Redes neurais");
    expect(field("Dificuldade").value).toBe("INTERMEDIATE");
    expect(field("Duração estimada (horas)").value).toBe("6");
    expect(writes()).toHaveLength(0);
  });

  it.each(["", "0", "-5", "1.5", "1001"])("%j horas não são enviadas", async (hours) => {
    await edit();
    type("Duração estimada (horas)", hours);
    fireEvent.click(button("Salvar"));
    const input = field("Duração estimada (horas)");
    const message = document.getElementById(input.getAttribute("aria-describedby")!);
    expect(message?.textContent).toBe("Informe um número inteiro de 1 a 1000.");
    expect(document.activeElement).toBe(input);
    expect(writes()).toHaveLength(0);
  });

  it("título só com espaços não é enviado", async () => {
    await edit();
    type("Título", "   ");
    fireEvent.click(button("Salvar"));
    expect(screen.getByText("Informe um título.")).toBeTruthy();
    expect(writes()).toHaveLength(0);
  });

  it.each([
    ["invalid_request", 400, "Algum campo é inválido"],
    ["not_found", 404, "não existe mais"],
    ["unauthenticated", 401, "Sua sessão terminou"],
    ["internal", 500, "Não foi possível salvar"],
  ])("recusa da API (%s) avisa e mantém o rascunho", async (error, status, message) => {
    failure = [error, status];
    await edit();
    type("Título", "Outro título");
    fireEvent.click(button("Salvar"));
    expect((await screen.findByRole("alert")).textContent).toContain(message);
    expect(field("Título").value).toBe("Outro título");
    expect(button("Salvar").disabled).toBe(false);
    expect(heading()).toBe("Redes neurais");
  });
});
