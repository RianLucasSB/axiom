import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Topic } from "./topic-api";
import { TopicDetail } from "./topic-detail";

const topic: Topic = {
  id: 1,
  slug: "neural-networks",
  title: "Redes neurais",
  difficulty: "INTERMEDIATE",
  estimatedHours: 6,
  learningTrack: { id: 1, slug: "ai", title: "AI Foundations" },
  skill: { id: 1, slug: "ml", title: "Fundamentos de ML" },
  module: { id: 1, slug: "nn", title: "Introdução" },
  learningObjectives: [{ id: 1, description: "Explicar backpropagation" }],
  learningResources: [
    {
      id: 1,
      type: "VIDEO",
      title: "3Blue1Brown",
      url: "https://example.com/video",
      priority: "PRIMARY",
      notes: "Gratuito",
    },
    { id: 2, type: "PRACTICE", title: "Projeto próprio", url: null, priority: "PRACTICE", notes: null },
  ],
  prerequisites: [
    { id: 2, slug: "python", title: "Python", status: "done" },
    { id: 3, slug: "ml-basics", title: "ML básico", status: "in_progress" },
  ],
  progress: { status: "not_started", startedAt: null, completedAt: null },
};

const fetchMock = vi.fn<typeof fetch>();
const json = (body: object, status = 200) => new Response(JSON.stringify(body), { status });
/** As notas têm requisição e testes próprios (components/study-notes). */
const serve = (body: Topic) =>
  fetchMock.mockImplementation(async (path) =>
    json(String(path).startsWith("/api/notes") ? [] : body),
  );

beforeEach(() => {
  document.cookie = "XSRF-TOKEN=token";
  vi.stubGlobal("fetch", fetchMock);
  serve(topic);
});

afterEach(() => {
  cleanup();
  fetchMock.mockReset();
  vi.unstubAllGlobals();
});

const button = (name: string) => screen.getByRole<HTMLButtonElement>("button", { name });
const region = (name: string) => within(screen.getByRole("region", { name }));

describe("leitura", () => {
  it("mostra Skill, objetivos e recursos com tipo e prioridade", async () => {
    render(<TopicDetail slug="neural-networks" />);
    expect(await screen.findByRole("heading", { level: 1, name: "Redes neurais" })).toBeTruthy();
    expect(screen.getByText("Fundamentos de ML")).toBeTruthy();
    expect(region("Objetivos de aprendizagem").getByText("Explicar backpropagation")).toBeTruthy();
    const [video, practice] = region("Recursos").getAllByRole("listitem");
    expect(within(video).getByRole("link").getAttribute("href")).toBe("https://example.com/video");
    expect(within(video).getByText("Principal")).toBeTruthy();
    expect(within(video).getByText("Vídeo")).toBeTruthy();
    expect(within(practice).queryByRole("link")).toBeNull();
  });

  it("separa pré-requisito concluído de pendente e leva a cada um", async () => {
    render(<TopicDetail slug="neural-networks" />);
    await screen.findByText("Redes neurais");
    const [done, pending] = region("Pré-requisitos").getAllByRole("listitem");
    expect(done.textContent).toBe("PythonConcluído");
    expect(pending.textContent).toContain("Pendente · Em andamento");
    expect(within(pending).getByRole("link").getAttribute("href")).toBe("/topics/ml-basics");
  });

  it("listas vazias avisam que estão vazias", async () => {
    serve({ ...topic, prerequisites: [], learningObjectives: [], learningResources: [] });
    render(<TopicDetail slug="neural-networks" />);
    expect(await screen.findByText("Este Topic não tem pré-requisitos.")).toBeTruthy();
    expect(screen.getByText("Este Topic ainda não tem objetivos.")).toBeTruthy();
    expect(screen.getByText("Este Topic ainda não tem recursos.")).toBeTruthy();
  });

  it("Topic inexistente mostra a página 404, não o erro genérico", async () => {
    fetchMock.mockResolvedValue(json({ error: "not_found" }, 404));
    render(<TopicDetail slug="nao-existe" />);
    expect(await screen.findByText("Topic não encontrado")).toBeTruthy();
    expect(screen.queryByRole("alert")).toBeNull();
  });

  it("slug fora do formato é 404 sem consultar a API", async () => {
    render(<TopicDetail slug="n%C3%A3o%2Fexiste" />);
    expect(await screen.findByText("Topic não encontrado")).toBeTruthy();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("falha ao carregar mostra erro, não 404, e permite tentar de novo", async () => {
    fetchMock.mockResolvedValueOnce(json({}, 500));
    render(<TopicDetail slug="neural-networks" />);
    expect((await screen.findByRole("alert")).textContent).toContain("carregar o Topic");
    expect(screen.queryByText("Topic não encontrado")).toBeNull();
    fireEvent.click(button("Tentar de novo"));
    expect(await screen.findByText("Redes neurais")).toBeTruthy();
  });
});

describe("progresso", () => {
  it("marca como iniciado, conclui e reabre com o que a API devolve", async () => {
    render(<TopicDetail slug="neural-networks" />);
    await screen.findByText("Redes neurais");
    const startedAt = "2026-12-20T15:00:00Z";
    const steps = [
      { click: "Marcar como iniciado", status: "in_progress", completedAt: null, label: "Em andamento" },
      { click: "Marcar como concluído", status: "done", completedAt: "2026-12-21T15:00:00Z", label: "Concluído" },
      { click: "Reabrir Topic", status: "in_progress", completedAt: null, label: "Em andamento" },
    ];
    for (const { click, status, completedAt, label } of steps) {
      fetchMock.mockResolvedValueOnce(json({ status, startedAt, completedAt }));
      fireEvent.click(button(click));
      await waitFor(() => expect(screen.getByRole("status").textContent).toContain(label));
      const [path, init] = fetchMock.mock.lastCall!;
      expect(path).toBe("/api/topics/neural-networks/progress");
      expect(init).toMatchObject({ method: "PUT", body: JSON.stringify({ status }) });
    }
    expect(screen.queryByRole("button", { name: "Marcar como iniciado" })).toBeNull();
  });

  it.each([
    [500, "Tente de novo"],
    [401, "sessão terminou"],
    [404, "não existe mais"],
  ])("HTTP %i ao salvar mantém o status e avisa", async (status, message) => {
    render(<TopicDetail slug="neural-networks" />);
    await screen.findByText("Redes neurais");
    fetchMock.mockResolvedValueOnce(json({}, status));
    fireEvent.click(button("Marcar como concluído"));
    expect((await screen.findByRole("alert")).textContent).toContain(message);
    expect(screen.getByRole("status").textContent).toBe("Não iniciado");
    expect(button("Marcar como concluído").disabled).toBe(false);
  });
});
