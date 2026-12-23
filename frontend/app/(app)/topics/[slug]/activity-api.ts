import { send } from "../../../api";
import type { ProgressError, ResourceType } from "./topic-api";

/** Status do usuário na Activity. É progresso de conteúdo, não Mastery (ADR-0003). */
export type ActivityStatus = "NOT_STARTED" | "IN_PROGRESS" | "DONE";

export type Activity = {
  id: number;
  /** Os mesmos tipos de Learning Resource. */
  type: ResourceType;
  title: string;
  estimatedDurationMinutes: number;
  priority: "HIGH" | "MEDIUM" | "LOW";
  status: ActivityStatus;
};

export type ActivityStatusResult =
  | { kind: "ok"; status: ActivityStatus }
  | { kind: "error"; error: ProgressError };

/** Na ordem em que devem ser feitas. Lança em qualquer falha. */
export async function fetchActivities(slug: string, signal?: AbortSignal): Promise<Activity[]> {
  const path = `/api/topics/${slug}/activities`;
  const response = await fetch(path, { cache: "no-store", signal });
  if (!response.ok) {
    await response.text();
    throw new Error(`${path} respondeu HTTP ${response.status}`);
  }
  return (await response.json()) as Activity[];
}

export async function saveActivityStatus(
  id: number,
  status: ActivityStatus,
): Promise<ActivityStatusResult> {
  try {
    const response = await send("PUT", `/api/activities/${id}/status`, { status });
    if (response.ok) {
      return { kind: "ok", status: ((await response.json()) as { status: ActivityStatus }).status };
    }
    // Sem ler o corpo, o navegador mantém a requisição aberta mesmo depois da resposta.
    await response.text();
    if (response.status === 401) return { kind: "error", error: "unauthenticated" };
    if (response.status === 404) return { kind: "error", error: "not_found" };
  } catch {
    // Sem resposta utilizável: mesmo tratamento dos demais erros.
  }
  return { kind: "error", error: "unavailable" };
}
