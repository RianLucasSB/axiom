import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { fetchNextTopics, type NextTopic } from "./next-topics-api";
import { NextTopicsCard } from "./next-topics-card";

vi.mock("./next-topics-api");

const topic = (values: Partial<NextTopic>): NextTopic => ({
  trackKind: "TECHNICAL",
  trackTitle: "AI Foundations",
  slug: "neural-networks",
  title: "Redes neurais",
  inProgress: false,
  satisfiedPrerequisites: [],
  activities: [{ id: 1, title: "3Blue1Brown", estimatedDurationMinutes: 150 }],
  ...values,
});

afterEach(() => {
  cleanup();
  vi.resetAllMocks();
});

const why = async () => (await screen.findByText(/^Por que agora:/)).textContent;

it("mostra o Topic com link e as Activities com a duração", async () => {
  vi.mocked(fetchNextTopics).mockResolvedValue([topic({})]);
  render(<NextTopicsCard />);
  const link = await screen.findByRole("link", { name: "Redes neurais" });
  expect(link.getAttribute("href")).toBe("/topics/neural-networks");
  expect(screen.getByRole("listitem").textContent).toBe("3Blue1Brown (2 h 30 min)");
});

it.each([
  [{}, "É o primeiro Topic disponível das trilhas técnicas e não tem pré-requisitos."],
  [
    { satisfiedPrerequisites: ["Python"] },
    "É o primeiro Topic disponível das trilhas técnicas com o pré-requisito concluído: “Python”.",
  ],
  [
    { satisfiedPrerequisites: ["Python", "ML"], inProgress: true },
    "Você já começou este Topic. É o primeiro Topic disponível das trilhas técnicas com os pré-requisitos concluídos: “Python”, “ML”.",
  ],
  [
    { trackKind: "ENGLISH" as const },
    "É o primeiro Topic disponível do Inglês e não tem pré-requisitos.",
  ],
])("explica a sugestão (%#)", async (values, expected) => {
  vi.mocked(fetchNextTopics).mockResolvedValue([topic(values)]);
  render(<NextTopicsCard />);
  expect(await why()).toBe(`Por que agora: ${expected}`);
});

it("Topic sem Activities pendentes continua sugerido", async () => {
  vi.mocked(fetchNextTopics).mockResolvedValue([topic({ activities: [] })]);
  render(<NextTopicsCard />);
  expect(await screen.findByText(/não tem Activities pendentes/)).toBeTruthy();
  expect(screen.getByRole("link", { name: "Redes neurais" })).toBeTruthy();
});

it("sem sugestões mostra o estado vazio", async () => {
  vi.mocked(fetchNextTopics).mockResolvedValue([]);
  render(<NextTopicsCard />);
  expect(await screen.findByText(/Nada a sugerir/)).toBeTruthy();
});

it("falha ao carregar mostra erro e permite tentar de novo", async () => {
  vi.mocked(fetchNextTopics)
    .mockRejectedValueOnce(new Error("HTTP 500"))
    .mockResolvedValue([topic({})]);
  render(<NextTopicsCard />);
  expect((await screen.findByRole("alert")).textContent).toContain("próximas atividades");
  fireEvent.click(screen.getByRole("button", { name: "Tentar de novo" }));
  expect(await screen.findByRole("link", { name: "Redes neurais" })).toBeTruthy();
});
