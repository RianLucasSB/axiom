import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { fetchCurriculumTree, type LearningTrack } from "./curriculum-api";
import { Roadmap } from "./roadmap";

vi.mock("./curriculum-api");

function track(id: number, title: string, kind: LearningTrack["kind"]): LearningTrack {
  return {
    id,
    slug: `track-${id}`,
    title,
    kind,
    skills: [
      {
        id,
        slug: `skill-${id}`,
        title: `Skill de ${title}`,
        description: `Descrição de ${title}`,
        modules: [
          {
            id,
            slug: `module-${id}`,
            title: `Module de ${title}`,
            topics: [
              {
                id,
                slug: `topic-${id}`,
                title: `Topic de ${title}`,
                difficulty: "FOUNDATIONAL",
                estimatedHours: 6,
              },
            ],
          },
        ],
      },
    ],
  };
}

beforeEach(() => {
  vi.mocked(fetchCurriculumTree).mockResolvedValue([
    track(1, "AI Foundations", "TECHNICAL"),
    track(2, "English Track", "ENGLISH"),
    track(3, "Agentic AI", "TECHNICAL"),
  ]);
});

afterEach(() => {
  cleanup();
  vi.resetAllMocks();
});

const titles = (region: HTMLElement) =>
  within(region)
    .getAllByRole("heading", { level: 3 })
    .map((heading) => heading.textContent);

describe("árvore", () => {
  it("mostra todas as trilhas em ordem, com o Inglês separado das técnicas", async () => {
    render(<Roadmap />);
    const technical = await screen.findByRole("region", { name: "Currículo técnico" });
    expect(titles(technical)).toEqual(["AI Foundations", "Agentic AI"]);
    expect(titles(screen.getByRole("region", { name: "Inglês" }))).toEqual(["English Track"]);
  });

  it("sem trilha de Inglês, não mostra o grupo vazio", async () => {
    vi.mocked(fetchCurriculumTree).mockResolvedValue([track(1, "AI Foundations", "TECHNICAL")]);
    render(<Roadmap />);
    await screen.findByText("AI Foundations");
    expect(screen.queryByRole("region", { name: "Inglês" })).toBeNull();
  });

  it("trilhas e Modules começam abertos, e Skills fechadas", async () => {
    render(<Roadmap />);
    const isOpen = async (title: string) =>
      (await screen.findByText(title)).closest("details")?.open;
    expect(await isOpen("AI Foundations")).toBe(true);
    expect(await isOpen("Skill de AI Foundations")).toBe(false);
    expect(await isOpen("Module de AI Foundations")).toBe(true);
  });

  it("o Topic leva ao detalhe pelo slug", async () => {
    render(<Roadmap />);
    const topic = await screen.findByText("Topic de Agentic AI");
    expect(topic.closest("a")?.getAttribute("href")).toBe("/topics/topic-3");
  });

  it("níveis sem filhos avisam que estão vazios", async () => {
    const empty = { ...track(1, "AI Foundations", "TECHNICAL"), skills: [] };
    vi.mocked(fetchCurriculumTree).mockResolvedValue([empty]);
    render(<Roadmap />);
    expect(await screen.findByText("Nenhuma Skill nesta trilha.")).toBeTruthy();
  });
});

describe("sem árvore", () => {
  it("currículo não importado mostra o estado vazio", async () => {
    vi.mocked(fetchCurriculumTree).mockResolvedValue([]);
    render(<Roadmap />);
    expect(await screen.findByText("Nenhum currículo importado")).toBeTruthy();
    expect(screen.queryByRole("alert")).toBeNull();
  });

  it("falha ao carregar mostra erro, não o estado vazio, e permite tentar de novo", async () => {
    vi.mocked(fetchCurriculumTree).mockRejectedValueOnce(new Error("HTTP 500"));
    render(<Roadmap />);
    expect((await screen.findByRole("alert")).textContent).toContain("carregar o currículo");
    expect(screen.queryByText("Nenhum currículo importado")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Tentar de novo" }));
    expect(await screen.findByText("AI Foundations")).toBeTruthy();
  });
});
