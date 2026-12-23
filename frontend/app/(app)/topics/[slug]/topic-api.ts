import { send } from "../../../api";
import type { Difficulty, Prerequisite, TopicStatus } from "../../roadmap/curriculum-api";

export type { Difficulty, Prerequisite, TopicStatus };
export type ResourceType = "COURSE" | "BOOK" | "VIDEO" | "ARTICLE" | "DOCS" | "PRACTICE";
export type ResourcePriority = "PRIMARY" | "COMPLEMENTARY" | "PRACTICE";

export type CurriculumRef = { id: number; slug: string; title: string };
export type LearningObjective = { id: number; description: string };

export type LearningResource = {
  id: number;
  type: ResourceType;
  title: string;
  url: string | null;
  priority: ResourcePriority;
  notes: string | null;
  /** Consumo do recurso pelo usuário. Não muda o progresso do Topic nem o Mastery. */
  status: TopicStatus;
};

/**
 * Progresso de conteúdo do usuário no Topic. Não é Mastery (ADR-0003).
 * Em andamento só por causa das Activities, vem sem `startedAt`.
 */
export type TopicProgress = {
  status: TopicStatus;
  startedAt: string | null;
  completedAt: string | null;
};

export type Topic = CurriculumRef & {
  difficulty: Difficulty;
  estimatedHours: number;
  learningTrack: CurriculumRef;
  skill: CurriculumRef;
  module: CurriculumRef;
  learningObjectives: LearningObjective[];
  learningResources: LearningResource[];
  prerequisites: Prerequisite[];
  progress: TopicProgress;
};

export type ProgressError = "unauthenticated" | "not_found" | "unavailable";

export type SaveResult<T> = { kind: "ok"; saved: T } | { kind: "error"; error: ProgressError };

/** O Topic, ou null se ele não existe. Lança em qualquer outra falha. */
export async function fetchTopic(slug: string, signal?: AbortSignal): Promise<Topic | null> {
  // Todo slug é kebab-case: outro formato na URL não pode ser um Topic.
  if (!/^[a-z0-9-]+$/.test(slug)) return null;
  const path = `/api/topics/${slug}`;
  const response = await fetch(path, { cache: "no-store", signal });
  if (response.status === 404) {
    await drain(response);
    return null;
  }
  if (!response.ok) throw new Error(`${path} respondeu HTTP ${response.status}`);
  return (await response.json()) as Topic;
}

export function saveTopicProgress(
  slug: string,
  status: TopicStatus,
): Promise<SaveResult<TopicProgress>> {
  return putStatus(`/api/topics/${slug}/progress`, status);
}

export function saveResourceStatus(
  id: number,
  status: TopicStatus,
): Promise<SaveResult<{ status: TopicStatus }>> {
  return putStatus(`/api/resources/${id}/status`, status);
}

async function putStatus<T>(path: string, status: TopicStatus): Promise<SaveResult<T>> {
  try {
    const response = await send("PUT", path, { status });
    if (response.ok) return { kind: "ok", saved: (await response.json()) as T };
    await drain(response);
    if (response.status === 401) return { kind: "error", error: "unauthenticated" };
    if (response.status === 404) return { kind: "error", error: "not_found" };
  } catch {
    // Sem resposta utilizável: mesmo tratamento dos demais erros.
  }
  return { kind: "error", error: "unavailable" };
}

/** Sem ler o corpo, o navegador mantém a requisição aberta mesmo depois da resposta. */
async function drain(response: Response): Promise<void> {
  await response.text();
}
