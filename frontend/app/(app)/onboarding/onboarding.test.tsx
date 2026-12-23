import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { fetchCareerTracks, fetchGoals, saveGoal, type Goal } from "../goals/goals-api";
import { Onboarding } from "./onboarding";

vi.mock("../goals/goals-api");

let stored: Goal[];

beforeEach(() => {
  stored = [];
  vi.mocked(fetchGoals).mockImplementation(async () => stored);
  vi.mocked(fetchCareerTracks).mockResolvedValue([
    { id: "fde-ai-engineer", name: "FDE/AI Engineer" },
    { id: "software-engineer", name: "Software Engineer" },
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
  stored = [
    {
      id: "g1",
      title: "Vaga de FDE",
      description: null,
      priority: "HIGH",
      targetDate: null,
      careerTrackId: "fde-ai-engineer",
    },
  ];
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
