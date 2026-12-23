export type Difficulty = "FOUNDATIONAL" | "INTERMEDIATE" | "ADVANCED";

/** Progresso de conteúdo do usuário no Topic; não é Mastery. */
export type TopicStatus = "not_started" | "in_progress" | "done";

export type Prerequisite = { id: number; slug: string; title: string; status: TopicStatus };

export type Topic = {
  id: number;
  slug: string;
  title: string;
  difficulty: Difficulty;
  estimatedHours: number;
  status: TopicStatus;
  /** Só os diretos. */
  prerequisites: Prerequisite[];
};

export type Module = { id: number; slug: string; title: string; topics: Topic[] };

export type Skill = {
  id: number;
  slug: string;
  title: string;
  description: string | null;
  modules: Module[];
};

export type LearningTrack = {
  id: number;
  slug: string;
  title: string;
  kind: "TECHNICAL" | "ENGLISH";
  skills: Skill[];
};

/** Learning Tracks com toda a hierarquia, na ordem do currículo. Lança em qualquer falha. */
export async function fetchCurriculumTree(signal?: AbortSignal): Promise<LearningTrack[]> {
  const path = "/api/curriculum/tree";
  const response = await fetch(path, { cache: "no-store", signal });
  if (!response.ok) throw new Error(`${path} respondeu HTTP ${response.status}`);
  return ((await response.json()) as { tracks: LearningTrack[] }).tracks;
}
