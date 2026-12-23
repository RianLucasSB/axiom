import { act, cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { formatClock, formatMinutes } from "./[id]/format";
import type { StudySession as Session } from "./[id]/session-api";
import { StudySession } from "./[id]/study-session";
import { ActiveSession } from "./active-session";

const router = vi.hoisted(() => ({ replace: vi.fn() }));
vi.mock("next/navigation", () => ({ useRouter: () => router }));

const ID = "0f8fad5b-d9cb-469f-a165-70867728950e";
const session: Session = {
  id: ID,
  status: "in_progress",
  topicSlug: "neural-networks",
  topicTitle: "Redes neurais",
  activityId: 7,
  activityTitle: "3Blue1Brown",
  plannedDurationMinutes: 50,
  actualDurationMinutes: null,
  elapsedSeconds: 600,
};
const paused: Session = { ...session, status: "paused" };
const completed: Session = { ...session, status: "completed", actualDurationMinutes: 42 };

const fetchMock = vi.fn<typeof fetch>();
const json = (body: object, status = 200) => new Response(JSON.stringify(body), { status });

let visibility: DocumentVisibilityState;

beforeEach(() => {
  vi.useFakeTimers();
  visibility = "visible";
  vi.spyOn(document, "visibilityState", "get").mockImplementation(() => visibility);
  document.cookie = "XSRF-TOKEN=token";
  vi.stubGlobal("fetch", fetchMock);
  fetchMock.mockImplementation(async () => json(session));
});

afterEach(() => {
  cleanup();
  fetchMock.mockReset();
  router.replace.mockReset();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
  vi.useRealTimers();
});

const advance = (ms: number) => act(() => vi.advanceTimersByTimeAsync(ms));
const clock = () => screen.getByRole("timer").textContent;
const status = () => screen.getByRole("status").textContent;
const button = (name: string) => screen.getByRole<HTMLButtonElement>("button", { name });
async function click(name: string) {
  fireEvent.click(button(name));
  await advance(0);
}
async function open(id = ID) {
  render(<StudySession id={id} />);
  await advance(0);
}
function setVisibility(value: DocumentVisibilityState) {
  visibility = value;
  document.dispatchEvent(new Event("visibilitychange"));
}

describe("cronômetro", () => {
  it("parte do tempo do servidor e soma o que passou desde a resposta", async () => {
    await open();
    expect(clock()).toBe("00:10:00");
    await advance(5000);
    expect(clock()).toBe("00:10:05");
    expect(screen.getByText("3Blue1Brown")).toBeTruthy();
    expect(screen.getByText("50 min")).toBeTruthy();
  });

  it("não depende do relógio do cliente", async () => {
    await open();
    vi.setSystemTime(new Date("2001-01-01"));
    await advance(3000);
    expect(clock()).toBe("00:10:03");
  });

  it("pausada, fica parado", async () => {
    fetchMock.mockImplementation(async () => json(paused));
    await open();
    await advance(20_000);
    expect(clock()).toBe("00:10:00");
    expect(status()).toBe("Pausada");
  });

  it("relê ao voltar para a aba, e não enquanto ela está em segundo plano", async () => {
    await open();
    setVisibility("hidden");
    await advance(120_000);
    expect(fetchMock).toHaveBeenCalledTimes(1);

    fetchMock.mockImplementation(async () => json({ ...session, elapsedSeconds: 4000 }));
    setVisibility("visible");
    await advance(0);
    expect(clock()).toBe("01:06:40");
  });

  it("percebe a mudança feita em outra aba e deixa de reler depois de concluída", async () => {
    await open();
    fetchMock.mockImplementation(async () => json(completed));
    await advance(30_000);
    expect(status()).toBe("Concluída");
    const calls = fetchMock.mock.calls.length;
    await advance(90_000);
    expect(fetchMock).toHaveBeenCalledTimes(calls);
  });

  it("falha ao reler mantém o cronômetro andando", async () => {
    await open();
    fetchMock.mockRejectedValue(new Error("offline"));
    await advance(31_000);
    expect(clock()).toBe("00:10:31");
    expect(screen.queryByRole("alert")).toBeNull();
  });
});

describe("ações", () => {
  it("pausar congela no tempo do servidor e retomar continua dele", async () => {
    await open();
    fetchMock.mockImplementation(async () => json({ ...paused, elapsedSeconds: 605 }));
    await click("Pausar");
    expect(fetchMock.mock.lastCall![0]).toBe(`/api/sessions/${ID}/pause`);
    await advance(10_000);
    expect(clock()).toBe("00:10:05");

    fetchMock.mockImplementation(async () => json({ ...session, elapsedSeconds: 605 }));
    await click("Retomar");
    expect(fetchMock.mock.lastCall![0]).toBe(`/api/sessions/${ID}/resume`);
    await advance(2000);
    expect(clock()).toBe("00:10:07");
  });

  it("concluir mostra planejado e realizado, sem botões nem promessa de Mastery", async () => {
    await open();
    fetchMock.mockImplementation(async () => json(completed));
    await click("Concluir sessão");
    expect(status()).toBe("Concluída");
    expect(screen.getByText("Planejado").nextSibling?.textContent).toBe("50 min");
    expect(screen.getByText("Realizado").nextSibling?.textContent).toBe("42 min");
    expect(screen.queryByRole("timer")).toBeNull();
    expect(screen.queryByRole("button")).toBeNull();
    expect(screen.getByText(/não altera o Mastery/)).toBeTruthy();
  });

  it("sem duração planejada, diz isso em vez de inventar uma", async () => {
    fetchMock.mockImplementation(async () =>
      json({ ...completed, plannedDurationMinutes: null, actualDurationMinutes: 0 }),
    );
    await open();
    expect(screen.getByText("Sem duração planejada")).toBeTruthy();
    expect(screen.getByText("menos de 1 min")).toBeTruthy();
  });

  it("conflito mostra o estado atual, vindo de outra aba", async () => {
    await open();
    fetchMock.mockImplementation(async (path) =>
      String(path).endsWith("/pause")
        ? json({ error: "session_not_in_progress" }, 409)
        : json(completed),
    );
    await click("Pausar");
    expect(status()).toBe("Concluída");
    expect(screen.getByRole("alert").textContent).toContain("já tinha mudado");
  });

  it("leitura que cruzou com a ação não desfaz o resultado dela", async () => {
    await open();
    let answerOldRead: (response: Response) => void = () => {};
    fetchMock.mockImplementationOnce(
      () => new Promise<Response>((resolve) => (answerOldRead = resolve)),
    );
    setVisibility("visible");
    fetchMock.mockImplementation(async () => json(paused));
    await click("Pausar");
    answerOldRead(json(session));
    await advance(0);
    expect(status()).toBe("Pausada");
  });

  it.each([
    [500, "Tente de novo"],
    [401, "não está mais conectado"],
  ])("HTTP %i mantém a sessão na tela e avisa", async (code, message) => {
    await open();
    fetchMock.mockImplementation(async () => json({}, code));
    await click("Pausar");
    expect(screen.getByRole("alert").textContent).toContain(message);
    expect(status()).toBe("Em andamento");
    expect(button("Pausar").disabled).toBe(false);
  });
});

describe("sem sessão para mostrar", () => {
  it("inexistente ou de outro usuário mostra 404", async () => {
    fetchMock.mockImplementation(async () => json({ error: "not_found" }, 404));
    await open();
    expect(screen.getByText("Study Session não encontrada")).toBeTruthy();
  });

  it("id fora do formato é 404 sem consultar a API", async () => {
    await open("exemplo");
    expect(screen.getByText("Study Session não encontrada")).toBeTruthy();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("falha ao carregar permite tentar de novo", async () => {
    fetchMock.mockImplementationOnce(async () => json({}, 500));
    await open();
    expect(screen.getByRole("alert").textContent).toContain("carregar a Study Session");
    await click("Tentar de novo");
    expect(clock()).toBe("00:10:00");
  });
});

describe("sessão atual", () => {
  async function openActive() {
    render(<ActiveSession />);
    await advance(0);
  }

  it("leva à sessão ativa", async () => {
    await openActive();
    expect(fetchMock.mock.lastCall![0]).toBe("/api/sessions/active");
    expect(router.replace).toHaveBeenCalledWith(`/session/${ID}`);
  });

  it("sem sessão ativa, mostra o estado vazio", async () => {
    fetchMock.mockImplementation(async () => new Response(null, { status: 204 }));
    await openActive();
    expect(screen.getByText("Nenhuma Study Session em andamento")).toBeTruthy();
    expect(router.replace).not.toHaveBeenCalled();
  });

  it("falha permite tentar de novo", async () => {
    fetchMock.mockImplementationOnce(async () => json({}, 500));
    await openActive();
    expect(screen.getByRole("alert")).toBeTruthy();
    await click("Tentar de novo");
    expect(router.replace).toHaveBeenCalledOnce();
  });
});

it("formata cronômetro e durações", () => {
  expect(formatClock(0)).toBe("00:00:00");
  expect(formatClock(360_005)).toBe("100:00:05");
  expect([1, 60, 65].map(formatMinutes)).toEqual(["1 min", "1 h", "1 h 5 min"]);
});
