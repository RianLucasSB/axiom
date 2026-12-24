import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { SkillNode } from "../../app/(app)/roadmap/skill-node";
import { TopicHeader } from "../../app/(app)/topics/[slug]/topic-header";
import { MasteryBadge, MasteryProvider, type MasteryState } from ".";

const fetchMock = vi.fn<typeof fetch>();

function respondWith(masteries: { skill: string; state: MasteryState }[]) {
  fetchMock.mockImplementation(async () => new Response(JSON.stringify(masteries)));
}

beforeEach(() => {
  vi.stubGlobal("fetch", fetchMock);
});

afterEach(() => {
  cleanup();
  fetchMock.mockReset();
  vi.unstubAllGlobals();
});

const skill = (slug: string) => ({ id: 1, slug, title: `Skill ${slug}`, description: "", modules: [] });
const ref = { id: 1, slug: "x", title: "X" };

function renderSkills(...slugs: string[]) {
  render(
    <MasteryProvider>
      {slugs.map((slug) => (
        <SkillNode key={slug} skill={skill(slug)} />
      ))}
    </MasteryProvider>,
  );
}

const summary = (slug: string) => screen.getByText(`Skill ${slug}`).closest("summary")!;

describe("badge", () => {
  it("cada estado tem texto e ícone próprios", () => {
    const states: MasteryState[] = ["not_started", "learning", "needs_reinforcement", "mastered"];
    const badges = states.map((state) => {
      const { container } = render(<MasteryBadge state={state} />);
      return container.textContent!.split(" Mastery: ");
    });
    expect(badges.map(([, label]) => label)).toEqual([
      "Not Started",
      "Learning",
      "Needs Reinforcement",
      "Mastered",
    ]);
    expect(new Set(badges.map(([icon]) => icon)).size).toBe(4);
  });
});

describe("no Roadmap", () => {
  it("cada Skill mostra o próprio estado, com uma só requisição e sem controle para editá-lo", async () => {
    respondWith([
      { skill: "a", state: "not_started" },
      { skill: "b", state: "needs_reinforcement" },
    ]);
    renderSkills("b", "a");
    await screen.findByText(/Not Started/);
    expect(summary("a").textContent).toContain("Mastery: Not Started");
    expect(summary("b").textContent).toContain("Mastery: Needs Reinforcement");
    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(summary("a").querySelector("button, input, select, a, [contenteditable]")).toBeNull();
  });

  it("falha ao carregar o Mastery não derruba a Skill nem vira Not Started", async () => {
    fetchMock.mockImplementation(async () => new Response("{}", { status: 500 }));
    renderSkills("a");
    expect(await screen.findByText("Mastery indisponível")).toBeTruthy();
    expect(screen.getByText("Skill a")).toBeTruthy();
    expect(screen.queryByText(/Not Started/)).toBeNull();
  });

  it("Skill ausente da resposta também fica indisponível", async () => {
    respondWith([]);
    renderSkills("a");
    expect(await screen.findByText("Mastery indisponível")).toBeTruthy();
  });

  it("enquanto carrega, a Skill aparece sem badge", () => {
    fetchMock.mockReturnValue(new Promise(() => {}));
    renderSkills("a");
    expect(summary("a").textContent!.trim()).toBe("Skill a");
  });
});

describe("no Topic Detail", () => {
  it("o cabeçalho mostra o Mastery da Skill, mesmo com o Topic concluído", async () => {
    respondWith([{ skill: "a", state: "learning" }]);
    render(
      <MasteryProvider>
        <TopicHeader
          onEdited={() => {}}
          topic={{
            ...ref,
            difficulty: "FOUNDATIONAL",
            estimatedHours: 1,
            learningTrack: ref,
            skill: skill("a"),
            module: ref,
            learningObjectives: [],
            learningResources: [],
            prerequisites: [],
            progress: { status: "done", startedAt: null, completedAt: null },
          }}
        />
      </MasteryProvider>,
    );
    const badge = await screen.findByText(/Mastery: Learning/);
    expect(badge.closest("dd")!.textContent).toContain("Skill a");
  });
});
