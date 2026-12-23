import { send } from "../../api";
import type { Difficulty } from "./curriculum-api";

/** O item novo, com o slug do pai. O backend o põe no fim do pai. */
export type NewItem =
  | {
      kind: "skill";
      learningTrackSlug: string;
      slug: string;
      title: string;
      description: string | null;
    }
  | { kind: "module"; skillSlug: string; slug: string; title: string }
  | {
      kind: "topic";
      moduleSlug: string;
      slug: string;
      title: string;
      difficulty: Difficulty;
      estimatedHours: number;
    };

export type CreateError =
  | "unauthenticated"
  | "invalid_request"
  | "invalid_parent"
  | "slug_taken"
  | "unavailable";

const PATHS: Record<NewItem["kind"], string> = {
  skill: "/api/skills",
  module: "/api/modules",
  topic: "/api/topics",
};

const ERRORS: Record<string, CreateError> = {
  unauthenticated: "unauthenticated",
  invalid_request: "invalid_request",
  invalid_learning_track: "invalid_parent",
  invalid_skill: "invalid_parent",
  invalid_module: "invalid_parent",
  slug_taken: "slug_taken",
};

/** Cria o item; null quando deu certo. */
export async function createItem({ kind, ...values }: NewItem): Promise<CreateError | null> {
  try {
    const response = await send("POST", PATHS[kind], values);
    if (response.ok) return null;
    const { error = "" } = (await response.json()) as { error?: string };
    return ERRORS[error] ?? "unavailable";
  } catch {
    return "unavailable";
  }
}
