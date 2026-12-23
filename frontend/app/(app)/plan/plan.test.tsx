import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { useSyncExternalStore } from "react";
import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { send } from "@/app/api";
import { fetchCurrentUser } from "@/app/auth";
import type { Task } from "@/components/tasks";
import { fetchNextTopics } from "../dashboard/next-topics-api";
import { fetchCurriculumTree } from "../roadmap/curriculum-api";
import { fetchActivities, type Activity } from "../topics/[slug]/activity-api";
import { Plan } from "./plan";

vi.mock("@/app/api");
vi.mock("@/app/auth");
vi.mock("../dashboard/next-topics-api");
vi.mock("../roadmap/curriculum-api");
vi.mock("../topics/[slug]/activity-api");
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

const TODAY = "2026-12-22";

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
  date: TODAY,
  title: "Ler capítulo 1",
  sourceActivityId: null,
  status: "PENDING",
  ...values,
});

const activity: Activity = {
  id: 7,
  type: "VIDEO",
  title: "3Blue1Brown",
  estimatedDurationMinutes: 90,
  priority: "HIGH",
  status: "NOT_STARTED",
};

const json = (status: number, body?: unknown) =>
  new Response(body === undefined ? null : JSON.stringify(body), { status });

/** Tasks por dia, como o GET as devolve. */
let plans: Record<string, Task[]>;
const fetchMock = vi.fn<(url: string, init?: RequestInit) => Promise<Response>>();
const replaceState = window.history.replaceState.bind(window.history);

beforeEach(() => {
  plans = {};
  // 01:30 UTC do dia 23 ainda é dia 22 em São Paulo.
  vi.useFakeTimers({ now: new Date("2026-12-23T01:30:00Z"), toFake: ["Date"] });
  fetchMock.mockImplementation(async (url) => json(200, plans[url.split("date=")[1]] ?? []));
  vi.stubGlobal("fetch", fetchMock);
  vi.spyOn(window.history, "replaceState").mockImplementation((...args) => {
    replaceState(...args);
    window.dispatchEvent(new Event("test:url"));
  });
  replaceState(null, "", "/plan");
  vi.mocked(fetchCurrentUser).mockResolvedValue(user);
  vi.mocked(fetchNextTopics).mockResolvedValue([]);
  vi.mocked(fetchActivities).mockResolvedValue([activity]);
  vi.mocked(fetchCurriculumTree).mockResolvedValue([
    {
      id: 1,
      slug: "ai",
      title: "AI Foundations",
      kind: "TECHNICAL",
      skills: [
        {
          id: 1,
          slug: "ml",
          title: "ML",
          description: "",
          modules: [
            {
              id: 1,
              slug: "m",
              title: "M",
              topics: ["Python", "Redes neurais"].map((title, index) => ({
                id: index,
                slug: `topic-${index}`,
                title,
                difficulty: "FOUNDATIONAL",
                estimatedHours: 1,
                status: "not_started",
                prerequisites: [],
              })),
            },
          ],
        },
      ],
    },
  ]);
});

afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
  vi.resetAllMocks();
});

const click = (name: string) => fireEvent.click(screen.getByRole("button", { name }));
const title = () => screen.getByRole("heading", { level: 2, name: /de 2026/ }).textContent;

it("sem data na URL, abre hoje no fuso do usuário e, vazio, orienta a adicionar", async () => {
  render(<Plan />);
  expect(await screen.findByText("Nada planejado para este dia")).toBeTruthy();
  expect(title()).toBe("terça-feira, 22 de dezembro de 2026 (hoje)");
  expect(fetchMock.mock.calls.map(([url]) => url)).toEqual([`/api/tasks?date=${TODAY}`]);
});

it("abre o dia da URL e ignora uma data inválida", async () => {
  replaceState(null, "", "/plan?date=2026-12-31");
  render(<Plan />);
  await screen.findByText("Nada planejado para este dia");
  expect(title()).toBe("quinta-feira, 31 de dezembro de 2026");
  cleanup();

  replaceState(null, "", "/plan?date=2026-02-31");
  render(<Plan />);
  await screen.findByText("Nada planejado para este dia");
  expect(title()).toContain("(hoje)");
});

it("dois cliques seguidos andam dois dias, e uma resposta atrasada não aparece no dia errado", async () => {
  let answerToday: (response: Response) => void = () => {};
  let answerNext: (response: Response) => void = () => {};
  fetchMock.mockImplementation((url) => {
    if (url.endsWith(TODAY)) return new Promise((resolve) => (answerToday = resolve));
    if (url.endsWith("2026-12-23")) return new Promise((resolve) => (answerNext = resolve));
    return Promise.resolve(json(200, [task({ id: "t3", title: "Task do dia 24" })]));
  });
  render(<Plan />);
  await screen.findByText("Carregando Tasks…");
  click("Próximo dia");
  click("Próximo dia");
  expect(title()).toContain("24 de dezembro");
  await screen.findByText("Task do dia 24");

  answerNext(json(200, [task({ title: "Task do dia 23" })]));
  answerToday(json(200, [task({ title: "Task do dia 22" })]));
  await new Promise((resolve) => setTimeout(resolve, 20));
  expect(screen.queryByText("Task do dia 23")).toBeNull();
  expect(screen.queryByText("Task do dia 22")).toBeNull();
  expect(screen.getByText("Task do dia 24")).toBeTruthy();
});

it("uma Task criada num dia não aparece no dia para o qual se trocou antes da resposta", async () => {
  let answer: (response: Response) => void = () => {};
  vi.mocked(send).mockReturnValue(new Promise((resolve) => (answer = resolve)));
  render(<Plan />);
  fireEvent.change(await screen.findByLabelText("Título"), { target: { value: "Do dia 22" } });
  click("Adicionar Task");
  click("Próximo dia");
  await screen.findByText("Nada planejado para este dia");
  answer(json(201, task({ title: "Do dia 22" })));
  await new Promise((resolve) => setTimeout(resolve, 20));
  expect(screen.queryByText("Do dia 22")).toBeNull();
});

it("escolhe o dia no campo, ignora o ano ainda incompleto e volta para hoje", async () => {
  render(<Plan />);
  await screen.findByText("Nada planejado para este dia");
  const input = screen.getByLabelText<HTMLInputElement>("Escolher o dia");
  fireEvent.change(input, { target: { value: "0202-12-25" } });
  expect(title()).toContain("22 de dezembro");
  fireEvent.change(input, { target: { value: "2026-12-25" } });
  expect(title()).toContain("25 de dezembro");
  expect(input.value).toBe("2026-12-25");
  click("Hoje");
  expect(title()).toContain("(hoje)");
  expect(input.value).toBe(TODAY);
});

it("adiciona uma Task avulsa ao dia aberto e limpa o campo", async () => {
  vi.mocked(send).mockResolvedValue(json(201, task({ title: "Revisar notas" })));
  render(<Plan />);
  const input = await screen.findByLabelText<HTMLInputElement>("Título");
  fireEvent.change(input, { target: { value: "  Revisar notas " } });
  click("Adicionar Task");
  expect(await screen.findByRole("checkbox", { name: /Revisar notas.*Task avulsa/ })).toBeTruthy();
  expect(send).toHaveBeenCalledWith("POST", "/api/tasks", { date: TODAY, title: "Revisar notas" });
  expect(input.value).toBe("");
  expect(screen.queryByText("Nada planejado para este dia")).toBeNull();
});

it("título em branco não é enviado; falha ao adicionar mantém o texto e avisa", async () => {
  vi.mocked(send).mockRejectedValue(new Error("rede"));
  render(<Plan />);
  const input = await screen.findByLabelText<HTMLInputElement>("Título");
  fireEvent.change(input, { target: { value: "   " } });
  click("Adicionar Task");
  expect((await screen.findByRole("alert")).textContent).toBe("Informe um título.");
  expect(send).not.toHaveBeenCalled();

  fireEvent.change(input, { target: { value: "Revisar" } });
  click("Adicionar Task");
  expect(await screen.findByText(/Não foi possível salvar agora/)).toBeTruthy();
  expect(input.value).toBe("Revisar");
});

it("adiciona uma Activity e a marca como já planejada", async () => {
  vi.mocked(send).mockResolvedValue(json(201, task({ title: "3Blue1Brown", sourceActivityId: 7 })));
  render(<Plan />);
  fireEvent.click(await screen.findByRole("button", { name: "Adicionar 3Blue1Brown" }));
  expect(await screen.findByRole("checkbox", { name: /Vinculada a uma Activity/ })).toBeTruthy();
  expect(send).toHaveBeenCalledWith("POST", "/api/tasks", { date: TODAY, sourceActivityId: 7 });
  const planned = screen.getByRole<HTMLButtonElement>("button", { name: /já está no plano/ });
  expect(planned.disabled).toBe(true);
});

it("Activity que outra aba já planejou: avisa e atualiza a lista", async () => {
  render(<Plan />);
  await screen.findByRole("button", { name: "Adicionar 3Blue1Brown" });
  vi.mocked(send).mockResolvedValue(json(409, { error: "activity_already_planned" }));
  plans[TODAY] = [task({ title: "3Blue1Brown", sourceActivityId: 7 })];
  click("Adicionar 3Blue1Brown");
  expect((await screen.findByRole("alert")).textContent).toContain("já está no plano deste dia");
  expect(await screen.findByRole("checkbox", { name: /3Blue1Brown/ })).toBeTruthy();
});

it("começa no Topic sugerido, permite outro e mantém a escolha ao trocar de dia", async () => {
  vi.mocked(fetchNextTopics).mockResolvedValue([
    {
      trackKind: "TECHNICAL",
      trackTitle: "AI Foundations",
      slug: "topic-1",
      title: "Redes neurais",
      inProgress: false,
      satisfiedPrerequisites: [],
      activities: [],
    },
  ]);
  render(<Plan />);
  const select = await screen.findByLabelText<HTMLSelectElement>("Topic");
  expect(select.value).toBe("topic-1");
  fireEvent.change(select, { target: { value: "topic-0" } });
  await waitFor(() =>
    expect(vi.mocked(fetchActivities).mock.lastCall?.[0]).toBe("topic-0"),
  );
  click("Próximo dia");
  expect((await screen.findByLabelText<HTMLSelectElement>("Topic")).value).toBe("topic-0");
});

it("sem as sugestões, ainda dá para escolher um Topic", async () => {
  vi.mocked(fetchNextTopics).mockRejectedValue(new Error("HTTP 500"));
  render(<Plan />);
  expect((await screen.findByLabelText<HTMLSelectElement>("Topic")).value).toBe("topic-0");
});

it("concluir uma Task vinculada atualiza as Activities; reabrir avisa que a Activity continua concluída", async () => {
  const linked = task({ title: "3Blue1Brown", sourceActivityId: 7 });
  plans[TODAY] = [linked, task({ id: "t2", title: "Avulsa" })];
  render(<Plan />);
  const checkbox = await screen.findByRole<HTMLInputElement>("checkbox", { name: /3Blue1Brown/ });
  expect(screen.getByText("0 de 2 concluídas")).toBeTruthy();
  expect(screen.getByText(/Nada disso altera o Mastery/)).toBeTruthy();
  await screen.findByRole("button", { name: /3Blue1Brown já está no plano/ });

  vi.mocked(send).mockResolvedValueOnce(json(200, { ...linked, status: "DONE" }));
  vi.mocked(fetchActivities).mockResolvedValue([{ ...activity, status: "DONE" }]);
  fireEvent.click(checkbox);
  expect(await screen.findByText("1 de 2 concluídas")).toBeTruthy();
  expect(send).toHaveBeenLastCalledWith("PUT", "/api/tasks/t1/status", { status: "DONE" });
  expect(await screen.findByText(/Activity já concluída/)).toBeTruthy();

  vi.mocked(send).mockResolvedValueOnce(json(200, linked));
  fireEvent.click(checkbox);
  expect((await screen.findByRole("status")).textContent).toContain("A Activity continua concluída");
  expect(checkbox.checked).toBe(false);
});

it("falha ao concluir mantém a Task pendente e avisa no item", async () => {
  plans[TODAY] = [task({})];
  vi.mocked(send).mockResolvedValue(json(500, { error: "boom" }));
  render(<Plan />);
  const checkbox = await screen.findByRole<HTMLInputElement>("checkbox");
  fireEvent.click(checkbox);
  const item = screen.getByRole("checkbox").closest("li")!;
  expect((await within(item).findByRole("alert")).textContent).toContain("Não foi possível salvar");
  expect(checkbox.checked).toBe(false);
});

it.each([
  ["removida", () => json(204)],
  ["já removida em outra aba", () => json(404, { error: "not_found" })],
])("remover: Task %s sai da lista", async (_, response) => {
  plans[TODAY] = [task({})];
  vi.mocked(send).mockResolvedValue(response());
  render(<Plan />);
  await screen.findByRole("checkbox");
  click("Remover Ler capítulo 1");
  expect(await screen.findByText("Nada planejado para este dia")).toBeTruthy();
  expect(send).toHaveBeenCalledWith("DELETE", "/api/tasks/t1");
});

it("falha ao carregar as Tasks mostra erro, não o estado vazio, e permite tentar de novo", async () => {
  fetchMock.mockResolvedValueOnce(json(500));
  plans[TODAY] = [task({})];
  render(<Plan />);
  expect((await screen.findByRole("alert")).textContent).toContain("carregar as Tasks deste dia");
  expect(screen.queryByText("Nada planejado para este dia")).toBeNull();
  click("Tentar de novo");
  expect(await screen.findByRole("checkbox")).toBeTruthy();
});
