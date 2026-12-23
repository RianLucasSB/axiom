import type { GoalError, GoalPriority } from "./goals-api";

export const PRIORITY_LABELS: Record<GoalPriority, string> = {
  HIGH: "Alta",
  MEDIUM: "Média",
  LOW: "Baixa",
};

export const ERROR_MESSAGES: Record<GoalError, string> = {
  unauthenticated: "Sua sessão terminou. Entre de novo para continuar.",
  not_found: "Este Goal não existe mais. Cancele para voltar à lista.",
  invalid_request: "Algum campo é inválido. Revise os dados e tente de novo.",
  invalid_career_track: "Escolha um Career Track da lista.",
  unavailable: "Não foi possível concluir agora. Tente de novo.",
};
