import { send } from "../../../api";
import type { Prerequisite } from "./topic-api";

/** Um Topic do ciclo. Cada um depende do seguinte, e o último repete o primeiro. */
export type CycleTopic = { slug: string; title: string };

export type PrerequisiteError =
  | "unauthenticated"
  | "not_found"
  | "prerequisite_not_found"
  | "unavailable";

export type AddPrerequisiteResult =
  | { kind: "ok"; prerequisites: Prerequisite[] }
  | { kind: "cycle"; cycle: CycleTopic[] }
  | { kind: "error"; error: PrerequisiteError };

const KNOWN_ERRORS: readonly string[] = [
  "unauthenticated",
  "not_found",
  "prerequisite_not_found",
] satisfies PrerequisiteError[];

const path = (slug: string, prerequisiteSlug: string) =>
  `/api/topics/${slug}/prerequisites/${prerequisiteSlug}`;

/** Devolve todos os pré-requisitos do Topic, já com o novo. O currículo é compartilhado. */
export async function addPrerequisite(
  slug: string,
  prerequisiteSlug: string,
): Promise<AddPrerequisiteResult> {
  try {
    const response = await send("PUT", path(slug, prerequisiteSlug));
    const body = (await response.json()) as {
      prerequisites: Prerequisite[];
      error?: string;
      cycle: CycleTopic[];
    };
    if (response.ok) return { kind: "ok", prerequisites: body.prerequisites };
    if (body.error === "prerequisite_cycle") return { kind: "cycle", cycle: body.cycle };
    return { kind: "error", error: knownError(body.error) };
  } catch {
    return { kind: "error", error: "unavailable" };
  }
}

/** Null quando o pré-requisito não existe mais, tenha sido removido agora ou antes. */
export async function removePrerequisite(
  slug: string,
  prerequisiteSlug: string,
): Promise<PrerequisiteError | null> {
  try {
    const response = await send("DELETE", path(slug, prerequisiteSlug));
    if (response.ok) return null;
    const { error } = (await response.json()) as { error?: string };
    return error === "not_found" ? null : knownError(error);
  } catch {
    return "unavailable";
  }
}

function knownError(error = ""): PrerequisiteError {
  return KNOWN_ERRORS.includes(error) ? (error as PrerequisiteError) : "unavailable";
}
