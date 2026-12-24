import { send } from "@/app/api";

export type TaskStatus = "PENDING" | "DONE";

/** Item do checklist de um dia. */
export type Task = {
  id: string;
  /** AAAA-MM-DD */
  date: string;
  title: string;
  /** null quando a Task é avulsa. */
  sourceActivityId: number | null;
  status: TaskStatus;
};

/** Avulsa, com título próprio, ou vinculada a uma Activity, de quem herda o título. */
export type NewTask = { date: string } & ({ title: string } | { sourceActivityId: number });

export type TaskError =
  | "unauthenticated"
  | "not_found"
  | "invalid_request"
  | "invalid_activity"
  | "activity_already_planned"
  | "unavailable";

export type TaskResult = { kind: "ok"; task: Task } | { kind: "error"; error: TaskError };

const KNOWN_ERRORS: readonly string[] = [
  "unauthenticated",
  "not_found",
  "invalid_request",
  "invalid_activity",
  "activity_already_planned",
] satisfies TaskError[];

/** Tasks do dia, na ordem em que foram adicionadas. Lança em qualquer falha. */
export function fetchTasksOfDay(date: string, signal?: AbortSignal): Promise<Task[]> {
  return fetchTasks(`/api/tasks?date=${date}`, signal);
}

/** Tasks da semana (segunda a domingo) que contém a data, por dia. Lança em qualquer falha. */
export function fetchTasksOfWeek(date: string, signal?: AbortSignal): Promise<Task[]> {
  return fetchTasks(`/api/tasks?week=${date}`, signal);
}

async function fetchTasks(path: string, signal?: AbortSignal): Promise<Task[]> {
  const response = await fetch(path, { cache: "no-store", signal });
  if (!response.ok) {
    // Sem ler o corpo, o navegador mantém a requisição aberta mesmo depois da resposta.
    await response.text();
    throw new Error(`${path} respondeu HTTP ${response.status}`);
  }
  return (await response.json()) as Task[];
}

export function createTask(task: NewTask): Promise<TaskResult> {
  return save("POST", "/api/tasks", task);
}

/** `DONE` também conclui a Activity de origem; `PENDING` não a reabre. */
export function saveTaskStatus(id: string, status: TaskStatus): Promise<TaskResult> {
  return save("PUT", `/api/tasks/${id}/status`, { status });
}

/** Remove a Task; null quando deu certo. Uma Task que já não existe conta como removida. */
export async function deleteTask(id: string): Promise<TaskError | null> {
  try {
    const response = await send("DELETE", `/api/tasks/${id}`);
    if (response.ok) return null;
    const error = await errorCode(response);
    return error === "not_found" ? null : error;
  } catch {
    return "unavailable";
  }
}

async function save(method: "POST" | "PUT", path: string, body: object): Promise<TaskResult> {
  try {
    const response = await send(method, path, body);
    if (response.ok) return { kind: "ok", task: (await response.json()) as Task };
    return { kind: "error", error: await errorCode(response) };
  } catch {
    return { kind: "error", error: "unavailable" };
  }
}

/** Lança se a resposta não for JSON. */
async function errorCode(response: Response): Promise<TaskError> {
  const { error = "" } = (await response.json()) as { error?: string };
  return KNOWN_ERRORS.includes(error) ? (error as TaskError) : "unavailable";
}
