export type Difficulty = "FOUNDATIONAL" | "INTERMEDIATE" | "ADVANCED";

export type Topic = {
  id: number;
  slug: string;
  title: string;
  difficulty: Difficulty;
  estimatedHours: number;
};

export type Module = { id: number; slug: string; title: string; topics: Topic[] };

export type Skill = {
  id: number;
  slug: string;
  title: string;
  description: string;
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
