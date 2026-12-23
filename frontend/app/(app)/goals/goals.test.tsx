import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { Goals } from "./goals";
import {
  deleteGoal,
  fetchCareerTracks,
  fetchGoals,
  saveGoal,
  type Goal,
} from "./goals-api";

vi.mock("./goals-api");

const goal: Goal = {
  id: "g1",
  title: "Vaga de FDE",
  description: "Em uma empresa de IA",
  priority: "HIGH",
  targetDate: "2027-06-01",
  careerTrackId: "fde-ai-engineer",
};

/** O que o "backend" tem: a tela busca a lista de novo depois de cada mudança. */
let stored: Goal[];

beforeEach(() => {
  stored = [goal];
  vi.mocked(fetchGoals).mockImplementation(async () => stored);
  vi.mocked(fetchCareerTracks).mockResolvedValue([
    { id: "fde-ai-engineer", name: "FDE/AI Engineer" },
    { id: "software-engineer", name: "Software Engineer" },
  ]);
});

afterEach(() => {
  cleanup();
  vi.resetAllMocks();
});

const button = (name: string) => screen.getByRole<HTMLButtonElement>("button", { name });
const type = (label: string, value: string) =>
  fireEvent.change(screen.getByLabelText(label), { target: { value } });

describe("lista", () => {
  it("mostra o Goal com o nome do Career Track e a data sem mudar de dia", async () => {
    render(<Goals />);
    const card = within(await screen.findByRole("article"));
    expect(card.getByText("Vaga de FDE")).toBeTruthy();
    expect(card.getByText("FDE/AI Engineer")).toBeTruthy();
    expect(card.getByText("Alta")).toBeTruthy();
    expect(card.getByText("01/06/2027")).toBeTruthy();
  });

  it("falha ao carregar mostra erro, não o estado vazio, e permite tentar de novo", async () => {
    vi.mocked(fetchGoals).mockRejectedValueOnce(new Error("HTTP 500"));
    render(<Goals />);
    expect((await screen.findByRole("alert")).textContent).toContain("carregar os Goals");
    expect(screen.queryByText("Você ainda não tem Goals")).toBeNull();
    fireEvent.click(button("Tentar de novo"));
    expect(await screen.findByText("Vaga de FDE")).toBeTruthy();
  });
});

describe("criar", () => {
  it("o estado vazio leva ao formulário, e o Goal criado aparece na lista", async () => {
    stored = [];
    const created: Goal = {
      ...goal,
      description: null,
      priority: "MEDIUM",
      targetDate: null,
      careerTrackId: "software-engineer",
    };
    vi.mocked(saveGoal).mockImplementation(async () => {
      stored = [created];
      return { kind: "ok", goal: created };
    });
    render(<Goals />);
    expect(await screen.findByText("Você ainda não tem Goals")).toBeTruthy();
    fireEvent.click(button("Criar primeiro Goal"));
    expect(screen.getByLabelText<HTMLSelectElement>("Career Track").value).toBe("fde-ai-engineer");

    type("Título", "  Vaga de FDE ");
    type("Career Track", "software-engineer");
    fireEvent.click(button("Criar Goal"));

    const card = within(await screen.findByRole("article"));
    expect(card.getByText("Software Engineer")).toBeTruthy();
    expect(saveGoal).toHaveBeenCalledWith(
      {
        title: "Vaga de FDE",
        description: null,
        priority: "MEDIUM",
        targetDate: null,
        careerTrackId: "software-engineer",
      },
      undefined,
    );
    expect(screen.queryByRole("form")).toBeNull();
  });

  it("título só com espaços não é enviado", async () => {
    render(<Goals />);
    fireEvent.click(await screen.findByRole("button", { name: "Novo Goal" }));
    type("Título", "   ");
    fireEvent.click(button("Criar Goal"));
    expect(screen.getByRole("alert").textContent).toBe("Informe um título.");
    expect(saveGoal).not.toHaveBeenCalled();
  });

  it("falha ao salvar mostra o erro e mantém o que foi digitado", async () => {
    vi.mocked(saveGoal).mockResolvedValue({ kind: "error", error: "unavailable" });
    render(<Goals />);
    fireEvent.click(await screen.findByRole("button", { name: "Novo Goal" }));
    type("Título", "Outro Goal");
    fireEvent.click(button("Criar Goal"));
    expect((await screen.findByRole("alert")).textContent).toContain("Tente de novo");
    expect(screen.getByLabelText<HTMLInputElement>("Título").value).toBe("Outro Goal");
    expect(button("Criar Goal").disabled).toBe(false);
  });
});

describe("editar", () => {
  it("parte dos valores atuais e envia o Goal inteiro, porque o PUT substitui tudo", async () => {
    vi.mocked(saveGoal).mockImplementation(async (values, id) => {
      stored = [{ ...values, id: id! }];
      return { kind: "ok", goal: stored[0] };
    });
    render(<Goals />);
    fireEvent.click(await screen.findByRole("button", { name: "Editar Vaga de FDE" }));
    type("Título", "Vaga de FDE sênior");
    fireEvent.click(button("Salvar"));

    expect(await screen.findByText("Vaga de FDE sênior")).toBeTruthy();
    const { id, ...values } = goal;
    expect(saveGoal).toHaveBeenCalledWith({ ...values, title: "Vaga de FDE sênior" }, id);
  });

  it("Goal que já não existe: avisa, e cancelar atualiza a lista", async () => {
    vi.mocked(saveGoal).mockImplementation(async () => {
      stored = [];
      return { kind: "error", error: "not_found" };
    });
    render(<Goals />);
    fireEvent.click(await screen.findByRole("button", { name: "Editar Vaga de FDE" }));
    fireEvent.click(button("Salvar"));
    expect((await screen.findByRole("alert")).textContent).toContain("não existe mais");
    fireEvent.click(button("Cancelar"));
    expect(await screen.findByText("Você ainda não tem Goals")).toBeTruthy();
  });
});

describe("excluir", () => {
  it("só exclui depois de confirmar", async () => {
    vi.mocked(deleteGoal).mockImplementation(async () => {
      stored = [];
      return null;
    });
    render(<Goals />);
    fireEvent.click(await screen.findByRole("button", { name: "Excluir Vaga de FDE" }));
    fireEvent.click(button("Cancelar"));
    expect(deleteGoal).not.toHaveBeenCalled();

    fireEvent.click(button("Excluir Vaga de FDE"));
    fireEvent.click(button("Confirmar exclusão"));
    expect(await screen.findByText("Você ainda não tem Goals")).toBeTruthy();
    expect(deleteGoal).toHaveBeenCalledExactlyOnceWith("g1");
  });

  it("falha ao excluir mantém o Goal na lista, com aviso", async () => {
    vi.mocked(deleteGoal).mockResolvedValue("unavailable");
    render(<Goals />);
    fireEvent.click(await screen.findByRole("button", { name: "Excluir Vaga de FDE" }));
    fireEvent.click(button("Confirmar exclusão"));
    expect((await screen.findByRole("alert")).textContent).toContain("Tente de novo");
    expect(screen.getByText("Vaga de FDE")).toBeTruthy();
    await waitFor(() => expect(button("Confirmar exclusão").disabled).toBe(false));
  });
});
