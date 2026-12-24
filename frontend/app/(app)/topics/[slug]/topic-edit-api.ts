import { send } from "../../../api";
import type { Topic } from "./topic-api";

/** Os campos básicos do Topic. O PUT só muda estes: objetivos, recursos e pré-requisitos ficam. */
export type TopicValues = Pick<Topic, "title" | "difficulty" | "estimatedHours">;

export type TopicEditError = "unauthenticated" | "not_found" | "invalid_request" | "unavailable";

export type SaveTopicResult =
  | { kind: "ok"; values: TopicValues }
  | { kind: "error"; error: TopicEditError };

const KNOWN_ERRORS: readonly string[] = [
  "unauthenticated",
  "not_found",
  "invalid_request",
] satisfies TopicEditError[];

/** Grava os campos básicos. O currículo é compartilhado: a mudança vale para todos os usuários. */
export async function saveTopic(slug: string, values: TopicValues): Promise<SaveTopicResult> {
  try {
    const response = await send("PUT", `/api/topics/${slug}`, values);
    if (response.ok) {
      const { title, difficulty, estimatedHours } = (await response.json()) as TopicValues;
      return { kind: "ok", values: { title, difficulty, estimatedHours } };
    }
    const { error = "" } = (await response.json()) as { error?: string };
    if (KNOWN_ERRORS.includes(error)) return { kind: "error", error: error as TopicEditError };
  } catch {
    // Sem resposta utilizável: mesmo tratamento dos demais erros.
  }
  return { kind: "error", error: "unavailable" };
}
