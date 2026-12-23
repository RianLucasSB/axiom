import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { fetchCareerTracks, fetchGoals, saveGoal, type Goal } from "../goals/goals-api";
import { fetchCurriculumTree, type LearningTrack } from "../roadmap/curriculum-api";
import { Onboarding } from "./onboarding";

vi.mock("../goals/goals-api");
vi.mock("../roadmap/curriculum-api");

let stored: Goal[];

const existingGoal: Goal = {
  id: "g1",
  title: "Vaga de FDE",
  description: null,
  priority: "HIGH",
  targetDate: null,
  careerTrackId: "fde-ai-engineer",
};

function track(
  id: number,
  title: string,
  kind: LearningTrack["kind"],
  skills: string[],
): LearningTrack {
  return {
    id,
    slug: `track-${id}`,
    title,
    kind,
    skills: skills.map((slug, index) => ({
      id: id * 10 + index,
      slug,
      title: `Skill ${slug}`,
      description: `Descrição de ${slug}`,
      modules: [],
    })),
  };
}

beforeEach(() => {
  stored = [];
  vi.mocked(fetchGoals).mockImplementation(async () => stored);
  vi.mocked(fetchCareerTracks).mockResolvedValue([
    { id: "fde-ai-engineer", name: "FDE/AI Engineer" },
    { id: "software-engineer", name: "Software Engineer" },
  ]);
  // O Inglês vem no meio de propósito: a tela o separa das trilhas técnicas.
  vi.mocked(fetchCurriculumTree).mockResolvedValue([
    track(1, "AI Foundations", "TECHNICAL", ["python", "ml"]),
    track(2, "English Track", "ENGLISH", ["conversation"]),
    track(3, "Agentic AI", "TECHNICAL", ["agents"]),
    track(4, "Trilha vazia", "TECHNICAL", []),
  ]);
  vi.mocked(saveGoal).mockImplementation(async (values) => {
    stored = [{ ...values, id: "g1" }];
    return { kind: "ok", goal: stored[0] };
  });
});

afterEach(() => {
  cleanup();
  vi.resetAllMocks();
});

// getByRole ignora o que está em um passo oculto.
const click = (name: string) => fireEvent.click(screen.getByRole("button", { name }));
const heading = (name: string) => screen.queryByRole("heading", { level: 1, name });

it("não avança sem Goal; com um Goal criado, avança", async () => {
  render(<Onboarding />);
  click("Continuar");
  await screen.findByText("Você ainda não tem Goals");
  click("Continuar");
  expect(screen.getByRole("alert").textContent).toContain("ao menos um Goal");
  expect(heading("Seus Goals")).toBeTruthy();

  click("Criar primeiro Goal");
  expect(screen.getByLabelText<HTMLSelectElement>("Career Track").value).toBe("fde-ai-engineer");
  fireEvent.change(screen.getByLabelText("Título"), { target: { value: "Vaga de FDE" } });
  click("Criar Goal");
  await screen.findByRole("article");
  expect(screen.queryByRole("alert")).toBeNull();
  click("Continuar");
  expect(heading("Diagnostic")).toBeTruthy();

  click("Voltar");
  expect(screen.getByRole("article").textContent).toContain("Vaga de FDE");
  expect(saveGoal).toHaveBeenCalledOnce();
});

it("voltar ao passo anterior preserva o rascunho do formulário", async () => {
  render(<Onboarding />);
  click("Continuar");
  await screen.findByText("Você ainda não tem Goals");
  click("Criar primeiro Goal");
  fireEvent.change(screen.getByLabelText("Título"), { target: { value: "Rascunho" } });
  click("Voltar");
  expect(heading("Boas-vindas ao Axiom")).toBeTruthy();
  click("Continuar");
  expect(screen.getByLabelText<HTMLInputElement>("Título").value).toBe("Rascunho");
});

it("quem volta com um Goal já criado avança sem criar outro", async () => {
  stored = [existingGoal];
  render(<Onboarding />);
  click("Continuar");
  await screen.findByRole("article");
  click("Continuar");
  expect(heading("Diagnostic")).toBeTruthy();
  expect(saveGoal).not.toHaveBeenCalled();
});

it("falha ao carregar os Goals não deixa avançar, e permite tentar de novo", async () => {
  vi.mocked(fetchGoals).mockRejectedValueOnce(new Error("HTTP 500"));
  render(<Onboarding />);
  click("Continuar");
  expect((await screen.findByRole("alert")).textContent).toContain("carregar os Goals");
  expect(screen.getByRole<HTMLButtonElement>("button", { name: "Continuar" }).disabled).toBe(true);
  click("Tentar de novo");
  expect(await screen.findByText("Você ainda não tem Goals")).toBeTruthy();
});

async function openDiagnostic() {
  stored = [existingGoal];
  render(<Onboarding />);
  click("Continuar");
  await screen.findByRole("article");
  click("Continuar");
}

const group = (name: string) => screen.findByRole("group", { name });
const option = async (skill: string, name: string) =>
  within(await group(skill)).getByRole<HTMLInputElement>("radio", { name });
const answer = async (skill: string, name: string) => fireEvent.click(await option(skill, name));
const groups = () => screen.getAllByRole("group").map((item) => item.querySelector("legend")!.textContent);

it("pergunta uma vez por Skill, por trilha, com o Inglês à parte", async () => {
  await openDiagnostic();
  await group("Skill python");
  expect(groups()).toEqual(["Skill python", "Skill ml"]);
  expect(within(await group("Skill ml")).getAllByRole("radio")).toHaveLength(4);

  const technical = within(screen.getByRole("list", { name: "Currículo técnico" }));
  expect(technical.getAllByRole("button").map((item) => item.textContent)).toEqual([
    "AI Foundations 0/2",
    "Agentic AI 0/1",
  ]);
  click("Próxima trilha: Agentic AI");
  expect(groups()).toEqual(["Skill agents"]);
  expect(document.activeElement?.textContent).toBe("Agentic AI");
  fireEvent.click(
    within(screen.getByRole("list", { name: "Inglês" })).getByRole("button"),
  );
  expect(groups()).toEqual(["Skill conversation"]);
  expect(screen.queryByRole("button", { name: /Próxima trilha/ })).toBeNull();
});

it("as respostas sobrevivem a trocar de trilha e de passo", async () => {
  await openDiagnostic();
  await answer("Skill python", "Domino bem");
  await answer("Skill python", "Nunca vi");
  await answer("Skill ml", "Domino parcialmente");
  expect(screen.getByRole("progressbar", { name: "2 de 4 Skills respondidas" })).toBeTruthy();

  click("Agentic AI 0/1");
  click("Voltar");
  expect(heading("Seus Goals")).toBeTruthy();
  click("Continuar");
  click("AI Foundations 2/2");
  expect((await option("Skill python", "Nunca vi")).checked).toBe(true);
  expect((await option("Skill python", "Domino bem")).checked).toBe(false);
  expect((await option("Skill ml", "Domino parcialmente")).checked).toBe(true);
  expect(fetchCurriculumTree).toHaveBeenCalledOnce();
});

it("só avança com todas as Skills respondidas, e diz onde faltam", async () => {
  await openDiagnostic();
  await answer("Skill python", "Nunca vi");
  click("Continuar");
  expect(screen.getByRole("alert").textContent).toContain(
    "Faltam: AI Foundations (1), English Track (1), Agentic AI (1).",
  );
  expect(heading("Diagnostic")).toBeTruthy();

  await answer("Skill ml", "Nunca vi");
  click("Próxima trilha: Agentic AI");
  await answer("Skill agents", "Já vi, não domino");
  click("Próxima trilha: English Track");
  await answer("Skill conversation", "Domino bem");
  expect(screen.queryByRole("alert")).toBeNull();
  click("Continuar");
  expect(heading("Resumo")).toBeTruthy();

  click("Voltar");
  expect((await option("Skill conversation", "Domino bem")).checked).toBe(true);
});

it("falha ao carregar o currículo não deixa avançar, e permite tentar de novo", async () => {
  vi.mocked(fetchCurriculumTree).mockRejectedValueOnce(new Error("HTTP 500"));
  await openDiagnostic();
  expect((await screen.findByRole("alert")).textContent).toContain("carregar o currículo");
  const next = screen.getByRole<HTMLButtonElement>("button", { name: "Continuar" });
  expect(next.disabled).toBe(true);
  click("Tentar de novo");
  expect(await group("Skill python")).toBeTruthy();
  expect(next.disabled).toBe(false);
});

it("sem Skills no currículo, não há o que responder nem como avançar", async () => {
  vi.mocked(fetchCurriculumTree).mockResolvedValue([]);
  await openDiagnostic();
  expect(await screen.findByText("Nenhuma Skill no currículo")).toBeTruthy();
  expect(screen.getByRole<HTMLButtonElement>("button", { name: "Continuar" }).disabled).toBe(true);
});
