import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { useSyncExternalStore } from "react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { send } from "@/app/api";
import { fetchCurrentUser } from "@/app/auth";
import { weekOf, type Task } from "@/components/tasks";
import { Week } from "./week";

vi.mock("@/app/api");
vi.mock("@/app/auth");
// Como o Next: `useSearchParams` acompanha `history.replaceState`.
vi.mock("next/navigation", () => ({
  useSearchParams: () => {
    const search = useSyncExternalStore(
      (notify) => {
        window.addEventListener("test:url", notify);
        return () => window.removeEventListener("test:url", notify);
      },
      () => window.location.search,
    );
    return new URLSearchParams(search);
  },
}));

const user = {
  id: "1",
  email: "ada@example.com",
  name: "Ada",
  authMethods: ["password"],
  timezone: "America/Sao_Paulo",
  onboardingRequired: false,
};

const task = (values: Partial<Task>): Task => ({
  id: "t1",
  date: "2026-12-21",
  title: "Ler capítulo 1",
  sourceActivityId: null,
  status: "PENDING",
  ...values,
});

const json = (status: number, body?: unknown) =>
  new Response(body === undefined ? null : JSON.stringify(body), { status });

/** Tasks por segunda-feira, como o GET as devolve. */
let weeks: Record<string, Task[]>;
const fetchMock = vi.fn<(url: string, init?: RequestInit) => Promise<Response>>();
const replaceState = window.history.replaceState.bind(window.history);

beforeEach(() => {
  weeks = {};
  // 01:30 UTC da segunda, 28, ainda é domingo, 27, em São Paulo.
  vi.useFakeTimers({ now: new Date("2026-12-28T01:30:00Z"), toFake: ["Date"] });
  fetchMock.mockImplementation(async (url) => json(200, weeks[url.split("week=")[1]] ?? []));
  vi.stubGlobal("fetch", fetchMock);
  vi.spyOn(window.history, "replaceState").mockImplementation((...args) => {
    replaceState(...args);
    window.dispatchEvent(new Event("test:url"));
  });
  replaceState(null, "", "/week");
  vi.mocked(fetchCurrentUser).mockResolvedValue(user);
});

afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  vi.resetAllMocks();
});

const click = (name: string) => fireEvent.click(screen.getByRole("button", { name }));
const title = () => screen.getByRole("heading", { level: 2 }).textContent;
const day = (name: RegExp) =>
  within(screen.getByRole("heading", { level: 3, name }).closest("li")!);
const urls = () => fetchMock.mock.calls.map(([url]) => url);

it.each([
  ["segunda", "2026-12-21", "2026-12-21"],
  ["quarta", "2026-12-23", "2026-12-21"],
  ["domingo", "2026-12-27", "2026-12-21"],
  ["virada do ano", "2027-01-01", "2026-12-28"],
])("a semana de %s vai de segunda a domingo", (_, date, monday) => {
  const days = weekOf(date);
  expect(days).toHaveLength(7);
  expect(days[0]).toBe(monday);
  expect(new Date(days[6]).getUTCDay()).toBe(0);
});

it("a última semana aceita termina em 9999-12-31", () => {
  expect(weekOf("9999-12-31").at(-1)).toBe("9999-12-31");
});

it("sem data, abre a semana de hoje no fuso do usuário; vazia, cada dia leva ao plano dele", async () => {
  render(<Week />);
  expect(await screen.findByText(/Nada planejado para esta semana/)).toBeTruthy();
  expect(urls()).toEqual(["/api/tasks?week=2026-12-21"]);
  expect(title()).toMatch(/^21.*27 de dezembro de 2026$/);
  const links = screen.getAllByRole("link");
  expect(links.map((link) => link.getAttribute("href"))).toEqual(
    [21, 22, 23, 24, 25, 26, 27].map((number) => `/plan?date=2026-12-${number}`),
  );
  expect(links[0].textContent).toBe("segunda-feira, 21 de dezembro de 2026");
  expect(screen.getByRole("heading", { name: /\(hoje\)/ }).textContent).toContain("domingo, 27");
  expect(screen.getByRole<HTMLButtonElement>("button", { name: "Semana atual" }).disabled).toBe(true);
});

it("agrupa por dia, com a contagem de cada um e a da semana", async () => {
  weeks["2026-12-21"] = [
    task({ id: "a", title: "A", status: "DONE" }),
    task({ id: "b", title: "B" }),
    task({ id: "c", title: "C", date: "2026-12-27", status: "DONE" }),
  ];
  render(<Week />);
  expect(await screen.findByText("Na semana: 2 de 3 concluídas")).toBeTruthy();
  expect(day(/segunda-feira/).getByText("1 de 2 concluídas")).toBeTruthy();
  expect(day(/segunda-feira/).getAllByRole("checkbox")).toHaveLength(2);
  expect(day(/domingo/).getByText("1 de 1 concluída")).toBeTruthy();
  expect(day(/terça-feira/).getByText("Nada planejado")).toBeTruthy();
});

it("concluir e remover uma Task atualizam as contagens", async () => {
  weeks["2026-12-21"] = [task({ id: "a", title: "A" }), task({ id: "b", title: "B" })];
  render(<Week />);
  vi.mocked(send).mockResolvedValueOnce(
    json(200, task({ id: "a", title: "A", status: "DONE" })),
  );
  fireEvent.click(await screen.findByRole("checkbox", { name: /^A/ }));
  expect(await screen.findByText("Na semana: 1 de 2 concluídas")).toBeTruthy();
  expect(day(/segunda-feira/).getByText("1 de 2 concluídas")).toBeTruthy();

  vi.mocked(send).mockResolvedValueOnce(json(204));
  click("Remover B");
  expect(await screen.findByText("Na semana: 1 de 1 concluída")).toBeTruthy();
});

it("navega entre semanas e volta para a atual", async () => {
  replaceState(null, "", "/week?date=2026-12-23");
  render(<Week />);
  await screen.findByText(/Nada planejado para esta semana/);
  click("Semana anterior");
  expect(title()).toMatch(/^14.*20 de dezembro/);
  click("Semana atual");
  expect(title()).toMatch(/^21/);
  click("Próxima semana");
  expect(title()).toMatch(/^28 de dezembro de 2026.*3 de janeiro de 2027$/);
  await screen.findByText(/Nada planejado para esta semana/);
  expect(urls().at(-1)).toBe("/api/tasks?week=2026-12-28");
});

it("dois cliques seguidos andam duas semanas, e uma resposta atrasada não aparece na semana errada", async () => {
  let answerCurrent: (response: Response) => void = () => {};
  fetchMock.mockImplementation((url) =>
    url.endsWith("2026-12-21")
      ? new Promise((resolve) => (answerCurrent = resolve))
      : Promise.resolve(json(200, [task({ title: "Da semana nova", date: "2027-01-04" })])),
  );
  render(<Week />);
  await screen.findByText("Carregando Tasks…");
  click("Próxima semana");
  click("Próxima semana");
  expect(title()).toMatch(/^4.*10 de janeiro de 2027$/);
  await screen.findByText("Da semana nova");

  answerCurrent(json(200, [task({ title: "Da semana antiga" })]));
  await new Promise((resolve) => setTimeout(resolve, 20));
  expect(screen.queryByText("Da semana antiga")).toBeNull();
  expect(screen.getByText("Na semana: 0 de 1 concluída")).toBeTruthy();
});

it("data inválida na URL abre a semana atual", async () => {
  replaceState(null, "", "/week?date=2026-02-31");
  render(<Week />);
  await screen.findByText(/Nada planejado para esta semana/);
  expect(urls()).toEqual(["/api/tasks?week=2026-12-21"]);
});

it("falha ao carregar mostra erro, não a semana vazia, e permite tentar de novo", async () => {
  fetchMock.mockResolvedValueOnce(json(500));
  weeks["2026-12-21"] = [task({})];
  render(<Week />);
  expect((await screen.findByRole("alert")).textContent).toContain("carregar as Tasks desta semana");
  expect(screen.queryByText(/Nada planejado/)).toBeNull();
  click("Tentar de novo");
  expect(await screen.findByRole("checkbox")).toBeTruthy();
});
