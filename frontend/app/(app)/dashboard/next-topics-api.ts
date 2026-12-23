export type NextActivity = { id: number; title: string; estimatedDurationMinutes: number };

/** Topic sugerido e o que explica a sugestão. É progresso de conteúdo; não diz nada sobre Mastery. */
export type NextTopic = {
  trackKind: "TECHNICAL" | "ENGLISH";
  trackTitle: string;
  slug: string;
  title: string;
  inProgress: boolean;
  /** Títulos dos pré-requisitos diretos, todos concluídos. */
  satisfiedPrerequisites: string[];
  /** Só as ainda não concluídas. */
  activities: NextActivity[];
};

/** No máximo um Topic das trilhas técnicas e um do Inglês. Lança em qualquer falha. */
export async function fetchNextTopics(signal?: AbortSignal): Promise<NextTopic[]> {
  const response = await fetch("/api/activities/next", { cache: "no-store", signal });
  if (!response.ok) {
    // Sem ler o corpo, o navegador mantém a requisição aberta mesmo depois da resposta.
    await response.text();
    throw new Error(`/api/activities/next respondeu HTTP ${response.status}`);
  }
  return ((await response.json()) as { topics: NextTopic[] }).topics;
}
