// Um dia do plano é uma data de calendário (AAAA-MM-DD), sem hora nem fuso. As contas são
// feitas em UTC para nunca mudar de dia. Só `todayIn` depende do fuso, e é o do usuário.

/** Se o texto é uma data que existe e que a API aceita. */
export function isDay(text: string): boolean {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(text) || text < "0001") return false;
  const date = new Date(text);
  return !Number.isNaN(date.getTime()) && toDay(date) === text;
}

export function addDays(day: string, amount: number): string {
  const date = new Date(day);
  date.setUTCDate(date.getUTCDate() + amount);
  return toDay(date);
}

/**
 * Os dias, de segunda a domingo, da semana que contém o dado. São menos de sete só na última
 * semana de 9999, onde acabam as datas aceitas.
 */
export function weekOf(day: string): string[] {
  const sinceMonday = (new Date(day).getUTCDay() + 6) % 7;
  return Array.from({ length: 7 }, (_, index) => addDays(day, index - sinceMonday)).filter(isDay);
}

/** O dia de hoje no fuso IANA dado, que pode não ser o do navegador nem UTC. */
export function todayIn(timeZone: string, now: Date = new Date()): string {
  const parts = new Intl.DateTimeFormat("en-US", {
    timeZone,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(now);
  const value = (type: string) => parts.find((part) => part.type === type)?.value;
  return `${value("year")}-${value("month")}-${value("day")}`;
}

/** Ex.: "quarta-feira, 23 de dezembro de 2026". */
export function formatDay(day: string): string {
  return new Intl.DateTimeFormat("pt-BR", { dateStyle: "full", timeZone: "UTC" }).format(
    new Date(day),
  );
}

/** Ex.: "21 – 27 de dezembro de 2026". Recebe os dias de `weekOf`. */
export function formatWeek(days: string[]): string {
  return new Intl.DateTimeFormat("pt-BR", { dateStyle: "long", timeZone: "UTC" }).formatRange(
    new Date(days[0]),
    new Date(days[days.length - 1]),
  );
}

function toDay(date: Date): string {
  return date.toISOString().slice(0, 10);
}
