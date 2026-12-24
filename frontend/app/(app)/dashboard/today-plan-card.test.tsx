import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { send } from "@/app/api";
import { fetchCurrentUser } from "@/app/auth";
import type { Task } from "@/components/tasks";
import { fetchNextTopics } from "./next-topics-api";
import { WhatToStudy } from "./what-to-study";

const router = vi.hoisted(() => ({ push: vi.fn() }));
vi.mock("next/navigation", () => ({ useRouter: () => router }));
vi.mock("@/app/api");
vi.mock("@/app/auth");
vi.mock("./next-topics-api");

const TODAY = "2026-12-22";
const SESSION = "0f8fad5b-d9cb-469f-a165-70867728950e";

const linked: Task = {
  id: "t1",
  date: TODAY,
  title: "3Blue1Brown",
  sourceActivityId: 7,
  status: "PENDING",
};
const other: Task = { ...linked, id: "t2", title: "Karpathy", sourceActivityId: 8 };
const loose: Task = { ...linked, id: "t3", title: "Revisar notas", sourceActivityId: null };

const json = (status: number, body?: unknown) =>
  new Response(body === undefined ? null : JSON.stringify(body), { status });

/** Tasks por dia, como o GET as devolve. */
let plans: Record<string, Task[]>;
const fetchMock = vi.fn<(url: string) => Promise<Response>>();

beforeEach(() => {
  plans = {};
  // 01:30 UTC do dia 23 ainda é dia 22 em São Paulo.
  vi.useFakeTimers({ now: new Date("2026-12-23T01:30:00Z"), toFake: ["Date"] });
  fetchMock.mockImplementation(async (url) =>
    url === "/api/sessions/active" ? json(204) : json(200, plans[url.split("date=")[1]] ?? []),
  );
  vi.stubGlobal("fetch", fetchMock);
  vi.mocked(fetchCurrentUser).mockResolvedValue({
    id: "1",
    email: "ada@example.com",
    name: "Ada",
    authMethods: ["password"],
    timezone: "America/Sao_Paulo",
    onboardingRequired: false,
  });
  vi.mocked(fetchNextTopics).mockResolvedValue([]);
});

afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.resetAllMocks();
});

const startButton = (title: string) =>
  screen.findByRole<HTMLButtonElement>("button", { name: `Iniciar sessão: ${title}` });

it("sem Tasks, orienta a planejar o dia de hoje no fuso do usuário", async () => {
  render(<WhatToStudy />);
  expect(await screen.findByText(/Nada planejado para hoje/)).toBeTruthy();
  expect(screen.getByText("terça-feira, 22 de dezembro de 2026")).toBeTruthy();
  expect(screen.getByRole("link", { name: "Planejar o dia" }).getAttribute("href")).toBe("/plan");
  expect(fetchMock.mock.calls.map(([url]) => url)).toEqual([`/api/tasks?date=${TODAY}`]);
});

it("só a Task vinculada a uma Activity inicia sessão, e nenhuma pode ser removida daqui", async () => {
  plans[TODAY] = [linked, loose];
  render(<WhatToStudy />);
  await startButton("3Blue1Brown");
  expect(screen.getAllByRole("checkbox")).toHaveLength(2);
  expect(screen.getAllByRole("button")).toHaveLength(1);
});

it("concluir a Task vinculada grava e atualiza as próximas atividades", async () => {
  plans[TODAY] = [linked];
  vi.mocked(send).mockResolvedValue(json(200, { ...linked, status: "DONE" }));
  render(<WhatToStudy />);
  fireEvent.click(await screen.findByRole("checkbox"));
  expect(await screen.findByText("1 de 1 concluída")).toBeTruthy();
  expect(send).toHaveBeenCalledWith("PUT", "/api/tasks/t1/status", { status: "DONE" });
  await waitFor(() => expect(fetchNextTopics).toHaveBeenCalledTimes(2));
});

it.each([
  ["concluir uma avulsa", loose, "DONE" as const],
  ["reabrir uma vinculada", { ...linked, status: "DONE" as const }, "PENDING" as const],
])("%s não muda Activity nenhuma: as sugestões ficam", async (_, task, status) => {
  plans[TODAY] = [task];
  vi.mocked(send).mockResolvedValue(json(200, { ...task, status }));
  render(<WhatToStudy />);
  const checkbox = await screen.findByRole<HTMLInputElement>("checkbox");
  fireEvent.click(checkbox);
  await waitFor(() => expect(checkbox.checked).toBe(status === "DONE"));
  expect(fetchNextTopics).toHaveBeenCalledTimes(1);
});

it("falha ao concluir mantém a Task pendente e avisa", async () => {
  plans[TODAY] = [linked];
  vi.mocked(send).mockRejectedValue(new Error("rede"));
  render(<WhatToStudy />);
  const checkbox = await screen.findByRole<HTMLInputElement>("checkbox");
  fireEvent.click(checkbox);
  expect((await screen.findByRole("alert")).textContent).toContain("Não foi possível salvar");
  expect(checkbox.checked).toBe(false);
});

it("inicia a sessão da Activity e leva à tela dela, com um formulário por vez", async () => {
  plans[TODAY] = [linked, other];
  vi.mocked(send).mockResolvedValue(json(201, { id: SESSION }));
  render(<WhatToStudy />);
  fireEvent.click(await startButton("3Blue1Brown"));
  const form = await screen.findByRole("form", { name: "Iniciar sessão: 3Blue1Brown" });
  expect((await startButton("Karpathy")).disabled).toBe(true);
  fireEvent.change(within(form).getByRole("textbox"), { target: { value: "50" } });
  fireEvent.click(within(form).getByRole("button", { name: "Iniciar sessão" }));
  await waitFor(() => expect(router.push).toHaveBeenCalledWith(`/session/${SESSION}`));
  expect(send).toHaveBeenCalledWith("POST", "/api/sessions", {
    activityId: 7,
    plannedDurationMinutes: 50,
  });
  expect((await startButton("Karpathy")).disabled).toBe(false);
});

it("falha ao carregar mostra erro, não o estado vazio, e permite tentar de novo", async () => {
  plans[TODAY] = [linked];
  fetchMock.mockResolvedValueOnce(json(500));
  render(<WhatToStudy />);
  expect((await screen.findByRole("alert")).textContent).toContain("plano de hoje");
  expect(screen.queryByText(/Nada planejado/)).toBeNull();
  fireEvent.click(screen.getByRole("button", { name: "Tentar de novo" }));
  expect(await screen.findByRole("checkbox")).toBeTruthy();
});

it("ao voltar para a aba, só busca de novo se o dia mudou", async () => {
  plans[TODAY] = [linked];
  plans["2026-12-23"] = [{ ...other, date: "2026-12-23" }];
  render(<WhatToStudy />);
  await screen.findByRole("checkbox", { name: /3Blue1Brown/ });
  fireEvent.focus(window);
  expect(fetchMock).toHaveBeenCalledTimes(1);

  // Meia-noite em São Paulo.
  vi.setSystemTime(new Date("2026-12-23T03:00:00Z"));
  fireEvent.focus(window);
  expect(await screen.findByRole("checkbox", { name: /Karpathy/ })).toBeTruthy();
  expect(screen.queryByText("3Blue1Brown")).toBeNull();
});
