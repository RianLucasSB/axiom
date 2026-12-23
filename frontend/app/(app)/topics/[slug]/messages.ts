import type {
  Difficulty,
  ProgressError,
  ResourcePriority,
  ResourceType,
  TopicStatus,
} from "./topic-api";

export const STATUS_LABELS: Record<TopicStatus, string> = {
  not_started: "Não iniciado",
  in_progress: "Em andamento",
  done: "Concluído",
};

export const DIFFICULTY_LABELS: Record<Difficulty, string> = {
  FOUNDATIONAL: "Fundamental",
  INTERMEDIATE: "Intermediário",
  ADVANCED: "Avançado",
};

export const RESOURCE_TYPE_LABELS: Record<ResourceType, string> = {
  COURSE: "Curso",
  BOOK: "Livro",
  VIDEO: "Vídeo",
  ARTICLE: "Artigo",
  DOCS: "Documentação",
  PRACTICE: "Prática",
};

export const RESOURCE_PRIORITY_LABELS: Record<ResourcePriority, string> = {
  PRIMARY: "Principal",
  COMPLEMENTARY: "Complementar",
  PRACTICE: "Para praticar",
};

export const PROGRESS_ERROR_MESSAGES: Record<ProgressError, string> = {
  unauthenticated: "Sua sessão terminou. Entre de novo para continuar.",
  not_found: "Este Topic não existe mais.",
  unavailable: "Não foi possível salvar o progresso agora. Tente de novo.",
};

export const RESOURCE_STATUS_ERROR_MESSAGES: Record<ProgressError, string> = {
  unauthenticated: "Sua sessão terminou. Entre de novo para continuar.",
  not_found: "Este recurso não existe mais.",
  unavailable: "Não foi possível salvar o status agora. Tente de novo.",
};

export const ACTIVITY_ERROR_MESSAGES: Record<ProgressError, string> = {
  unauthenticated: "Sua sessão terminou. Entre de novo para continuar.",
  not_found: "Esta Activity não existe mais.",
  unavailable: "Não foi possível salvar a Activity agora. Tente de novo.",
};
