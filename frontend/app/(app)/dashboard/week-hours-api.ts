/** Tempo das Study Sessions concluídas na semana corrente do usuário, de segunda a domingo no fuso dele. */
export type WeekHours = {
  /** Segunda-feira, AAAA-MM-DD. */
  weekStart: string;
  /** Domingo, AAAA-MM-DD. */
  weekEnd: string;
  totalSeconds: number;
  technicalSeconds: number;
  englishSeconds: number;
};

/** Lança em qualquer falha. */
export async function fetchWeekHours(signal?: AbortSignal): Promise<WeekHours> {
  const response = await fetch("/api/sessions/current-week", { cache: "no-store", signal });
  if (!response.ok) throw new Error(`/api/sessions/current-week respondeu HTTP ${response.status}`);
  return (await response.json()) as WeekHours;
}
