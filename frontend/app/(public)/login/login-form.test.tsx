import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { fetchGoogleEnabled, login } from "../../auth";
import { LoginForm } from "./login-form";

const router = vi.hoisted(() => ({ replace: vi.fn() }));

vi.mock("next/navigation", () => ({
  useRouter: () => router,
  useSearchParams: () => new URLSearchParams(),
}));
vi.mock("../../auth");

afterEach(cleanup);

it("depois de entrar, limpa a senha e libera o botão para um próximo login", async () => {
  vi.mocked(fetchGoogleEnabled).mockResolvedValue(false);
  vi.mocked(login).mockResolvedValue({
    kind: "ok",
    user: {
      id: "1",
      email: "ada@example.com",
      name: "Ada",
      authMethods: [],
      timezone: "UTC",
      onboardingRequired: false,
    },
  });
  render(<LoginForm />);
  const password = screen.getByLabelText<HTMLInputElement>("Senha");
  fireEvent.change(screen.getByLabelText("E-mail"), { target: { value: "ada@example.com" } });
  fireEvent.change(password, { target: { value: "uma senha qualquer" } });
  fireEvent.click(screen.getByRole("button", { name: "Entrar" }));

  await waitFor(() => expect(router.replace).toHaveBeenCalledWith("/"));
  expect(login).toHaveBeenCalledWith("ada@example.com", "uma senha qualquer");
  expect(password.value).toBe("");
  const button = await screen.findByRole<HTMLButtonElement>("button", { name: "Entrar" });
  expect(button.disabled).toBe(false);
});
