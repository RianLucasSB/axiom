import { cleanup, fireEvent, render, screen, within } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { fetchTrackProgress, type TrackProgress } from "./track-progress-api";
import { TrackProgressCard } from "./track-progress-card";

vi.mock("./track-progress-api");

const track = (values: Partial<TrackProgress>): TrackProgress => ({
  id: 1,
  slug: "ai-foundations",
  title: "AI Foundations",
  kind: "TECHNICAL",
  doneTopics: 0,
  totalTopics: 3,
  ...values,
});

const english = track({ id: 2, slug: "english", title: "English Track", kind: "ENGLISH" });

afterEach(() => {
  cleanup();
  vi.resetAllMocks();
});

const bar = async (name: string) => screen.findByRole("progressbar", { name });

it.each([
  { doneTopics: 0, totalTopics: 3, percent: 0, text: "0%, 0 de 3 Topics" },
  { doneTopics: 2, totalTopics: 3, percent: 66, text: "66%, 2 de 3 Topics" },
  { doneTopics: 299, totalTopics: 300, percent: 99, text: "99%, 299 de 300 Topics" },
  { doneTopics: 1, totalTopics: 1, percent: 100, text: "100%, 1 de 1 Topic" },
  { doneTopics: 0, totalTopics: 0, percent: 0, text: "0%, 0 de 0 Topics" },
])("$doneTopics de $totalTopics é $percent%", async ({ percent, text, ...counts }) => {
  vi.mocked(fetchTrackProgress).mockResolvedValue([track(counts)]);
  render(<TrackProgressCard />);
  const element = await bar("AI Foundations");
  expect(element.getAttribute("aria-valuenow")).toBe(String(percent));
  expect(element.getAttribute("aria-valuetext")).toBe(text);
  expect((element.firstElementChild as HTMLElement).style.width).toBe(`${percent}%`);
  expect(screen.getByRole("listitem").textContent).toContain(`${percent}%`);
});

it("o Inglês fica em um grupo separado das trilhas técnicas", async () => {
  vi.mocked(fetchTrackProgress).mockResolvedValue([track({}), english]);
  render(<TrackProgressCard />);
  const group = (name: string) =>
    within(screen.getByRole("heading", { name }).parentElement as HTMLElement);
  await bar("English Track");
  expect(group("Trilhas técnicas").getAllByRole("progressbar")).toHaveLength(1);
  expect(group("Inglês").getByRole("progressbar", { name: "English Track" })).toBeTruthy();
});

it("sem currículo importado mostra o estado vazio", async () => {
  vi.mocked(fetchTrackProgress).mockResolvedValue([]);
  render(<TrackProgressCard />);
  expect(await screen.findByText("O currículo ainda não foi importado.")).toBeTruthy();
  expect(screen.queryByRole("progressbar")).toBeNull();
});

it("falha ao carregar mostra erro, não 0%, e permite tentar de novo", async () => {
  vi.mocked(fetchTrackProgress)
    .mockRejectedValueOnce(new Error("HTTP 500"))
    .mockResolvedValue([track({ doneTopics: 3 })]);
  render(<TrackProgressCard />);
  expect((await screen.findByRole("alert")).textContent).toContain("carregar o progresso");
  expect(screen.queryByRole("progressbar")).toBeNull();
  fireEvent.click(screen.getByRole("button", { name: "Tentar de novo" }));
  expect((await bar("AI Foundations")).getAttribute("aria-valuenow")).toBe("100");
});
