export type RecentSession = {
  id: string;
  topicSlug: string;
  topicTitle: string;
  /** Nulo quando a sessão começou do Topic ou quando o usuário removeu a Activity. */
  activityTitle: string | null;
  /** Dia em que a sessão terminou, no fuso do usuário, AAAA-MM-DD. */
  endedOn: string;
  plannedDurationMinutes: number | null;
  /** Sem as pausas. */
  actualDurationMinutes: number;
};

/** Últimas sessões concluídas, da mais recente para a mais antiga; o servidor limita. Lança em qualquer falha. */
export async function fetchRecentSessions(signal?: AbortSignal): Promise<RecentSession[]> {
  const response = await fetch("/api/sessions/recent", { cache: "no-store", signal });
  if (!response.ok) {
    // Sem ler o corpo, o navegador mantém a requisição aberta mesmo depois da resposta.
    await response.text();
    throw new Error(`/api/sessions/recent respondeu HTTP ${response.status}`);
  }
  return ((await response.json()) as { sessions: RecentSession[] }).sessions;
}
