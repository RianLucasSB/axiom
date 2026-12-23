import type { ActionError, StartError, StudySessionStatus } from "./session-api";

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

export const START_ERROR_MESSAGES: Record<StartError, string> = {
  unauthenticated: "Você não está mais conectado. Entre de novo para continuar.",
  invalid_duration:
    "A duração planejada precisa ser um número inteiro de minutos, de 1 a 1440 (24 h). A sessão não foi iniciada.",
  invalid_origin: "Este item não existe mais. Recarregue a página.",
  unavailable: "Não foi possível iniciar a Study Session agora. Tente de novo.",
};
