import { send } from "../../api";

export type GoalPriority = "HIGH" | "MEDIUM" | "LOW";

export type GoalValues = {
  title: string;
  description: string | null;
  priority: GoalPriority;
  /** AAAA-MM-DD */
  targetDate: string | null;
  careerTrackId: string;
};

export type Goal = GoalValues & { id: string };

export type CareerTrack = { id: string; name: string };

export type GoalError =
  | "unauthenticated"
  | "not_found"
  | "invalid_request"
  | "invalid_career_track"
  | "unavailable";

export type SaveResult = { kind: "ok"; goal: Goal } | { kind: "error"; error: GoalError };

const KNOWN_ERRORS: readonly string[] = [
  "unauthenticated",
  "not_found",
  "invalid_request",
  "invalid_career_track",
] satisfies GoalError[];

/** Goals do usuário, na ordem definida pelo backend. Lança em qualquer falha. */
export function fetchGoals(signal?: AbortSignal): Promise<Goal[]> {
  return get("/api/goals", signal);
}

export function fetchCareerTracks(signal?: AbortSignal): Promise<CareerTrack[]> {
  return get("/api/career-tracks", signal);
}

/** Cria o Goal ou, com `id`, substitui o existente por inteiro. */
export async function saveGoal(values: GoalValues, id?: string): Promise<SaveResult> {
  try {
    const response = id
      ? await send("PUT", `/api/goals/${id}`, values)
      : await send("POST", "/api/goals", values);
    if (response.ok) return { kind: "ok", goal: (await response.json()) as Goal };
    return { kind: "error", error: await errorCode(response) };
  } catch {
    return { kind: "error", error: "unavailable" };
  }
}

/** Exclui o Goal; null quando deu certo. Um Goal que já não existe conta como excluído. */
export async function deleteGoal(id: string): Promise<GoalError | null> {
  try {
    const response = await send("DELETE", `/api/goals/${id}`);
    if (response.ok) return null;
    const error = await errorCode(response);
    return error === "not_found" ? null : error;
  } catch {
    return "unavailable";
  }
}

async function get<T>(path: string, signal?: AbortSignal): Promise<T> {
  const response = await fetch(path, { cache: "no-store", signal });
  if (!response.ok) throw new Error(`${path} respondeu HTTP ${response.status}`);
  return (await response.json()) as T;
}

/** Lança se a resposta não for JSON. */
async function errorCode(response: Response): Promise<GoalError> {
  const { error = "" } = (await response.json()) as { error?: string };
  return KNOWN_ERRORS.includes(error) ? (error as GoalError) : "unavailable";
}
