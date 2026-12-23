import { act, cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import type { MasteryState } from "@/components/mastery";
import { fetchCareerTracks, fetchGoals, saveGoal, type Goal } from "../goals/goals-api";
import {
  fetchCurriculumTree,
  type LearningTrack,
  type Prerequisite,
  type Topic,
  type TopicStatus,
} from "../roadmap/curriculum-api";
import { Onboarding } from "./onboarding";
import { confirmDiagnostic, previewMastery } from "./onboarding-api";

vi.mock("../goals/goals-api");
vi.mock("../roadmap/curriculum-api");
vi.mock("./onboarding-api");

const router = { replace: vi.fn() };
vi.mock("next/navigation", () => ({ useRouter: () => router }));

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
  vi.mocked(previewMastery).mockResolvedValue(new Map());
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

/** Responde "Nunca vi" a tudo e chega ao resumo. */
async function openSummary() {
  await openDiagnostic();
  await answer("Skill python", "Nunca vi");
  await answer("Skill ml", "Nunca vi");
  click("Próxima trilha: Agentic AI");
  await answer("Skill agents", "Nunca vi");
  click("Próxima trilha: English Track");
  await answer("Skill conversation", "Nunca vi");
  click("Continuar");
}

const row = (skill: string) => screen.getByLabelText(skill).closest("li")!;
const choose = (skill: string, value: string) =>
  fireEvent.change(screen.getByLabelText(skill), { target: { value } });

/** A tela só exibe o que o backend responde; estes estados não seguem a regra de propósito. */
const allMastered = new Map<string, MasteryState>(
  ["python", "ml", "agents", "conversation"].map((slug) => [slug, "mastered"]),
);

it("o resumo mostra o estado que o backend calculou, com o Inglês à parte", async () => {
  vi.mocked(previewMastery).mockResolvedValue(allMastered);
  await openSummary();
  expect(await screen.findAllByText("Mastery: Mastered")).toHaveLength(4);
  expect(previewMastery).toHaveBeenCalledExactlyOnceWith({
    python: "never_seen",
    ml: "never_seen",
    agents: "never_seen",
    conversation: "never_seen",
  });
  expect(
    screen.getAllByRole("heading", { level: 2 }).map((item) => item.textContent),
  ).toEqual(["Currículo técnico", "Inglês"]);
  expect(screen.queryByText("Trilha vazia")).toBeNull();
});

it("trocar uma resposta no resumo recalcula o estado e vale também no questionário", async () => {
  vi.mocked(previewMastery).mockResolvedValue(allMastered);
  await openSummary();
  await screen.findAllByText("Mastery: Mastered");

  vi.mocked(previewMastery).mockResolvedValue(new Map(allMastered).set("ml", "learning"));
  choose("Skill ml", "well_mastered");
  // O estado da resposta anterior sai na hora; o das outras Skills fica.
  expect(row("Skill ml").textContent).toContain("Calculando…");
  expect(row("Skill python").textContent).toContain("Mastered");
  expect(await within(row("Skill ml")).findByText("Mastery: Learning")).toBeTruthy();
  expect(previewMastery).toHaveBeenLastCalledWith(
    expect.objectContaining({ ml: "well_mastered", python: "never_seen" }),
  );

  click("Voltar");
  click("AI Foundations 2/2");
  expect((await option("Skill ml", "Domino bem")).checked).toBe(true);
});

it("uma prévia atrasada não substitui a da resposta mais recente", async () => {
  vi.mocked(previewMastery).mockResolvedValue(allMastered);
  await openSummary();
  await screen.findAllByText("Mastery: Mastered");

  let resolveOld!: (states: typeof allMastered) => void;
  vi.mocked(previewMastery).mockReturnValueOnce(new Promise((resolve) => (resolveOld = resolve)));
  choose("Skill ml", "partially_mastered");
  vi.mocked(previewMastery).mockResolvedValueOnce(new Map(allMastered).set("ml", "learning"));
  choose("Skill ml", "well_mastered");
  await within(row("Skill ml")).findByText("Mastery: Learning");
  await act(async () => resolveOld(allMastered));
  expect(row("Skill ml").textContent).toContain("Mastery: Learning");
});

it("falha na prévia mantém as respostas e permite tentar de novo", async () => {
  vi.mocked(previewMastery).mockRejectedValueOnce(new Error("HTTP 500"));
  await openSummary();
  expect((await screen.findByRole("alert")).textContent).toContain("calcular o Mastery");
  expect(screen.getAllByText("Mastery indisponível")).toHaveLength(4);
  expect(screen.getByLabelText<HTMLSelectElement>("Skill ml").value).toBe("never_seen");

  vi.mocked(previewMastery).mockResolvedValue(allMastered);
  click("Tentar de novo");
  expect(await screen.findAllByText("Mastery: Mastered")).toHaveLength(4);
  expect(screen.queryByRole("alert")).toBeNull();
});

it("sinaliza os pré-requisitos pendentes de outras Skills, mesmo com domínio declarado", async () => {
  const topic = (id: number, prerequisites: Prerequisite[]): Topic => ({
    id,
    slug: `topic-${id}`,
    title: `Topic ${id}`,
    difficulty: "FOUNDATIONAL",
    estimatedHours: 1,
    status: "not_started",
    prerequisites,
  });
  const ref = (id: number, status: TopicStatus): Prerequisite => ({
    id,
    slug: `topic-${id}`,
    title: `Topic ${id}`,
    status,
  });
  const curriculum = [track(1, "AI Foundations", "TECHNICAL", ["python", "ml"])];
  curriculum[0].skills[1].modules = [
    {
      id: 1,
      slug: "m",
      title: "M",
      topics: [
        topic(1, [ref(8, "not_started"), ref(9, "done")]),
        // 1 é da própria Skill, e 8 se repete.
        topic(2, [ref(1, "not_started"), ref(8, "not_started")]),
      ],
    },
  ];
  vi.mocked(fetchCurriculumTree).mockResolvedValue(curriculum);
  await openDiagnostic();
  await answer("Skill python", "Domino bem");
  await answer("Skill ml", "Domino bem");
  click("Continuar");
  expect(row("Skill ml").textContent).toContain("1 pré-requisito pendente");
  expect(row("Skill ml").textContent).toContain("Topic 8 (não iniciado)");
  expect(row("Skill python").textContent).not.toContain("pré-requisito");
});

const CONFIRM = "Confirmar e ir ao Dashboard";
const confirmButton = () => screen.getByRole<HTMLButtonElement>("button", { name: CONFIRM });

it("confirmar grava as respostas uma vez só e vai ao Dashboard", async () => {
  vi.mocked(previewMastery).mockResolvedValue(allMastered);
  let resolveConfirm!: () => void;
  vi.mocked(confirmDiagnostic).mockReturnValue(new Promise((resolve) => (resolveConfirm = resolve)));
  await openSummary();
  await screen.findAllByText("Mastery: Mastered");
  const button = confirmButton();
  fireEvent.click(button);
  fireEvent.click(button);

  expect(confirmDiagnostic).toHaveBeenCalledExactlyOnceWith({
    python: "never_seen",
    ml: "never_seen",
    agents: "never_seen",
    conversation: "never_seen",
  });
  // Uma troca feita agora não entraria no que já foi enviado.
  expect(screen.getByLabelText<HTMLSelectElement>("Skill ml").disabled).toBe(true);
  expect(screen.getByRole<HTMLButtonElement>("button", { name: "Voltar" }).disabled).toBe(true);
  expect(router.replace).not.toHaveBeenCalled();

  await act(async () => resolveConfirm());
  expect(router.replace).toHaveBeenCalledExactlyOnceWith("/dashboard");
  expect(button.disabled).toBe(true);
});

it("só confirma com a prévia das respostas atuais na tela", async () => {
  vi.mocked(previewMastery).mockRejectedValueOnce(new Error("HTTP 500"));
  await openSummary();
  await screen.findByRole("alert");
  expect(confirmButton().disabled).toBe(true);

  vi.mocked(previewMastery).mockResolvedValue(allMastered);
  click("Tentar de novo");
  await screen.findAllByText("Mastery: Mastered");
  expect(confirmButton().disabled).toBe(false);

  choose("Skill ml", "well_mastered");
  expect(confirmButton().disabled).toBe(true);
  await within(row("Skill ml")).findByText("Mastery: Mastered");
  expect(confirmButton().disabled).toBe(false);
});

it("falha ao confirmar mantém as respostas e permite tentar de novo", async () => {
  vi.mocked(previewMastery).mockResolvedValue(allMastered);
  vi.mocked(confirmDiagnostic).mockRejectedValueOnce(new Error("HTTP 500"));
  await openSummary();
  await screen.findAllByText("Mastery: Mastered");
  click(CONFIRM);
  expect((await screen.findByRole("alert")).textContent).toContain("Não foi possível confirmar");
  expect(router.replace).not.toHaveBeenCalled();
  expect(screen.getByLabelText<HTMLSelectElement>("Skill ml").value).toBe("never_seen");

  click(CONFIRM);
  await vi.waitFor(() => expect(router.replace).toHaveBeenCalledWith("/dashboard"));
  expect(screen.queryByRole("alert")).toBeNull();
});
