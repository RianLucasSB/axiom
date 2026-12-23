import type { StudyNoteError, StudyNoteType } from "./study-notes-api";

export const NOTE_TYPE_LABELS: Record<StudyNoteType, string> = {
  summary: "Resumo",
  explanation: "Explicação própria",
  question: "Dúvida",
  example: "Exemplo",
};

/** Toda mensagem de falha ao salvar deixa claro que o texto continua no formulário. */
export const SAVE_ERROR_MESSAGES: Record<StudyNoteError, string> = {
  unauthenticated:
    "Sua sessão terminou e a nota não foi salva. O texto continua aqui: entre de novo em outra aba e salve outra vez.",
  not_found:
    "Esta nota não existe mais. O texto continua aqui: copie-o se quiser criar uma nova nota.",
  content_too_long: "A nota passa do limite de 20.000 caracteres. Reduza o texto e salve de novo.",
  invalid_topic: "Este Topic não existe mais, e a nota não foi salva. O texto continua aqui.",
  invalid_study_session:
    "Esta Study Session não existe mais, e a nota não foi salva. O texto continua aqui.",
  unavailable: "Não foi possível salvar a nota agora. O texto continua aqui: tente de novo.",
};

export function deleteErrorMessage(error: StudyNoteError): string {
  return error === "unauthenticated"
    ? "Sua sessão terminou. Entre de novo para continuar."
    : "Não foi possível excluir a nota agora. Tente de novo.";
}
