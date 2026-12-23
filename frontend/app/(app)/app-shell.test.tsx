import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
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
    ["/roadmap", "Roadmap"],
    ["/topics/qualquer-topico", "Topic Detail"],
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
