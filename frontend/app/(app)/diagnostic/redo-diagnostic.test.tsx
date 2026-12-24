import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { Activity } from "react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { confirmDiagnostic, fetchLatestAnswers, previewMastery } from "../onboarding/onboarding-api";
import { fetchCurriculumTree } from "../roadmap/curriculum-api";
import { RedoDiagnostic } from "./redo-diagnostic";

vi.mock("../roadmap/curriculum-api");
vi.mock("../onboarding/onboarding-api");

const router = { replace: vi.fn() };
vi.mock("next/navigation", () => ({ useRouter: () => router }));

const CONFIRM = "Confirmar e voltar ao Roadmap";

beforeEach(() => {
  vi.mocked(fetchCurriculumTree).mockResolvedValue([
    {
      id: 1,
      slug: "ai",
      title: "AI Foundations",
      kind: "TECHNICAL",
      skills: ["python", "ml", "nova"].map((slug, id) => ({
        id,
        slug,
        title: `Skill ${slug}`,
        description: "",
        modules: [],
      })),
    },
  ]);
  vi.mocked(fetchLatestAnswers).mockResolvedValue({ python: "well_mastered", ml: "never_seen" });
  vi.mocked(previewMastery).mockImplementation(
    async (answers) => new Map(Object.keys(answers).map((slug) => [slug, "learning"])),
  );
});

afterEach(() => {
  cleanup();
  vi.resetAllMocks();
});

const button = (name: string) => screen.getByRole<HTMLButtonElement>("button", { name });
const click = (name: string) => fireEvent.click(button(name));
const group = (skill: string) => screen.findByRole("group", { name: `Skill ${skill}` });
const checked = async (skill: string) =>
  within(await group(skill))
    .getAllByRole<HTMLInputElement>("radio")
    .filter((radio) => radio.checked)
    .map((radio) => radio.value);
const answer = async (skill: string, name: string) =>
  fireEvent.click(within(await group(skill)).getByRole("radio", { name }));

it("vem com as últimas respostas, e a Skill nova aparece sem resposta", async () => {
  render(<RedoDiagnostic />);
  expect(await checked("python")).toEqual(["well_mastered"]);
  expect(await checked("ml")).toEqual(["never_seen"]);
  expect(await checked("nova")).toEqual([]);
  expect(screen.getByText(/Skills sem resposta: AI Foundations \(1\)/)).toBeTruthy();
});

it("grava só o que mudou, sem exigir a Skill nova, e volta ao Roadmap", async () => {
  render(<RedoDiagnostic />);
  await answer("ml", "Domino bem");
  click("Continuar");
  expect(await screen.findAllByText("Mastery: Learning")).toHaveLength(2);
  expect(screen.getByText("Não respondida")).toBeTruthy();
  expect(previewMastery).toHaveBeenLastCalledWith({ python: "well_mastered", ml: "well_mastered" });

  click(CONFIRM);
  await vi.waitFor(() => expect(router.replace).toHaveBeenCalledExactlyOnceWith("/roadmap"));
  expect(confirmDiagnostic).toHaveBeenCalledExactlyOnceWith({ ml: "well_mastered" });
});

it("sem mudança, ou com ela desfeita, não há o que confirmar", async () => {
  render(<RedoDiagnostic />);
  await answer("ml", "Domino bem");
  await answer("ml", "Nunca vi");
  click("Continuar");
  await screen.findAllByText("Mastery: Learning");
  expect(screen.getByText(/Nenhuma resposta mudou/)).toBeTruthy();
  expect(button(CONFIRM).disabled).toBe(true);

  fireEvent.change(screen.getByLabelText("Skill nova"), { target: { value: "never_seen" } });
  await vi.waitFor(() => expect(button(CONFIRM).disabled).toBe(false));
});

it("falha ao confirmar mantém as mudanças e permite tentar de novo", async () => {
  vi.mocked(confirmDiagnostic).mockRejectedValueOnce(new Error("HTTP 500"));
  render(<RedoDiagnostic />);
  await answer("nova", "Já vi, não domino");
  click("Continuar");
  await screen.findAllByText("Mastery: Learning");
  click(CONFIRM);
  expect((await screen.findByRole("alert")).textContent).toContain("Não foi possível confirmar");
  expect(router.replace).not.toHaveBeenCalled();
  click(CONFIRM);
  await vi.waitFor(() => expect(router.replace).toHaveBeenCalledWith("/roadmap"));
  expect(confirmDiagnostic).toHaveBeenLastCalledWith({ nova: "seen_not_mastered" });
});

it("falha ao carregar as respostas não vira questionário em branco, e permite tentar de novo", async () => {
  vi.mocked(fetchLatestAnswers).mockRejectedValueOnce(new Error("HTTP 500"));
  render(<RedoDiagnostic />);
  expect((await screen.findByRole("alert")).textContent).toContain("respostas anteriores");
  expect(screen.queryByRole("group")).toBeNull();
  click("Tentar de novo");
  expect(await checked("python")).toEqual(["well_mastered"]);
});

it("sem nenhuma resposta, pede ao menos uma", async () => {
  vi.mocked(fetchLatestAnswers).mockResolvedValue({});
  render(<RedoDiagnostic />);
  await group("ml");
  click("Continuar");
  expect(screen.getByRole("alert").textContent).toContain("ao menos uma Skill");
});

// Com cacheComponents, o Next oculta a página num <Activity> em vez de desmontá-la.
it("cancelar descarta as mudanças, e reabrir recomeça das respostas gravadas", async () => {
  const page = (mode: "visible" | "hidden") => (
    <Activity mode={mode}>
      <RedoDiagnostic />
    </Activity>
  );
  const { rerender } = render(page("visible"));
  await answer("python", "Nunca vi");
  click("Cancelar");
  expect(router.replace).toHaveBeenCalledWith("/roadmap");
  expect(confirmDiagnostic).not.toHaveBeenCalled();

  rerender(page("hidden"));
  vi.mocked(fetchLatestAnswers).mockResolvedValue({ python: "partially_mastered" });
  rerender(page("visible"));
  expect(await checked("python")).toEqual(["partially_mastered"]);
  expect(await checked("ml")).toEqual([]);
});
