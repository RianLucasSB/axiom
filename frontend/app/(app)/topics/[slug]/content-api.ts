import { send } from "../../../api";
import type { LearningObjective, LearningResource } from "./topic-api";

/** O que se escolhe em um recurso. O status de consumo é de cada usuário e tem endpoint próprio. */
export type ResourceValues = Pick<
  LearningResource,
  "type" | "title" | "url" | "priority" | "notes"
>;

/** A definição do recurso, sem o status. */
export type ResourceDefinition = Omit<LearningResource, "status">;

export type ContentError =
  | "unauthenticated"
  | "not_found"
  | "invalid_request"
  | "invalid_url"
  | "in_use"
  | "unavailable";

export type SaveContentResult<T> = { kind: "ok"; saved: T } | { kind: "error"; error: ContentError };

const KNOWN_ERRORS: readonly string[] = [
  "unauthenticated",
  "not_found",
  "invalid_request",
  "invalid_url",
  "in_use",
] satisfies ContentError[];

/** Cria o objetivo no Topic ou, com `id`, troca o texto do existente. Vale para todos os usuários. */
export function saveObjective(
  topicSlug: string,
  description: string,
  id?: number,
): Promise<SaveContentResult<LearningObjective>> {
  return id === undefined
    ? save("POST", `/api/topics/${topicSlug}/objectives`, { description })
    : save("PUT", `/api/objectives/${id}`, { description });
}

/** Cria o recurso no Topic ou, com `id`, substitui os valores do existente. Vale para todos os usuários. */
export function saveResource(
  topicSlug: string,
  values: ResourceValues,
  id?: number,
): Promise<SaveContentResult<ResourceDefinition>> {
  return id === undefined
    ? save("POST", `/api/topics/${topicSlug}/resources`, values)
    : save("PUT", `/api/resources/${id}`, values);
}

/** Exclui para todos; null quando deu certo. O que já não existe conta como excluído. */
export async function deleteContent(
  kind: "objectives" | "resources",
  id: number,
): Promise<ContentError | null> {
  try {
    const response = await send("DELETE", `/api/${kind}/${id}`);
    if (response.ok) return null;
    const error = await errorCode(response);
    return error === "not_found" ? null : error;
  } catch {
    return "unavailable";
  }
}

async function save<T>(
  method: "POST" | "PUT",
  path: string,
  body: object,
): Promise<SaveContentResult<T>> {
  try {
    const response = await send(method, path, body);
    if (response.ok) return { kind: "ok", saved: (await response.json()) as T };
    return { kind: "error", error: await errorCode(response) };
  } catch {
    return { kind: "error", error: "unavailable" };
  }
}

/** Lança se a resposta não for JSON. */
async function errorCode(response: Response): Promise<ContentError> {
  const { error = "" } = (await response.json()) as { error?: string };
  return KNOWN_ERRORS.includes(error) ? (error as ContentError) : "unavailable";
}
