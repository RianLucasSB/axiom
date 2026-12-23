import type { ActionError, StudySessionStatus } from "./session-api";

export const STATUS_LABELS: Record<StudySessionStatus, string> = {
  in_progress: "Em andamento",
  paused: "Pausada",
  completed: "Concluída",
};

export const ACTION_ERROR_MESSAGES: Record<Exclude<ActionError, "not_found">, string> = {
  conflict:
    "O estado da sessão já tinha mudado, talvez em outra aba. A tela agora mostra o estado atual.",
  unauthenticated: "Você não está mais conectado. Entre de novo para continuar.",
  unavailable: "Não foi possível falar com o servidor. Tente de novo.",
};
