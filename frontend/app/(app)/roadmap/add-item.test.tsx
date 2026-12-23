import { cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { send } from "../../api";
import { fetchCurriculumTree, type LearningTrack } from "./curriculum-api";
import { Roadmap } from "./roadmap";

vi.mock("./curriculum-api");
vi.mock("../../api");

function tree(): LearningTrack[] {
  return [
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
          description: null,
          modules: [{ id: 1, slug: "redes", title: "Redes", topics: [] }],
        },
      ],
    },
  ];
}

const reply = (status: number, body: object = {}) =>
  vi.mocked(send).mockResolvedValueOnce(new Response(JSON.stringify(body), { status }));

beforeEach(() => {
  vi.mocked(fetchCurriculumTree).mockResolvedValue(tree());
});

afterEach(() => {
  cleanup();
  vi.resetAllMocks();
});

// As Skills começam fechadas, então o conteúdo delas é consultado com `hidden`.
async function openForm(name: string) {
  fireEvent.click(await screen.findByRole("button", { name, hidden: true }));
  return within(screen.getByRole("form", { name, hidden: true }));
}

type Form = Awaited<ReturnType<typeof openForm>>;
const type = (form: Form, label: string, value: string) =>
  fireEvent.change(form.getByLabelText(label), { target: { value } });
const submit = (form: Form) =>
  fireEvent.click(form.getByRole("button", { name: /^Criar/, hidden: true }));
const field = (form: Form, label: string) => form.getByLabelText<HTMLInputElement>(label);
const errorOf = (input: HTMLInputElement) =>
  document.getElementById(input.getAttribute("aria-describedby")?.split(" ")[0] ?? "")?.textContent;

const ADD_SKILL = "Adicionar Skill em AI Foundations";
const ADD_MODULE = "Adicionar Module em ML";
const ADD_TOPIC = "Adicionar Topic em Redes";

describe("criar", () => {
  it("Skill: grava, aparece na árvore sem recarregar e não fecha os nós abertos", async () => {
    render(<Roadmap />);
    const form = await openForm(ADD_SKILL);
    const opened = screen.getByText("ML").closest("details")!;
    opened.open = true;
    type(form, "Título", " Visão Computacional ");
    expect(field(form, "Slug").value).toBe("visao-computacional");

    const updated = tree();
    updated[0].skills.push({
      id: 2,
      slug: "visao-computacional",
      title: "Visão Computacional",
      description: null,
      modules: [],
    });
    vi.mocked(fetchCurriculumTree).mockResolvedValue(updated);
    reply(201);
    submit(form);

    expect(await screen.findByText("Visão Computacional")).toBeTruthy();
    expect(send).toHaveBeenCalledWith("POST", "/api/skills", {
      learningTrackSlug: "ai",
      slug: "visao-computacional",
      title: "Visão Computacional",
      description: null,
    });
    expect(screen.getByText("ML").closest("details")).toBe(opened);
    expect(opened.open).toBe(true);
    const button = await screen.findByRole("button", { name: ADD_SKILL });
    expect(document.activeElement).toBe(button);
  });

  it("Module: vai para a Skill certa, com o slug editado pelo usuário", async () => {
    render(<Roadmap />);
    const form = await openForm(ADD_MODULE);
    type(form, "Slug", "meu-slug");
    type(form, "Título", "Otimização");
    expect(field(form, "Slug").value).toBe("meu-slug");
    reply(201);
    submit(form);
    await waitFor(() =>
      expect(send).toHaveBeenCalledWith("POST", "/api/modules", {
        skillSlug: "ml",
        slug: "meu-slug",
        title: "Otimização",
      }),
    );
  });

  it("Topic: envia dificuldade e duração como número", async () => {
    render(<Roadmap />);
    const form = await openForm(ADD_TOPIC);
    type(form, "Título", "Backprop");
    type(form, "Dificuldade", "ADVANCED");
    type(form, "Duração estimada (horas)", "4");
    reply(201);
    submit(form);
    await waitFor(() =>
      expect(send).toHaveBeenCalledWith("POST", "/api/topics", {
        moduleSlug: "redes",
        slug: "backprop",
        title: "Backprop",
        difficulty: "ADVANCED",
        estimatedHours: 4,
      }),
    );
  });

  it("se a árvore não puder ser atualizada, avisa que o item foi criado e não o cria de novo", async () => {
    render(<Roadmap />);
    const form = await openForm(ADD_MODULE);
    type(form, "Título", "Otimização");
    reply(201);
    vi.mocked(fetchCurriculumTree).mockRejectedValueOnce(new Error("HTTP 500"));
    submit(form);
    expect((await screen.findByRole("alert", { hidden: true })).textContent).toContain(
      "O item foi criado",
    );
    expect(screen.getByText("ML")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Atualizar árvore", hidden: true }));
    await screen.findByRole("button", { name: ADD_MODULE, hidden: true });
    expect(send).toHaveBeenCalledTimes(1);
  });

  it("Cancelar fecha sem gravar", async () => {
    render(<Roadmap />);
    const form = await openForm(ADD_SKILL);
    fireEvent.click(form.getByRole("button", { name: "Cancelar" }));
    expect(screen.queryByRole("form")).toBeNull();
    expect(send).not.toHaveBeenCalled();
  });
});

describe("validação", () => {
  it("campos vazios mostram o erro em cada um, com foco no primeiro, sem chamar a API", async () => {
    render(<Roadmap />);
    const form = await openForm(ADD_TOPIC);
    type(form, "Título", "   ");
    submit(form);
    expect(errorOf(field(form, "Título"))).toBe("Informe um título.");
    expect(errorOf(field(form, "Slug"))).toBe("Informe um slug.");
    expect(errorOf(field(form, "Duração estimada (horas)"))).toContain("de 1 a 1000");
    expect(field(form, "Título").getAttribute("aria-invalid")).toBe("true");
    expect(document.activeElement).toBe(field(form, "Título"));
    expect(send).not.toHaveBeenCalled();
  });

  it.each(["0", "1.5", "1001"])("recusa a duração %s", async (hours) => {
    render(<Roadmap />);
    const form = await openForm(ADD_TOPIC);
    type(form, "Título", "Backprop");
    type(form, "Duração estimada (horas)", hours);
    submit(form);
    expect(errorOf(field(form, "Duração estimada (horas)"))).toContain("de 1 a 1000");
    expect(send).not.toHaveBeenCalled();
  });

  it("recusa slug fora do formato", async () => {
    render(<Roadmap />);
    const form = await openForm(ADD_MODULE);
    type(form, "Título", "Otimização");
    type(form, "Slug", "Com Espaço");
    submit(form);
    expect(errorOf(field(form, "Slug"))).toContain("letras minúsculas");
    expect(send).not.toHaveBeenCalled();
  });

  it("slug já usado aparece no campo, e o que foi digitado continua lá", async () => {
    render(<Roadmap />);
    const form = await openForm(ADD_MODULE);
    type(form, "Título", "Redes");
    reply(409, { error: "slug_taken" });
    submit(form);
    await waitFor(() =>
      expect(errorOf(field(form, "Slug"))).toContain("já está em uso por outro Module"),
    );
    expect(field(form, "Título").value).toBe("Redes");
  });

  it.each([
    [400, "invalid_skill", "não existe mais"],
    [401, "unauthenticated", "sessão terminou"],
    [500, "qualquer", "Tente de novo"],
  ])("erro %i %s aparece no formulário, que continua aberto", async (status, error, message) => {
    render(<Roadmap />);
    const form = await openForm(ADD_MODULE);
    type(form, "Título", "Otimização");
    reply(status, { error });
    submit(form);
    expect((await form.findByRole("alert", { hidden: true })).textContent).toContain(message);
  });
});
