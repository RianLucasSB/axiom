import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { discardDrafts } from "@/components/study-notes";
import { useStudyNoteDraft } from "@/components/study-notes/drafts";
import { fetchCurrentUser, logout } from "../auth";
import { AppShell } from "./app-shell";

const navigation = vi.hoisted(() => ({
  pathname: "/dashboard",
  router: { replace: vi.fn() },
}));

vi.mock("next/navigation", () => ({
  usePathname: () => navigation.pathname,
  useRouter: () => navigation.router,
}));
vi.mock("../auth");

const user = {
  id: "1",
  email: "ada@example.com",
  name: "Ada",
  authMethods: ["password"],
  timezone: "UTC",
  onboardingRequired: false,
};

const shell = (
  <AppShell>
    <p>conteúdo</p>
  </AppShell>
);

const contentVisible = () => screen.getByText("conteúdo").closest("[hidden]") === null;

beforeEach(() => {
  navigation.pathname = "/dashboard";
  vi.mocked(fetchCurrentUser).mockResolvedValue(user);
});

afterEach(() => {
  cleanup();
  vi.resetAllMocks();
});

describe("menu", () => {
  it.each([
    ["/dashboard", "Dashboard"],
    ["/plan", "Plano do dia"],
    ["/week", "Semana"],
    ["/roadmap", "Roadmap"],
    ["/session/42", "Study Session"],
    ["/goals", "Goals"],
  ])("em %s, só %s fica destacado", async (pathname, label) => {
    navigation.pathname = pathname;
    render(shell);
    await waitFor(() => expect(contentVisible()).toBe(true));
    const current = screen
      .getAllByRole("link")
      .filter((link) => link.getAttribute("aria-current") === "page");
    expect(current.map((link) => link.textContent)).toEqual([label]);
  });

  it("na página de um Topic, nenhum item fica destacado e nenhum aponta para um Topic", async () => {
    navigation.pathname = "/topics/qualquer-topico";
    render(shell);
    await waitFor(() => expect(contentVisible()).toBe(true));
    const links = screen.getAllByRole("link");
    expect(links.filter((link) => link.hasAttribute("aria-current"))).toEqual([]);
    expect(links.map((link) => link.getAttribute("href"))).toEqual([
      "/dashboard",
      "/plan",
      "/week",
      "/roadmap",
      "/session",
      "/goals",
    ]);
  });
});

describe("onboarding", () => {
  const newUser = { ...user, onboardingRequired: true };
  const at = (pathname: string) => {
    navigation.pathname = pathname;
    // Elemento novo: com o mesmo, o React não renderiza de novo.
    return (
      <AppShell>
        <p>conteúdo</p>
      </AppShell>
    );
  };

  it.each(["/dashboard", "/roadmap", "/topics/x", "/session/1", "/goals", "/onboarding-falso"])(
    "usuário novo em %s vai para o onboarding sem ver o conteúdo",
    async (pathname) => {
      vi.mocked(fetchCurrentUser).mockResolvedValue(newUser);
      render(at(pathname));
      await waitFor(() => expect(navigation.router.replace).toHaveBeenCalledWith("/onboarding"));
      expect(contentVisible()).toBe(false);
    },
  );

  it.each(["/onboarding", "/onboarding/goals"])(
    "em %s, usuário novo vê a página sem menu, sem novo redirecionamento, e pode sair",
    async (pathname) => {
      vi.mocked(fetchCurrentUser).mockResolvedValue(newUser);
      render(at(pathname));
      await waitFor(() => expect(contentVisible()).toBe(true));
      expect(screen.queryByRole("navigation")).toBeNull();
      expect(navigation.router.replace).not.toHaveBeenCalled();

      fireEvent.click(screen.getByRole("button", { name: "Sair" }));
      await waitFor(() => expect(navigation.router.replace).toHaveBeenCalledWith("/login"));
    },
  );

  it.each(["/dashboard", "/onboarding"])(
    "usuário com Evidence acessa %s normalmente",
    async (pathname) => {
      render(at(pathname));
      await waitFor(() => expect(contentVisible()).toBe(true));
      expect(screen.getByRole("navigation")).toBeTruthy();
      expect(navigation.router.replace).not.toHaveBeenCalled();
    },
  );

  it("quem acaba de concluir o onboarding entra no app sem ser mandado de volta", async () => {
    vi.mocked(fetchCurrentUser).mockResolvedValue(newUser);
    const { rerender } = render(at("/onboarding"));
    await waitFor(() => expect(contentVisible()).toBe(true));

    vi.mocked(fetchCurrentUser).mockResolvedValue(user);
    rerender(at("/dashboard"));
    expect(contentVisible()).toBe(false);
    await waitFor(() => expect(contentVisible()).toBe(true));
    expect(navigation.router.replace).not.toHaveBeenCalled();
  });

  it("falha ao verificar fora do onboarding mostra erro, não espera sem fim", async () => {
    vi.mocked(fetchCurrentUser).mockResolvedValue(newUser);
    const { rerender } = render(at("/onboarding"));
    await waitFor(() => expect(contentVisible()).toBe(true));

    vi.mocked(fetchCurrentUser).mockRejectedValue(new Error("HTTP 500"));
    rerender(at("/dashboard"));
    expect((await screen.findByRole("alert")).textContent).toContain("verificar a sessão");
    expect(contentVisible()).toBe(false);
  });
});

describe("sessão", () => {
  it("sem sessão válida, vai para o login sem mostrar o conteúdo", async () => {
    vi.mocked(fetchCurrentUser).mockResolvedValue(null);
    render(shell);
    await waitFor(() => expect(navigation.router.replace).toHaveBeenCalledWith("/login"));
    expect(contentVisible()).toBe(false);
  });

  it("sessão que vence durante o uso é percebida na navegação seguinte", async () => {
    const { rerender } = render(shell);
    await waitFor(() => expect(contentVisible()).toBe(true));

    vi.mocked(fetchCurrentUser).mockResolvedValue(null);
    navigation.pathname = "/goals";
    rerender(
      <AppShell>
        <p>conteúdo</p>
      </AppShell>,
    );
    await waitFor(() => expect(navigation.router.replace).toHaveBeenCalledWith("/login"));
    expect(contentVisible()).toBe(false);
  });

  it("falha ao verificar mostra erro e permite tentar de novo", async () => {
    vi.mocked(fetchCurrentUser).mockRejectedValueOnce(new Error("HTTP 500"));
    render(shell);
    expect((await screen.findByRole("alert")).textContent).toContain("verificar a sessão");
    expect(navigation.router.replace).not.toHaveBeenCalled();

    fireEvent.click(screen.getByRole("button", { name: "Tentar de novo" }));
    await waitFor(() => expect(contentVisible()).toBe(true));
  });

  it("sair encerra a sessão e volta para o login", async () => {
    render(shell);
    fireEvent.click(await screen.findByRole("button", { name: "Sair" }));
    await waitFor(() => expect(navigation.router.replace).toHaveBeenCalledWith("/login"));
    expect(logout).toHaveBeenCalledOnce();
  });

  it("falha ao sair mantém o usuário na página, com aviso", async () => {
    vi.mocked(logout).mockRejectedValue(new Error("HTTP 500"));
    render(shell);
    fireEvent.click(await screen.findByRole("button", { name: "Sair" }));
    expect((await screen.findByRole("alert")).textContent).toContain("Não foi possível sair");
    expect(navigation.router.replace).not.toHaveBeenCalled();
  });
});

describe("sair com nota não salva", () => {
  function Page() {
    const draft = useStudyNoteDraft({ topicSlug: "python" });
    return (
      <button type="button" onClick={() => draft.write({ type: "summary", content: "texto" })}>
        escrever
      </button>
    );
  }
  const page = () => (
    <AppShell>
      <Page />
    </AppShell>
  );
  const click = (name: string) => fireEvent.click(screen.getByRole("button", { name }));

  async function askToLeave() {
    const view = render(page());
    await screen.findByRole("button", { name: "Sair" });
    click("escrever");
    click("Sair");
    return view;
  }

  afterEach(() => discardDrafts(user.id));

  it("pergunta antes, e desistir mantém a sessão e o rascunho", async () => {
    await askToLeave();
    expect(logout).not.toHaveBeenCalled();
    const link = screen.getByRole("link", { name: "Ver nota do Topic python" });
    expect(link.getAttribute("href")).toBe("/topics/python");
    click("Continuar na conta");
    click("Sair");
    expect(screen.getByRole("group", { name: "Confirmar saída" })).toBeTruthy();
    expect(logout).not.toHaveBeenCalled();
  });

  it("falha ao sair não descarta o rascunho", async () => {
    vi.mocked(logout).mockRejectedValue(new Error("HTTP 500"));
    await askToLeave();
    click("Descartar e sair");
    await screen.findByRole("alert");
    click("Sair");
    expect(screen.getByRole("group", { name: "Confirmar saída" })).toBeTruthy();
  });

  it("confirmar descarta e sai", async () => {
    await askToLeave();
    click("Descartar e sair");
    await waitFor(() => expect(navigation.router.replace).toHaveBeenCalledWith("/login"));
    expect(window.dispatchEvent(new Event("beforeunload", { cancelable: true }))).toBe(true);
  });

  it("a pergunta aberta não passa para outro usuário", async () => {
    const { rerender } = await askToLeave();
    vi.mocked(fetchCurrentUser).mockResolvedValue({ ...user, id: "2", name: "Bia" });
    navigation.pathname = "/plan";
    rerender(page());
    await screen.findByText("Bia");
    expect(screen.queryByRole("group", { name: "Confirmar saída" })).toBeNull();
    expect(screen.queryByRole("link", { name: /Ver nota/ })).toBeNull();
  });
});
