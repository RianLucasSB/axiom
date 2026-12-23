import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { fetchRecentSessions, type RecentSession } from "./recent-sessions-api";
import { RecentSessionsCard } from "./recent-sessions-card";

vi.mock("./recent-sessions-api");

const session = (values: Partial<RecentSession>): RecentSession => ({
  id: "1",
  topicSlug: "neural-networks",
  topicTitle: "Redes neurais",
  activityTitle: "3Blue1Brown",
  endedOn: "2026-12-23",
  plannedDurationMinutes: 60,
  actualDurationMinutes: 45,
  ...values,
});

afterEach(() => {
  cleanup();
  vi.resetAllMocks();
});

const duration = (item: HTMLElement, name: string) =>
  within(item).getByText(name).nextElementSibling?.textContent;

it("mostra Topic, Activity, data, planejado e realizado", async () => {
  vi.mocked(fetchRecentSessions).mockResolvedValue([session({})]);
  render(<RecentSessionsCard />);
  const item = await screen.findByRole("listitem");
  const link = within(item).getByRole("link", { name: "Redes neurais" });
  expect(link.getAttribute("href")).toBe("/topics/neural-networks");
  expect(within(item).getByText("Activity: 3Blue1Brown")).toBeTruthy();
  expect(within(item).getByText("23/12/2026")).toBeTruthy();
  expect([duration(item, "Planejado"), duration(item, "Realizado")]).toEqual(["1 h", "45 min"]);
});

it("sem planejado diz isso em texto, e sem Activity não mostra a linha dela", async () => {
  vi.mocked(fetchRecentSessions).mockResolvedValue([
    session({ activityTitle: null, plannedDurationMinutes: null, actualDurationMinutes: 0 }),
  ]);
  render(<RecentSessionsCard />);
  const item = await screen.findByRole("listitem");
  expect(duration(item, "Planejado")).toBe("Sem duração planejada");
  expect(duration(item, "Realizado")).toBe("menos de 1 min");
  expect(within(item).queryByText(/Activity/)).toBeNull();
});

it("mantém a ordem recebida", async () => {
  vi.mocked(fetchRecentSessions).mockResolvedValue([
    session({ id: "2", topicTitle: "Nova" }),
    session({ id: "1", topicTitle: "Antiga" }),
  ]);
  render(<RecentSessionsCard />);
  await screen.findAllByRole("listitem");
  expect(screen.getAllByRole("link").map((link) => link.textContent)).toEqual(["Nova", "Antiga"]);
});

it("sem sessões mostra o estado vazio", async () => {
  vi.mocked(fetchRecentSessions).mockResolvedValue([]);
  render(<RecentSessionsCard />);
  expect(await screen.findByText(/Nenhuma sessão concluída ainda/)).toBeTruthy();
  expect(screen.queryByRole("list")).toBeNull();
});

it("falha ao carregar mostra erro, não o estado vazio, e permite tentar de novo", async () => {
  vi.mocked(fetchRecentSessions)
    .mockRejectedValueOnce(new Error("HTTP 500"))
    .mockResolvedValue([session({})]);
  render(<RecentSessionsCard />);
  expect((await screen.findByRole("alert")).textContent).toContain("sessões recentes");
  expect(screen.queryByText(/Nenhuma sessão/)).toBeNull();
  fireEvent.click(screen.getByRole("button", { name: "Tentar de novo" }));
  expect(await screen.findByRole("listitem")).toBeTruthy();
});
