import { act, cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { Activity as ReactActivity } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { Activity } from "./activity-api";
import type { Topic } from "./topic-api";
import { TopicDetail } from "./topic-detail";

const router = vi.hoisted(() => ({ push: vi.fn() }));
vi.mock("next/navigation", () => ({ useRouter: () => router }));

const topic: Topic = {
  id: 1,
  slug: "neural-networks",
  title: "Redes neurais",
  difficulty: "INTERMEDIATE",
  estimatedHours: 6,
  learningTrack: { id: 1, slug: "ai", title: "AI Foundations" },
  skill: { id: 1, slug: "ml", title: "Fundamentos de ML" },
  module: { id: 1, slug: "nn", title: "Introdução" },
  learningObjectives: [{ id: 1, description: "Explicar backpropagation" }],
  learningResources: [
    {
      id: 1,
      type: "VIDEO",
      title: "3Blue1Brown",
      url: "https://example.com/video",
      priority: "PRIMARY",
      notes: "Gratuito",
      status: "not_started",
    },
    {
      id: 2,
      type: "PRACTICE",
      title: "Projeto próprio",
      url: null,
      priority: "PRACTICE",
      notes: null,
      status: "in_progress",
    },
  ],
  prerequisites: [
    { id: 2, slug: "python", title: "Python", status: "done" },
    { id: 3, slug: "ml-basics", title: "ML básico", status: "in_progress" },
  ],
  progress: { status: "not_started", startedAt: null, completedAt: null },
};

const activities: Activity[] = [
  { id: 7, type: "VIDEO", title: "Assistir à série", estimatedDurationMinutes: 150, priority: "HIGH", status: "NOT_STARTED" },
  { id: 8, type: "PRACTICE", title: "Rodar o notebook", estimatedDurationMinutes: 45, priority: "HIGH", status: "IN_PROGRESS" },
];

const fetchMock = vi.fn<typeof fetch>();
const json = (body: object, status = 200) => new Response(JSON.stringify(body), { status });

beforeEach(() => {
  document.cookie = "XSRF-TOKEN=token";
  // As notas têm requisição e testes próprios (components/study-notes).
  vi.stubGlobal("fetch", async (...args: Parameters<typeof fetch>) =>
    String(args[0]).startsWith("/api/notes") ? json([]) : fetchMock(...args),
  );
  fetchMock.mockImplementation(async (path) =>
    json(String(path).endsWith("/activities") ? activities : topic),
  );
});

afterEach(() => {
  cleanup();
  fetchMock.mockReset();
  router.push.mockReset();
  vi.unstubAllGlobals();
});

const button = (name: string) => screen.getByRole<HTMLButtonElement>("button", { name });
const region = (name: string) => within(screen.getByRole("region", { name }));

describe("leitura", () => {
  it("mostra Skill, objetivos e recursos com tipo e prioridade", async () => {
    render(<TopicDetail slug="neural-networks" />);
    expect(await screen.findByRole("heading", { level: 1, name: "Redes neurais" })).toBeTruthy();
    expect(screen.getByText("Fundamentos de ML")).toBeTruthy();
    expect(region("Objetivos de aprendizagem").getByText("Explicar backpropagation")).toBeTruthy();
    const [video, practice] = region("Recursos").getAllByRole("listitem");
    expect(within(video).getByRole("link").getAttribute("href")).toBe("https://example.com/video");
    expect(within(video).getByText("Principal")).toBeTruthy();
    expect(within(video).getByText("Vídeo")).toBeTruthy();
    expect(within(practice).queryByRole("link")).toBeNull();
  });

  it("separa pré-requisito concluído de pendente e leva a cada um", async () => {
    render(<TopicDetail slug="neural-networks" />);
    await screen.findByText("Redes neurais");
    const [done, pending] = region("Pré-requisitos").getAllByRole("listitem");
    expect(done.textContent).toBe("PythonConcluídoRemover");
    expect(pending.textContent).toContain("Pendente · Em andamento");
    expect(within(pending).getByRole("link").getAttribute("href")).toBe("/topics/ml-basics");
  });

  it("listas vazias avisam que estão vazias", async () => {
    fetchMock.mockResolvedValue(
      json({ ...topic, prerequisites: [], learningObjectives: [], learningResources: [] }),
    );
    render(<TopicDetail slug="neural-networks" />);
    expect(await screen.findByText("Este Topic não tem pré-requisitos.")).toBeTruthy();
    expect(screen.getByText("Este Topic ainda não tem objetivos.")).toBeTruthy();
    expect(screen.getByText("Este Topic ainda não tem recursos.")).toBeTruthy();
  });

  it("Topic inexistente mostra a página 404, não o erro genérico", async () => {
    fetchMock.mockResolvedValue(json({ error: "not_found" }, 404));
    render(<TopicDetail slug="nao-existe" />);
    expect(await screen.findByText("Topic não encontrado")).toBeTruthy();
    expect(screen.queryByRole("alert")).toBeNull();
  });

  it("slug fora do formato é 404 sem consultar a API", async () => {
    render(<TopicDetail slug="n%C3%A3o%2Fexiste" />);
    expect(await screen.findByText("Topic não encontrado")).toBeTruthy();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it("falha ao carregar mostra erro, não 404, e permite tentar de novo", async () => {
    fetchMock.mockResolvedValueOnce(json({}, 500));
    render(<TopicDetail slug="neural-networks" />);
    expect((await screen.findByRole("alert")).textContent).toContain("carregar o Topic");
    expect(screen.queryByText("Topic não encontrado")).toBeNull();
    fireEvent.click(button("Tentar de novo"));
    expect(await screen.findByText("Redes neurais")).toBeTruthy();
  });
});

describe("progresso", () => {
  const saves = () => fetchMock.mock.calls.filter(([, init]) => init?.method === "PUT");
  /** Só a gravação recebe a resposta: a busca das Activities pode chegar antes ou depois dela. */
  const answerSave = (body: object, status?: number) =>
    fetchMock.mockImplementation(async (path, init) => {
      if (init?.method === "PUT") return json(body, status);
      return json(String(path).endsWith("/activities") ? activities : topic);
    });

  it("marca como iniciado, conclui e reabre com o que a API devolve", async () => {
    render(<TopicDetail slug="neural-networks" />);
    await screen.findByText("Redes neurais");
    const startedAt = "2026-12-20T15:00:00Z";
    const steps = [
      { click: "Marcar como iniciado", status: "in_progress", completedAt: null, label: "Em andamento" },
      { click: "Marcar como concluído", status: "done", completedAt: "2026-12-21T15:00:00Z", label: "Concluído" },
      { click: "Reabrir Topic", status: "in_progress", completedAt: null, label: "Em andamento" },
    ];
    for (const [index, { click, status, completedAt, label }] of steps.entries()) {
      answerSave({ status, startedAt, completedAt });
      fireEvent.click(button(click));
      await waitFor(() => expect(screen.getByRole("status").textContent).toContain(label));
      expect(saves()).toHaveLength(index + 1);
      const [path, init] = saves()[index];
      expect(path).toBe("/api/topics/neural-networks/progress");
      expect(init).toMatchObject({ method: "PUT", body: JSON.stringify({ status }) });
    }
    expect(screen.queryByRole("button", { name: "Marcar como iniciado" })).toBeNull();
  });

  it.each([
    [500, "Tente de novo"],
    [401, "sessão terminou"],
    [404, "não existe mais"],
  ])("HTTP %i ao salvar mantém o status e avisa", async (status, message) => {
    render(<TopicDetail slug="neural-networks" />);
    await screen.findByText("Redes neurais");
    answerSave({}, status);
    fireEvent.click(button("Marcar como concluído"));
    expect((await screen.findByRole("alert")).textContent).toContain(message);
    expect(screen.getByRole("status").textContent).toBe("Não iniciado");
    expect(button("Marcar como concluído").disabled).toBe(false);
  });
});

describe("Activities", () => {
  const checkbox = (name: RegExp) => screen.getByRole<HTMLInputElement>("checkbox", { name });

  it("lista com checkbox, tipo e duração estimada", async () => {
    render(<TopicDetail slug="neural-networks" />);
    expect((await screen.findByRole("checkbox", { name: /Assistir à série/ })).parentElement!.textContent)
      .toContain("Vídeo · 2 h 30 min");
    expect(checkbox(/Rodar o notebook/).parentElement!.textContent).toContain("45 min · Em andamento");
    expect(checkbox(/Rodar o notebook/).checked).toBe(false);
    expect(region("Activities").getByText("0 de 2 concluídas")).toBeTruthy();
  });

  it("concluir e reabrir salvam e buscam o progresso do Topic, que vem do servidor", async () => {
    let status = "NOT_STARTED";
    fetchMock.mockImplementation(async (path, init) => {
      if (init?.method === "PUT") {
        status = (JSON.parse(String(init.body)) as { status: string }).status;
        return json({ status });
      }
      if (String(path).endsWith("/activities")) return json(activities);
      const progress = { ...topic.progress, status: status === "DONE" ? "in_progress" : "not_started" };
      return json({ ...topic, progress });
    });
    render(<TopicDetail slug="neural-networks" />);
    fireEvent.click(await screen.findByRole("checkbox", { name: /Assistir à série/ }));
    await waitFor(() => expect(screen.getByRole("status").textContent).toBe("Em andamento"));
    expect(checkbox(/Assistir à série/).checked).toBe(true);
    expect(screen.getByText("1 de 2 concluídas")).toBeTruthy();
    expect(fetchMock).toHaveBeenCalledWith(
      "/api/activities/7/status",
      expect.objectContaining({ method: "PUT", body: '{"status":"DONE"}' }),
    );

    fireEvent.click(checkbox(/Assistir à série/));
    await waitFor(() => expect(screen.getByRole("status").textContent).toBe("Não iniciado"));
    expect(checkbox(/Assistir à série/).checked).toBe(false);
    expect(screen.getByText("0 de 2 concluídas")).toBeTruthy();
  });

  it.each([
    [500, "Tente de novo"],
    [401, "sessão terminou"],
    [404, "não existe mais"],
  ])("HTTP %i ao salvar mantém a Activity como estava e avisa", async (status, message) => {
    render(<TopicDetail slug="neural-networks" />);
    const series = await screen.findByRole<HTMLInputElement>("checkbox", { name: /Assistir à série/ });
    fetchMock.mockResolvedValueOnce(json({}, status));
    fireEvent.click(series);
    expect((await screen.findByRole("alert")).textContent).toContain(message);
    expect(series.checked).toBe(false);
    expect(series.disabled).toBe(false);
    expect(screen.getByText("0 de 2 concluídas")).toBeTruthy();
  });

  it("sem Activities, avisa que a lista está vazia", async () => {
    fetchMock.mockImplementation(async (path) => json(String(path).endsWith("/activities") ? [] : topic));
    render(<TopicDetail slug="neural-networks" />);
    expect(await screen.findByText("Este Topic ainda não tem Activities.")).toBeTruthy();
  });

  it("falha ao carregar não derruba o resto do Topic e permite tentar de novo", async () => {
    let failing = true;
    fetchMock.mockImplementation(async (path) => {
      if (!String(path).endsWith("/activities")) return json(topic);
      return failing ? json({}, 500) : json(activities);
    });
    render(<TopicDetail slug="neural-networks" />);
    expect((await screen.findByRole("alert")).textContent).toContain("carregar as Activities");
    expect(screen.getByText("3Blue1Brown")).toBeTruthy();
    failing = false;
    fireEvent.click(button("Tentar de novo"));
    expect(await screen.findByRole("checkbox", { name: /Assistir à série/ })).toBeTruthy();
  });

  it("uma busca do Topic atrasada não desfaz o progresso que o usuário acabou de marcar", async () => {
    let releaseTopic = () => {};
    fetchMock.mockImplementation(async (path, init) => {
      if (path === "/api/activities/7/status") return json({ status: "DONE" });
      if (init?.method === "PUT") {
        return json({ status: "done", startedAt: "2026-12-20T15:00:00Z", completedAt: "2026-12-20T15:00:00Z" });
      }
      if (String(path).endsWith("/activities")) return json(activities);
      if (fetchMock.mock.calls.filter(([called]) => called === path).length > 1) {
        await new Promise<void>((resolve) => (releaseTopic = resolve));
      }
      return json(topic);
    });
    render(<TopicDetail slug="neural-networks" />);
    fireEvent.click(await screen.findByRole("checkbox", { name: /Assistir à série/ }));
    await screen.findByText("1 de 2 concluídas");
    fireEvent.click(button("Marcar como concluído"));
    await waitFor(() => expect(screen.getByRole("status").textContent).toContain("Concluído"));
    releaseTopic();
    await new Promise((resolve) => setTimeout(resolve, 20));
    expect(screen.getByRole("status").textContent).toContain("Concluído");
  });
});

describe("iniciar Study Session", () => {
  /** Respostas da API de sessões; o resto da página responde como sempre. */
  function mockSessions(
    start: () => Response,
    active = () => new Response(null, { status: 204 }),
    list = activities,
  ) {
    fetchMock.mockImplementation(async (path) => {
      if (path === "/api/sessions") return start();
      if (path === "/api/sessions/active") return active();
      return json(String(path).endsWith("/activities") ? list : topic);
    });
  }
  const posts = () => fetchMock.mock.calls.filter(([, init]) => init?.method === "POST");
  const fromTopic = "Iniciar Study Session neste Topic";
  const fromActivity = "Iniciar Study Session: Rodar o notebook";
  const minutes = () => screen.getByLabelText<HTMLInputElement>(/^Duração planejada/);
  const change = (value: string) => fireEvent.change(minutes(), { target: { value } });
  async function openForm(name: string) {
    fireEvent.click(await screen.findByRole("button", { name }));
    await screen.findByRole("form", { name });
  }

  it.each([
    ["do Topic", fromTopic, { topicSlug: "neural-networks" }],
    ["da Activity", fromActivity, { activityId: 8 }],
  ])("a partir %s cria a sessão e abre o cronômetro", async (_, name, body) => {
    mockSessions(() => json({ id: "nova" }, 201));
    render(<TopicDetail slug="neural-networks" />);
    await openForm(name);
    change("");
    fireEvent.click(button("Iniciar sessão"));
    await waitFor(() => expect(router.push).toHaveBeenCalledExactlyOnceWith("/session/nova"));
    await waitFor(() => expect(screen.queryByRole("form")).toBeNull());
    // A única escrita é a sessão: o status da Activity e do Topic não muda.
    expect(posts()).toHaveLength(1);
    expect(posts()[0]).toMatchObject(["/api/sessions", { body: JSON.stringify(body) }]);
    expect(fetchMock.mock.calls.some(([, init]) => init?.method === "PUT")).toBe(false);
  });

  it("a duração estimada da Activity é a sugestão, que dá para trocar", async () => {
    mockSessions(() => json({ id: "nova" }, 201));
    render(<TopicDetail slug="neural-networks" />);
    await openForm(fromActivity);
    expect(minutes().value).toBe("45");
    change(" 30 ");
    fireEvent.click(button("Iniciar sessão"));
    await waitFor(() => expect(router.push).toHaveBeenCalledExactlyOnceWith("/session/nova"));
    expect(JSON.parse(String(posts()[0][1]!.body))).toEqual({
      activityId: 8,
      plannedDurationMinutes: 30,
    });
  });

  it("pelo Topic, o campo começa vazio e o valor informado é enviado", async () => {
    mockSessions(() => json({ id: "nova" }, 201));
    render(<TopicDetail slug="neural-networks" />);
    await openForm(fromTopic);
    expect(minutes().value).toBe("");
    change("1440");
    fireEvent.click(button("Iniciar sessão"));
    await waitFor(() => expect(posts()).toHaveLength(1));
    expect(JSON.parse(String(posts()[0][1]!.body))).toEqual({
      topicSlug: "neural-networks",
      plannedDurationMinutes: 1440,
    });
  });

  it("estimativa maior que uma sessão não vira sugestão", async () => {
    mockSessions(() => json({}), undefined, [{ ...activities[1], estimatedDurationMinutes: 1500 }]);
    render(<TopicDetail slug="neural-networks" />);
    await openForm(fromActivity);
    expect(minutes().value).toBe("");
    expect(screen.getByText(/duração estimada de 25 h/)).toBeTruthy();
  });

  it.each(["0", "-5", "1.5", "1e2", "abc", "1441"])(
    "duração %j é recusada com mensagem, sem criar sessão",
    async (value) => {
      mockSessions(() => json({ id: "nova" }, 201));
      render(<TopicDetail slug="neural-networks" />);
      await openForm(fromTopic);
      change(value);
      fireEvent.click(button("Iniciar sessão"));
      expect(screen.getByRole("alert").textContent).toContain("de 1 a 1440");
      expect(minutes().value).toBe(value);
      expect(posts()).toHaveLength(0);
    },
  );

  it("duração recusada pela API mostra a mesma mensagem", async () => {
    mockSessions(() => json({ error: "invalid_request" }, 400));
    render(<TopicDetail slug="neural-networks" />);
    await openForm(fromActivity);
    fireEvent.click(button("Iniciar sessão"));
    expect((await screen.findByRole("alert")).textContent).toContain("de 1 a 1440");
  });

  it("na lista, só um formulário fica aberto por vez, e cancelar não cria sessão", async () => {
    mockSessions(() => json({ id: "nova" }, 201));
    render(<TopicDetail slug="neural-networks" />);
    await openForm(fromActivity);
    expect(button("Iniciar Study Session: Assistir à série").disabled).toBe(true);
    expect(button("Nova Activity").disabled).toBe(true);
    fireEvent.click(button("Cancelar"));
    expect(screen.queryByRole("form")).toBeNull();
    expect(button("Iniciar Study Session: Assistir à série").disabled).toBe(false);
    expect(posts()).toHaveLength(0);
  });

  it("sessão ativa criada com o formulário aberto: avisa que o valor não se aplica a ela", async () => {
    mockSessions(() => json({ error: "session_already_in_progress" }, 409));
    render(<TopicDetail slug="neural-networks" />);
    await openForm(fromActivity);
    mockSessions(
      () => json({ error: "session_already_in_progress" }, 409),
      () => json({ id: "ativa" }),
    );
    fireEvent.click(button("Iniciar sessão"));
    expect((await screen.findByRole("alert")).textContent).toContain("não se aplica a ela");
    expect(router.push).not.toHaveBeenCalled();
    fireEvent.click(button("Ir para a sessão atual"));
    expect(router.push).toHaveBeenCalledExactlyOnceWith("/session/ativa");
  });

  it("com sessão ativa, leva a ela sem pedir a duração", async () => {
    mockSessions(
      () => json({ error: "session_already_in_progress" }, 409),
      () => json({ id: "ativa" }),
    );
    render(<TopicDetail slug="neural-networks" />);
    fireEvent.click(await screen.findByRole("button", { name: fromActivity }));
    await waitFor(() => expect(router.push).toHaveBeenCalledExactlyOnceWith("/session/ativa"));
    expect(screen.queryByRole("form")).toBeNull();
    expect(posts()).toHaveLength(0);
  });

  it("não envia de novo enquanto a sessão está sendo criada", async () => {
    let answer: (response: Response) => void = () => {};
    mockSessions(() => json({}));
    render(<TopicDetail slug="neural-networks" />);
    await openForm(fromTopic);
    fetchMock.mockImplementationOnce(() => new Promise((resolve) => (answer = resolve)));
    fireEvent.click(button("Iniciar sessão"));
    await waitFor(() => expect(button("Iniciar sessão").disabled).toBe(true));
    answer(json({ id: "nova" }, 201));
    await waitFor(() => expect(screen.queryByRole("form")).toBeNull());
    expect(router.push).toHaveBeenCalledOnce();
  });

  it.each([
    [500, "Tente de novo"],
    [401, "não está mais conectado"],
    [400, "não existe mais"],
    // A sessão ativa terminou entre o conflito e a busca por ela.
    [409, "Tente de novo"],
  ])("HTTP %i avisa e continua na página", async (status, message) => {
    mockSessions(() => json({}, status));
    render(<TopicDetail slug="neural-networks" />);
    await openForm(fromTopic);
    fireEvent.click(button("Iniciar sessão"));
    expect((await screen.findByRole("alert")).textContent).toContain(message);
    await waitFor(() => expect(button("Iniciar sessão").disabled).toBe(false));
    expect(router.push).not.toHaveBeenCalled();
  });
});

describe("status dos recursos", () => {
  const select = (title: string) =>
    screen.getByRole<HTMLSelectElement>("combobox", { name: `Status de ${title}` });
  const choose = (title: string, value: string) =>
    fireEvent.change(select(title), { target: { value } });
  const saves = () => fetchMock.mock.calls.filter(([, init]) => init?.method === "PUT");

  const read = async (path: Parameters<typeof fetch>[0]) =>
    json(String(path).endsWith("/activities") ? activities : topic);

  /** Deixa cada PUT pendente até o teste responder, na ordem em que foram enviados. */
  function holdSaves() {
    const pending: ((response: Response) => void)[] = [];
    fetchMock.mockImplementation((path, init) =>
      init?.method === "PUT"
        ? new Promise((resolve) => pending.push(resolve))
        : read(path),
    );
    return async (index: number, response: Response) => {
      await waitFor(() => expect(pending.length).toBeGreaterThan(index));
      await act(async () => pending[index](response));
    };
  }

  async function open() {
    render(<TopicDetail slug="neural-networks" />);
    await screen.findByText("Redes neurais");
    await screen.findByText("0 de 2 concluídas");
  }

  it("mostra o status que veio da API em cada recurso", async () => {
    await open();
    expect(select("3Blue1Brown").value).toBe("not_started");
    expect(select("Projeto próprio").value).toBe("in_progress");
  });

  it("muda na hora, grava só o recurso e não mexe no progresso do Topic", async () => {
    const respond = holdSaves();
    await open();
    choose("3Blue1Brown", "done");
    expect(select("3Blue1Brown").value).toBe("done");
    await respond(0, json({ status: "done" }));
    expect(select("3Blue1Brown").value).toBe("done");
    expect(select("Projeto próprio").value).toBe("in_progress");
    expect(saves()).toHaveLength(1);
    const [path, init] = saves()[0];
    expect(path).toBe("/api/resources/1/status");
    expect(init?.body).toBe(JSON.stringify({ status: "done" }));
    expect(screen.getByRole("status").textContent).toBe("Não iniciado");
  });

  it.each([
    [500, "Tente de novo"],
    [401, "sessão terminou"],
    [404, "recurso não existe mais"],
  ])("HTTP %i reverte o controle e avisa no recurso", async (status, message) => {
    const respond = holdSaves();
    await open();
    choose("Projeto próprio", "done");
    expect(select("Projeto próprio").value).toBe("done");
    await respond(0, json({}, status));
    const [, practice] = region("Recursos").getAllByRole("listitem");
    expect(within(practice).getByRole("alert").textContent).toContain(message);
    expect(select("Projeto próprio").value).toBe("in_progress");
  });

  it("sem resposta da API também reverte, e a próxima tentativa limpa o erro", async () => {
    await open();
    fetchMock.mockRejectedValueOnce(new TypeError("Failed to fetch"));
    choose("3Blue1Brown", "done");
    expect(await screen.findByRole("alert")).toBeTruthy();
    expect(select("3Blue1Brown").value).toBe("not_started");
    fetchMock.mockResolvedValueOnce(json({ status: "done" }));
    choose("3Blue1Brown", "done");
    expect(screen.queryByRole("alert")).toBeNull();
    await waitFor(() => expect(saves()).toHaveLength(2));
    expect(select("3Blue1Brown").value).toBe("done");
  });

  it("escolhas seguidas não se cruzam: uma requisição por vez, e só a última espera", async () => {
    const respond = holdSaves();
    await open();
    choose("3Blue1Brown", "in_progress");
    choose("3Blue1Brown", "done");
    choose("3Blue1Brown", "not_started");
    choose("3Blue1Brown", "done");
    expect(saves()).toHaveLength(1);
    await respond(0, json({ status: "in_progress" }));
    expect(select("3Blue1Brown").value).toBe("done");
    await respond(1, json({ status: "done" }));
    expect(select("3Blue1Brown").value).toBe("done");
    expect(saves().map(([, init]) => init?.body)).toEqual([
      JSON.stringify({ status: "in_progress" }),
      JSON.stringify({ status: "done" }),
    ]);
  });

  it("se a última escolha falha, volta para a última que o servidor confirmou", async () => {
    const respond = holdSaves();
    await open();
    choose("3Blue1Brown", "in_progress");
    choose("3Blue1Brown", "done");
    await respond(0, json({ status: "in_progress" }));
    await respond(1, json({}, 500));
    expect(select("3Blue1Brown").value).toBe("in_progress");
    expect(screen.getByRole("alert")).toBeTruthy();
  });

  it("gravações simultâneas de recurso e de progresso não desfazem uma à outra", async () => {
    const respond = holdSaves();
    await open();
    fireEvent.click(button("Marcar como iniciado"));
    choose("3Blue1Brown", "done");
    await respond(1, json({ status: "done" }));
    await respond(0, json({ status: "in_progress", startedAt: null, completedAt: null }));
    expect(select("3Blue1Brown").value).toBe("done");
    expect(screen.getByRole("status").textContent).toBe("Em andamento");
  });

  it("releitura feita antes da gravação não traz o status antigo de volta", async () => {
    const page = (mode: "visible" | "hidden") => (
      <ReactActivity mode={mode}>
        <TopicDetail slug="neural-networks" />
      </ReactActivity>
    );
    const { rerender } = render(page("visible"));
    await screen.findByText("Redes neurais");
    // Ao voltar para a página, o Topic é lido de novo.
    let respondRead!: (response: Response) => void;
    fetchMock.mockImplementation((path, init) => {
      if (init?.method === "PUT") return Promise.resolve(json({ status: "done" }));
      if (String(path).endsWith("/activities")) return read(path);
      return new Promise((resolve) => (respondRead = resolve));
    });
    rerender(page("hidden"));
    rerender(page("visible"));
    await waitFor(() => expect(respondRead).toBeTruthy());
    await act(async () => choose("3Blue1Brown", "done"));
    await act(async () => respondRead(json({ ...topic, title: "Redes neurais II" })));
    expect(screen.getByText("Redes neurais II")).toBeTruthy();
    expect(select("3Blue1Brown").value).toBe("done");
  });
});
