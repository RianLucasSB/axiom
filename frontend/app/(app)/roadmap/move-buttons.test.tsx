import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { send } from "../../api";
import { fetchCurriculumTree, type LearningTrack } from "./curriculum-api";
import { Roadmap } from "./roadmap";

vi.mock("./curriculum-api");
vi.mock("../../api");

function tree(modules: string[], topics: string[]): LearningTrack[] {
  return [
    {
      id: 1,
      slug: "ai",
      title: "AI Foundations",
      kind: "TECHNICAL",
      skills: [
        {
          id: 1,
          slug: "ml",
          title: "ML",
          description: null,
          modules: modules.map((title) => ({
            id: title.charCodeAt(0),
            slug: title.toLowerCase(),
            title,
            topics: (title === "A" ? topics : []).map((topic) => ({
              id: Number(topic.slice(1)),
              slug: topic.toLowerCase(),
              title: topic,
              difficulty: "FOUNDATIONAL",
              estimatedHours: 1,
              status: "not_started",
              prerequisites: [],
            })),
          })),
        },
      ],
    },
  ];
}

const serverTree = (modules: string[], topics: string[]) =>
  vi.mocked(fetchCurriculumTree).mockResolvedValue(tree(modules, topics));

const ok = () => new Response("{}", { status: 200 });

beforeEach(() => {
  serverTree(["A", "B"], ["T1", "T2", "T3"]);
  vi.mocked(send).mockImplementation(async () => ok());
});

afterEach(() => {
  cleanup();
  vi.resetAllMocks();
});

// As Skills começam fechadas, então o conteúdo delas é consultado com `hidden`.
const button = (name: string) => screen.findByRole("button", { name, hidden: true });
const topics = () => screen.getAllByRole("link", { hidden: true }).map((link) => link.textContent);
const modules = () =>
  screen.getAllByRole("heading", { level: 5, hidden: true }).map((title) => title.textContent);

describe("mover", () => {
  it("Topic: grava, mostra a ordem nova, anuncia a posição e mantém o foco no item", async () => {
    render(<Roadmap />);
    const up = await button("Mover Topic T2 para cima");
    up.focus();
    serverTree(["A", "B"], ["T2", "T1", "T3"]);
    fireEvent.click(up);

    await waitFor(() => expect(topics()).toEqual(["T2", "T1", "T3"]));
    expect(send).toHaveBeenCalledWith("POST", "/api/topics/t2/move", { direction: "UP" });
    expect(await screen.findByText("T2: posição 1 de 3")).toBeTruthy();
    // O botão chegou à ponta: não age mais, mas continua com o foco.
    expect(document.activeElement).toBe(up);
    expect(up.getAttribute("aria-disabled")).toBe("true");
    fireEvent.click(up);
    expect(send).toHaveBeenCalledTimes(1);
  });

  it("Module: grava e muda de lugar sem fechar nem reabrir nós", async () => {
    render(<Roadmap />);
    const down = await button("Mover Module A para baixo");
    const skill = screen.getByText("ML").closest("details")!;
    const moduleB = screen.getByText("B").closest("details")!;
    skill.open = true;
    moduleB.open = false;
    serverTree(["B", "A"], ["T1", "T2", "T3"]);
    fireEvent.click(down);

    await waitFor(() => expect(modules()).toEqual(["B", "A"]));
    expect(send).toHaveBeenCalledWith("POST", "/api/modules/a/move", { direction: "DOWN" });
    expect(screen.getByText("ML").closest("details")).toBe(skill);
    expect(skill.open).toBe(true);
    expect(screen.getByText("B").closest("details")).toBe(moduleB);
    expect(moduleB.open).toBe(false);
  });

  it("cliques rápidos chegam ao servidor um de cada vez, na ordem dada", async () => {
    render(<Roadmap />);
    const down = await button("Mover Topic T1 para baixo");
    const up = await button("Mover Topic T3 para cima");
    const answers: (() => void)[] = [];
    vi.mocked(send).mockImplementation(
      () => new Promise((resolve) => answers.push(() => resolve(ok()))),
    );
    fireEvent.click(down);
    fireEvent.click(down);
    fireEvent.click(up);
    for (let sent = 1; sent <= 3; sent++) {
      await waitFor(() => expect(answers).toHaveLength(sent));
      answers[sent - 1]();
    }
    expect(vi.mocked(send).mock.calls.map(([, path]) => path)).toEqual([
      "/api/topics/t1/move",
      "/api/topics/t1/move",
      "/api/topics/t3/move",
    ]);
    await waitFor(() => expect(fetchCurriculumTree).toHaveBeenCalledTimes(4));
  });

  it("nas pontas, só a direção possível funciona", async () => {
    render(<Roadmap />);
    const disabled = async (name: string) => (await button(name)).getAttribute("aria-disabled");
    expect(await disabled("Mover Topic T1 para cima")).toBe("true");
    expect(await disabled("Mover Topic T1 para baixo")).toBe("false");
    expect(await disabled("Mover Module B para baixo")).toBe("true");
    fireEvent.click(await button("Mover Topic T3 para baixo"));
    expect(send).not.toHaveBeenCalled();
  });
});

describe("falhas", () => {
  it.each([
    [401, "sessão terminou"],
    [404, "não existe mais"],
    [500, "Tente de novo"],
  ])("erro %i avisa e mantém a ordem", async (status, message) => {
    render(<Roadmap />);
    vi.mocked(send).mockResolvedValueOnce(new Response("{}", { status }));
    fireEvent.click(await button("Mover Topic T2 para cima"));
    expect((await screen.findByRole("alert", { hidden: true })).textContent).toContain(message);
    expect(topics()).toEqual(["T1", "T2", "T3"]);
  });

  it("uma falha não impede o próximo pedido, e o aviso some quando ele dá certo", async () => {
    render(<Roadmap />);
    vi.mocked(send).mockRejectedValueOnce(new Error("rede"));
    const up = await button("Mover Topic T2 para cima");
    fireEvent.click(up);
    await screen.findByRole("alert", { hidden: true });
    fireEvent.click(up);
    await waitFor(() => expect(screen.queryByRole("alert", { hidden: true })).toBeNull());
    expect(send).toHaveBeenCalledTimes(2);
  });

  it("se a árvore não puder ser atualizada, avisa que a ordem foi salva e não move de novo", async () => {
    render(<Roadmap />);
    const up = await button("Mover Topic T2 para cima");
    vi.mocked(fetchCurriculumTree).mockRejectedValueOnce(new Error("HTTP 500"));
    fireEvent.click(up);
    expect((await screen.findByRole("alert", { hidden: true })).textContent).toContain(
      "A ordem foi salva",
    );
    serverTree(["A", "B"], ["T2", "T1", "T3"]);
    fireEvent.click(await button("Atualizar árvore"));
    await waitFor(() => expect(topics()).toEqual(["T2", "T1", "T3"]));
    expect(send).toHaveBeenCalledTimes(1);
  });
});
