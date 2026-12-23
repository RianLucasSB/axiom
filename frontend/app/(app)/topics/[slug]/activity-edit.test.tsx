import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Activity } from "./activity-api";
import { TopicActivities } from "./topic-activities";

vi.mock("next/navigation", () => ({ useRouter: () => ({ push: vi.fn() }) }));

const series: Activity = {
  id: 7,
  type: "VIDEO",
  title: "Assistir à série",
  estimatedDurationMinutes: 150,
  priority: "HIGH",
  status: "DONE",
};

const fetchMock = vi.fn<typeof fetch>();
const onStatusSaved = vi.fn();
const json = (body: object, status = 200) => new Response(JSON.stringify(body), { status });

/** O que o "backend" tem: a tela busca a lista de novo depois de cada mudança. */
let stored: Activity[];
/** Quando definida, é a resposta de toda escrita. */
let failure: number | null;

beforeEach(() => {
  stored = [series];
  failure = null;
  document.cookie = "XSRF-TOKEN=token";
  vi.stubGlobal("fetch", fetchMock);
  fetchMock.mockImplementation(async (path, init) => {
    if (!init?.method) return json(stored);
    if (failure) return json({ error: failure === 404 ? "not_found" : "x" }, failure);
    const id = Number(String(path).split("/")[3]);
    if (init.method === "DELETE") {
      stored = stored.filter((activity) => activity.id !== id);
      return new Response(null, { status: 204 });
    }
    const values = JSON.parse(String(init.body)) as Activity;
    if (init.method === "POST") {
      const created: Activity = { ...values, id: 9, status: "NOT_STARTED" };
      stored = [...stored, created];
      return json(created, 201);
    }
    stored = stored.map((activity) => (activity.id === id ? { ...activity, ...values } : activity));
    return json(stored.find((activity) => activity.id === id)!);
  });
});

afterEach(() => {
  cleanup();
  vi.resetAllMocks();
  vi.unstubAllGlobals();
});

const button = (name: string) => screen.getByRole<HTMLButtonElement>("button", { name });
const field = (label: string) => screen.getByLabelText<HTMLInputElement>(label);
const type = (label: string, value: string) =>
  fireEvent.change(field(label), { target: { value } });
const writes = () => fetchMock.mock.calls.filter(([, init]) => init?.method);

async function open(name: string) {
  render(<TopicActivities slug="neural-networks" onStatusSaved={onStatusSaved} />);
  fireEvent.click(await screen.findByRole("button", { name }));
}

describe("criar", () => {
  it("a partir da lista vazia, envia os valores e mostra a Activity", async () => {
    stored = [];
    await open("Nova Activity");
    type("Título", "  Rodar o notebook ");
    type("Tipo", "PRACTICE");
    type("Duração (minutos)", "45");
    type("Prioridade", "LOW");
    fireEvent.click(button("Criar Activity"));

    expect(await screen.findByRole("checkbox", { name: /Rodar o notebook/ })).toBeTruthy();
    expect(screen.queryByRole("form")).toBeNull();
    const [path, init] = writes()[0];
    expect(path).toBe("/api/topics/neural-networks/activities");
    expect(init?.method).toBe("POST");
    expect(JSON.parse(String(init?.body))).toEqual({
      type: "PRACTICE",
      title: "Rodar o notebook",
      estimatedDurationMinutes: 45,
      priority: "LOW",
    });
  });

  it.each(["", "0", "-5", "1.5"])("duração %j não é enviada", async (minutes) => {
    await open("Nova Activity");
    type("Título", "Rodar o notebook");
    type("Duração (minutos)", minutes);
    fireEvent.click(button("Criar Activity"));
    expect(screen.getByRole("alert").textContent).toContain("maior que zero");
    expect(writes()).toHaveLength(0);
  });

  it("título só com espaços e duração acima do limite não são enviados", async () => {
    await open("Nova Activity");
    type("Título", "   ");
    type("Duração (minutos)", "60001");
    fireEvent.click(button("Criar Activity"));
    expect(screen.getByRole("alert").textContent).toBe("Informe um título.");
    type("Título", "Rodar o notebook");
    fireEvent.click(button("Criar Activity"));
    expect(screen.getByRole("alert").textContent).toContain("no máximo");
    expect(writes()).toHaveLength(0);
  });
});

describe("editar", () => {
  it("parte dos valores atuais e mantém o status", async () => {
    await open("Editar Assistir à série");
    expect(field("Tipo").value).toBe("VIDEO");
    expect(field("Duração (minutos)").value).toBe("150");
    expect(field("Prioridade").value).toBe("HIGH");
    type("Duração (minutos)", "60");
    fireEvent.click(button("Salvar"));

    const item = await screen.findByRole<HTMLInputElement>("checkbox", { name: /Assistir à série/ });
    expect(item.parentElement!.textContent).toContain("Vídeo · 1 h");
    expect(item.checked).toBe(true);
    expect(writes()[0][0]).toBe("/api/activities/7");
    expect(writes()[0][1]?.method).toBe("PUT");
  });

  it("falha ao salvar avisa e mantém o que foi digitado", async () => {
    failure = 500;
    await open("Editar Assistir à série");
    type("Título", "Outro título");
    fireEvent.click(button("Salvar"));
    expect((await screen.findByRole("alert")).textContent).toContain("Tente de novo");
    expect(field("Título").value).toBe("Outro título");
    expect(button("Salvar").disabled).toBe(false);
  });

  it("com um formulário aberto, as outras ações ficam desabilitadas", async () => {
    stored = [series, { ...series, id: 8, title: "Ler o livro" }];
    await open("Editar Assistir à série");
    expect(button("Nova Activity").disabled).toBe(true);
    expect(button("Remover Ler o livro").disabled).toBe(true);
    fireEvent.click(button("Cancelar"));
    expect(button("Nova Activity").disabled).toBe(false);
    expect(writes()).toHaveLength(0);
  });
});

describe("remover", () => {
  it("só remove depois de confirmar, e avisa o Topic", async () => {
    await open("Remover Assistir à série");
    const confirmation = within(screen.getByRole("group", { name: "Confirmar remoção" }));
    expect(confirmation.getByText(/Study Sessions .* continuam salvos/)).toBeTruthy();
    fireEvent.click(button("Cancelar"));
    expect(writes()).toHaveLength(0);

    fireEvent.click(button("Remover Assistir à série"));
    fireEvent.click(button("Confirmar remoção"));
    expect(await screen.findByText("Este Topic ainda não tem Activities.")).toBeTruthy();
    expect(writes()).toHaveLength(1);
    expect(onStatusSaved).toHaveBeenCalledOnce();
  });

  it("falha ao remover mantém a Activity na lista, com aviso", async () => {
    failure = 500;
    await open("Remover Assistir à série");
    fireEvent.click(button("Confirmar remoção"));
    expect((await screen.findByRole("alert")).textContent).toContain("Tente de novo");
    expect(screen.getByRole("checkbox", { name: /Assistir à série/ })).toBeTruthy();
    expect(onStatusSaved).not.toHaveBeenCalled();
  });

  it("uma Activity que já não existe conta como removida", async () => {
    await open("Remover Assistir à série");
    failure = 404;
    stored = [];
    fireEvent.click(button("Confirmar remoção"));
    await waitFor(() => expect(screen.queryByRole("checkbox")).toBeNull());
  });
});
