import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import { fetchWeekHours, type WeekHours } from "./week-hours-api";
import { WeekHoursCard } from "./week-hours-card";

vi.mock("./week-hours-api");

const week = (values: Partial<WeekHours>): WeekHours => ({
  weekStart: "2026-12-28",
  weekEnd: "2027-01-03",
  totalSeconds: 0,
  technicalSeconds: 0,
  englishSeconds: 0,
  ...values,
});

afterEach(() => {
  cleanup();
  vi.resetAllMocks();
});

it.each([
  [59, "menos de 1min"],
  [60, "1min"],
  [3599, "59min"],
  [3600, "1h"],
  [19_859, "5h 30min"],
  [360_000, "100h"],
])("%i segundos aparecem como %s", async (totalSeconds, text) => {
  vi.mocked(fetchWeekHours).mockResolvedValue(
    week({ totalSeconds, technicalSeconds: totalSeconds }),
  );
  render(<WeekHoursCard />);
  expect(await screen.findByText(text, { selector: "p" })).toBeTruthy();
});

it("semana sem sessões mostra 0h uma vez só, e o período", async () => {
  vi.mocked(fetchWeekHours).mockResolvedValue(week({}));
  render(<WeekHoursCard />);
  expect(await screen.findAllByText("0h")).toHaveLength(1);
  expect(screen.getByText(/segunda 28\/12 a domingo 03\/01/)).toBeTruthy();
});

it.each([
  { technicalSeconds: 3600, englishSeconds: 1800, total: "1h 30min", texts: ["1h", "30min"] },
  { technicalSeconds: 1830, englishSeconds: 1830, total: "1h 1min", texts: ["30min", "31min"] },
  { technicalSeconds: 3600, englishSeconds: 0, total: "1h", texts: ["1h", "0h"] },
  { technicalSeconds: 3600, englishSeconds: 20, total: "1h", texts: ["1h", "menos de 1min"] },
])("o Inglês aparece à parte e as partes fecham com o total: $total", async ({ total, texts, ...parts }) => {
  const totalSeconds = parts.technicalSeconds + parts.englishSeconds;
  vi.mocked(fetchWeekHours).mockResolvedValue(week({ totalSeconds, ...parts }));
  render(<WeekHoursCard />);
  expect(await screen.findByText(total, { selector: "p" })).toBeTruthy();
  const part = (name: string) => screen.getByText(name).nextElementSibling?.textContent;
  expect([part("Trilhas técnicas"), part("Inglês")]).toEqual(texts);
});

it("falha ao carregar mostra erro, não 0h, e permite tentar de novo", async () => {
  vi.mocked(fetchWeekHours)
    .mockRejectedValueOnce(new Error("HTTP 500"))
    .mockResolvedValue(week({ totalSeconds: 3600, technicalSeconds: 3600 }));
  render(<WeekHoursCard />);
  expect((await screen.findByRole("alert")).textContent).toContain("carregar as horas");
  expect(screen.queryByText("0h")).toBeNull();
  fireEvent.click(screen.getByRole("button", { name: "Tentar de novo" }));
  expect(await screen.findByText("1h", { selector: "p" })).toBeTruthy();
});
