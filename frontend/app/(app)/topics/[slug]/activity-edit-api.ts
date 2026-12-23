import { send } from "../../../api";
import type { Activity } from "./activity-api";

/** O que o usuário escolhe em uma Activity. */
export type ActivityValues = Pick<
  Activity,
  "type" | "title" | "estimatedDurationMinutes" | "priority"
>;

export type ActivityEditError =
  | "unauthenticated"
  | "not_found"
  | "invalid_request"
  | "unavailable";

export type SaveActivityResult =
  | { kind: "ok"; activity: Activity }
  | { kind: "error"; error: ActivityEditError };

const KNOWN_ERRORS: readonly string[] = [
  "unauthenticated",
  "not_found",
  "invalid_request",
] satisfies ActivityEditError[];

/** Cria a Activity no Topic ou, com `id`, substitui os valores da existente. Vale só para o usuário. */
export async function saveActivity(
  topicSlug: string,
  values: ActivityValues,
  id?: number,
): Promise<SaveActivityResult> {
  try {
    const response =
      id === undefined
        ? await send("POST", `/api/topics/${topicSlug}/activities`, values)
        : await send("PUT", `/api/activities/${id}`, values);
    if (response.ok) return { kind: "ok", activity: (await response.json()) as Activity };
    return { kind: "error", error: await errorCode(response) };
  } catch {
    return { kind: "error", error: "unavailable" };
  }
}

/** Remove a Activity; null quando deu certo. Uma que já não existe conta como removida. */
export async function deleteActivity(id: number): Promise<ActivityEditError | null> {
  try {
    const response = await send("DELETE", `/api/activities/${id}`);
    if (response.ok) return null;
    const error = await errorCode(response);
    return error === "not_found" ? null : error;
  } catch {
    return "unavailable";
  }
}

/** Lança se a resposta não for JSON. */
async function errorCode(response: Response): Promise<ActivityEditError> {
  const { error = "" } = (await response.json()) as { error?: string };
  return KNOWN_ERRORS.includes(error) ? (error as ActivityEditError) : "unavailable";
}
