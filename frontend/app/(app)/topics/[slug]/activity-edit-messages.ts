import type { Activity } from "./activity-api";
import type { ActivityEditError } from "./activity-edit-api";

export const ACTIVITY_PRIORITY_LABELS: Record<Activity["priority"], string> = {
  HIGH: "Alta",
  MEDIUM: "Média",
  LOW: "Baixa",
};

export const ACTIVITY_EDIT_ERROR_MESSAGES: Record<ActivityEditError, string> = {
  unauthenticated: "Sua sessão terminou. Entre de novo para continuar.",
  not_found: "Esta Activity não existe mais. Cancele para voltar à lista.",
  invalid_request: "Algum campo é inválido. Revise os dados e tente de novo.",
  unavailable: "Não foi possível concluir agora. Tente de novo.",
};
