import { send } from "../../../api";

export type StudySessionStatus = "in_progress" | "paused" | "completed";

export type StudySession = {
  id: string;
  status: StudySessionStatus;
  topicSlug: string;
  topicTitle: string;
  /** Nulos quando a sessão começou do Topic, sem Activity. */
  activityId: number | null;
  activityTitle: string | null;
  plannedDurationMinutes: number | null;
  /** Sem as pausas. Só existe na sessão concluída. */
  actualDurationMinutes: number | null;
  /** Tempo estudado, sem as pausas, medido pelo servidor ao responder. */
  elapsedSeconds: number;
};

/**
 * A sessão e quando ela chegou, em `performance.now()`. O cronômetro soma a diferença desde então,
 * em vez de comparar o relógio do cliente, que pode estar errado, com o do servidor.
 */
export type Reading = { session: StudySession; receivedAt: number };

export type SessionAction = "pause" | "resume" | "finish";
export type ActionError = "conflict" | "unauthenticated" | "not_found" | "unavailable";
export type ActionResult =
  | { kind: "ok"; reading: Reading }
  | { kind: "error"; error: ActionError };

/** De onde a sessão começa. A da Activity também fica associada ao Topic dela. */
export type SessionOrigin = { topicSlug: string } | { activityId: number };
export type StartError =
  | "unauthenticated"
  | "invalid_origin"
  | "invalid_duration"
  | "unavailable";
/** `active`: nada foi criado, porque a sessão desse id já estava em andamento ou pausada. */
export type StartResult =
  | { kind: "ok" | "active"; id: string }
  | { kind: "error"; error: StartError };

const ERRORS_BY_STATUS: Record<number, ActionError> = {
  401: "unauthenticated",
  404: "not_found",
  409: "conflict",
};

/** A sessão, ou null se ela não existe. Lança em qualquer outra falha. */
export async function fetchSession(id: string, signal?: AbortSignal): Promise<Reading | null> {
  // Outro formato na URL não pode ser uma sessão.
  if (!/^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i.test(id)) return null;
  return read(`/api/sessions/${id}`, 404, signal);
}

/** A sessão em andamento ou pausada, ou null se não houver. Lança em falha. */
export async function fetchActiveSession(signal?: AbortSignal): Promise<Reading | null> {
  return read("/api/sessions/active", 204, signal);
}

/** O id da sessão criada ou, se já houver uma em andamento ou pausada, o dela. */
export async function startSession(
  origin: SessionOrigin,
  plannedDurationMinutes?: number,
): Promise<StartResult> {
  try {
    const response = await send("POST", "/api/sessions", { ...origin, plannedDurationMinutes });
    if (response.ok) return { kind: "ok", id: ((await response.json()) as StudySession).id };
    if (response.status === 400) {
      const { error } = (await response.json()) as { error?: string };
      // A origem inexistente tem código próprio: sobra a duração.
      return {
        kind: "error",
        error: error === "invalid_request" ? "invalid_duration" : "invalid_origin",
      };
    }
    await response.text();
    if (response.status === 401) return { kind: "error", error: "unauthenticated" };
    if (response.status === 409) {
      const active = await fetchActiveSession();
      // Sem sessão ativa, ela terminou nesse intervalo: tentar de novo cria uma.
      if (active) return { kind: "active", id: active.session.id };
    }
  } catch {
    // Sem resposta utilizável: mesmo tratamento dos demais erros.
  }
  return { kind: "error", error: "unavailable" };
}

/** `conflict`: o estado já não permite a ação, porque mudou desde a última leitura. */
export async function changeSession(id: string, action: SessionAction): Promise<ActionResult> {
  try {
    const response = await send("POST", `/api/sessions/${id}/${action}`);
    if (response.ok) return { kind: "ok", reading: await toReading(response) };
    await response.text();
    return { kind: "error", error: ERRORS_BY_STATUS[response.status] ?? "unavailable" };
  } catch {
    return { kind: "error", error: "unavailable" };
  }
}

async function read(path: string, none: number, signal?: AbortSignal): Promise<Reading | null> {
  const response = await fetch(path, { cache: "no-store", signal });
  if (response.status === none) {
    // Sem ler o corpo, o navegador mantém a requisição aberta mesmo depois da resposta.
    await response.text();
    return null;
  }
  if (!response.ok) throw new Error(`${path} respondeu HTTP ${response.status}`);
  return toReading(response);
}

async function toReading(response: Response): Promise<Reading> {
  const receivedAt = performance.now();
  return { session: (await response.json()) as StudySession, receivedAt };
}
