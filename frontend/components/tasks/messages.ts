import type { TaskError } from "./tasks-api";

export const TASK_ERROR_MESSAGES: Record<TaskError, string> = {
  unauthenticated: "Sua sessão terminou. Entre de novo para continuar.",
  not_found: "Esta Task não existe mais. Remova-a da lista.",
  invalid_request: "A Task não é válida. Revise o título e a data.",
  invalid_activity: "Esta Activity não existe mais.",
  activity_already_planned: "Esta Activity já está no plano deste dia.",
  unavailable: "Não foi possível salvar agora. Tente de novo.",
};
