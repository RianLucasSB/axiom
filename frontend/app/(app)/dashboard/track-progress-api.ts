/** Progresso de conteúdo do usuário em um Learning Track. Não diz nada sobre Mastery. */
export type TrackProgress = {
  id: number;
  slug: string;
  title: string;
  kind: "TECHNICAL" | "ENGLISH";
  doneTopics: number;
  totalTopics: number;
};

/** Learning Tracks na ordem do currículo. Lança em qualquer falha. */
export async function fetchTrackProgress(signal?: AbortSignal): Promise<TrackProgress[]> {
  const response = await fetch("/api/curriculum/progress", { cache: "no-store", signal });
  if (!response.ok) throw new Error(`/api/curriculum/progress respondeu HTTP ${response.status}`);
  return ((await response.json()) as { tracks: TrackProgress[] }).tracks;
}
