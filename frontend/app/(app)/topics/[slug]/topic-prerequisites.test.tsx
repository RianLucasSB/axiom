import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Prerequisite, Topic } from "./topic-api";
import { TopicDetail } from "./topic-detail";

vi.mock("next/navigation", () => ({ useRouter: () => ({ push: vi.fn() }) }));

const python: Prerequisite = { id: 2, slug: "python", title: "Python", status: "done" };
const math: Prerequisite = { id: 3, slug: "math", title: "Matemática", status: "not_started" };

let stored: Topic;
/** Resposta da próxima gravação, quando não é a normal. */
let failure: [body: object, status: number] | null;
let treeFails: boolean;

const fetchMock = vi.fn<typeof fetch>();
const json = (body: object, status = 200) => new Response(JSON.stringify(body), { status });
const treeTopic = (topic: { id: number; slug: string; title: string }) => ({
  ...topic,
  difficulty: "FOUNDATIONAL",
  estimatedHours: 1,
  status: "not_started",
  prerequisites: [],
});

beforeEach(() => {
  failure = null;
  treeFails = false;
  stored = {
    id: 1,
    slug: "neural-networks",
    title: "Redes neurais",
    difficulty: "INTERMEDIATE",
    estimatedHours: 6,
    learningTrack: { id: 1, slug: "ai", title: "AI Foundations" },
    skill: { id: 1, slug: "ml", title: "Fundamentos de ML" },
    module: { id: 1, slug: "nn", title: "Introdução" },
    learningObjectives: [],
    learningResources: [],
    prerequisites: [python],
    progress: { status: "not_started", startedAt: null, completedAt: null },
  };
  document.cookie = "XSRF-TOKEN=token";
  vi.stubGlobal("fetch", fetchMock);
  fetchMock.mockImplementation(async (path, init) => {
    if (init?.method === "PUT") {
      if (failure) return json(...failure);
      stored = { ...stored, prerequisites: [python, math] };
      return json({ prerequisites: stored.prerequisites });
    }
    if (init?.method === "DELETE") {
      if (failure) return json(...failure);
      stored = { ...stored, prerequisites: [] };
      return new Response(null, { status: 204 });
    }
    if (path === "/api/topics/neural-networks") return json(stored);
    if (path === "/api/curriculum/tree") {
      if (treeFails) return json({}, 500);
      const topics = [stored, python, math].map(treeTopic);
      const modules = [{ id: 1, slug: "nn", title: "Introdução", topics }];
      const skills = [{ id: 1, slug: "ml", title: "Fundamentos de ML", description: null, modules }];
      return json({
        tracks: [{ id: 1, slug: "ai", title: "AI Foundations", kind: "TECHNICAL", skills }],
      });
    }
    return json([]);
  });
});

afterEach(() => {
  cleanup();
  vi.resetAllMocks();
  vi.unstubAllGlobals();
});

const section = () => within(screen.getByRole("region", { name: "Pré-requisitos" }));
const button = (name: string) => section().getByRole<HTMLButtonElement>("button", { name });
const writes = () => fetchMock.mock.calls.filter(([, init]) => init?.method);

async function openForm() {
  render(<TopicDetail slug="neural-networks" />);
  fireEvent.click(await screen.findByRole("button", { name: "Adicionar pré-requisito" }));
}

async function choose(slug: string) {
  const select = await section().findByRole<HTMLSelectElement>("combobox");
  fireEvent.change(select, { target: { value: slug } });
  fireEvent.click(button("Adicionar"));
}

describe("adicionar pré-requisito", () => {
  it("oferece os Topics do currículo, menos o próprio e os já declarados", async () => {
    await openForm();
    const select = await section().findByRole("combobox");
    expect(within(select).getAllByRole("option").map((option) => option.textContent)).toEqual([
      "Escolha um Topic",
      "Matemática",
    ]);
    expect(within(select).getByRole("group", { name: "AI Foundations › Fundamentos de ML" })).toBeTruthy();
  });

  it("grava o escolhido e o mostra como pendente", async () => {
    await openForm();
    await choose("math");
    expect(await section().findByRole("link", { name: "Matemática" })).toBeTruthy();
    expect(section().getByText(/Pendente · Não iniciado/)).toBeTruthy();
    expect(section().queryByRole("form")).toBeNull();
    expect(document.activeElement).toBe(button("Adicionar pré-requisito"));
    expect(writes().map(([path, init]) => [init?.method, path])).toEqual([
      ["PUT", "/api/topics/neural-networks/prerequisites/math"],
    ]);
  });

  it("explica o ciclo com o caminho e deixa escolher outro", async () => {
    failure = [
      {
        error: "prerequisite_cycle",
        message: "x",
        cycle: [
          { slug: "neural-networks", title: "Redes neurais" },
          { slug: "math", title: "Matemática" },
          { slug: "python", title: "Python" },
          { slug: "neural-networks", title: "Redes neurais" },
        ],
      },
      409,
    ];
    await openForm();
    await choose("math");
    const alert = await section().findByRole("alert");
    expect(alert.textContent).toContain("formariam um ciclo");
    expect(alert.textContent).toContain(
      "Redes neurais depende de Matemática, que depende de Python, que depende de Redes neurais.",
    );
    expect(within(alert).getByRole("link", { name: "Matemática" }).getAttribute("href")).toBe(
      "/topics/math",
    );
    expect(button("Adicionar").disabled).toBe(false);
    fireEvent.change(section().getByRole("combobox"), { target: { value: "math" } });
    expect(section().queryByRole("alert")).toBeNull();
  });

  it.each([
    ["prerequisite_not_found", 404, "Escolha outro"],
    ["not_found", 404, "Este Topic não existe mais"],
    ["unauthenticated", 401, "Sua sessão terminou"],
    ["internal", 500, "Tente de novo"],
  ])("recusa da API (%s) avisa e mantém o formulário", async (error, status, message) => {
    failure = [{ error }, status];
    await openForm();
    await choose("math");
    expect((await section().findByRole("alert")).textContent).toContain(message);
    expect(button("Adicionar").disabled).toBe(false);
  });

  it("falha ao carregar os Topics permite tentar de novo", async () => {
    treeFails = true;
    await openForm();
    expect((await section().findByRole("alert")).textContent).toContain("carregar os Topics");
    treeFails = false;
    fireEvent.click(button("Tentar de novo"));
    expect(await section().findByRole("combobox")).toBeTruthy();
  });

  it("cancelar fecha sem gravar", async () => {
    await openForm();
    await section().findByRole("combobox");
    fireEvent.click(button("Cancelar"));
    expect(section().queryByRole("combobox")).toBeNull();
    expect(writes()).toHaveLength(0);
  });
});

describe("remover pré-requisito", () => {
  const remove = async () => {
    render(<TopicDetail slug="neural-networks" />);
    fireEvent.click(await screen.findByRole("button", { name: "Remover pré-requisito Python" }));
  };

  it("tira da lista o que foi removido", async () => {
    await remove();
    expect(await section().findByText("Este Topic não tem pré-requisitos.")).toBeTruthy();
    expect(writes().map(([path, init]) => [init?.method, path])).toEqual([
      ["DELETE", "/api/topics/neural-networks/prerequisites/python"],
    ]);
    expect(document.activeElement?.textContent).toBe("Pré-requisitos");
  });

  it("o que já tinha sido removido também sai da lista", async () => {
    failure = [{ error: "not_found" }, 404];
    await remove();
    stored = { ...stored, prerequisites: [] };
    expect(await section().findByText("Este Topic não tem pré-requisitos.")).toBeTruthy();
    expect(section().queryByRole("alert")).toBeNull();
  });

  it("falha avisa e mantém o pré-requisito", async () => {
    failure = [{ error: "internal" }, 500];
    await remove();
    expect((await section().findByRole("alert")).textContent).toContain("Tente de novo");
    expect(section().getByRole("link", { name: "Python" })).toBeTruthy();
    expect(button("Remover pré-requisito Python").disabled).toBe(false);
  });
});
