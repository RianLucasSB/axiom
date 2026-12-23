import { send } from "@/app/api";

export type StudyNoteType = "summary" | "explanation" | "question" | "example";

export type StudyNote = {
  id: string;
  type: StudyNoteType;
  /** Markdown puro. */
  content: string;
  topicSlug: string | null;
  studySessionId: string | null;
  createdAt: string;
};

export type StudyNoteValues = Pick<StudyNote, "type" | "content">;

/** Onde a nota é escrita e listada. Com a sessão, só as notas feitas nela. */
export type StudyNoteScope = { topicSlug: string; studySessionId?: string };

const KNOWN_ERRORS = [
  "unauthenticated",
  "not_found",
  "content_too_long",
  "invalid_topic",
  "invalid_study_session",
] as const;

export type StudyNoteError = (typeof KNOWN_ERRORS)[number] | "unavailable";

export type SaveResult =
  | { kind: "ok"; note: StudyNote }
  | { kind: "error"; error: StudyNoteError };

/** Notas do usuário, da mais recente para a mais antiga. Lança em qualquer falha. */
export async function fetchStudyNotes(
  { topicSlug, studySessionId }: StudyNoteScope,
  signal?: AbortSignal,
): Promise<StudyNote[]> {
  const query = new URLSearchParams({ topicSlug });
  if (studySessionId) query.set("studySessionId", studySessionId);
  const path = `/api/notes?${query}`;
  const response = await fetch(path, { cache: "no-store", signal });
  if (!response.ok) {
    // Sem ler o corpo, o navegador mantém a requisição aberta mesmo depois da resposta.
    await response.text();
    throw new Error(`${path} respondeu HTTP ${response.status}`);
  }
  return (await response.json()) as StudyNote[];
}

export function createStudyNote(scope: StudyNoteScope, values: StudyNoteValues): Promise<SaveResult> {
  return save("POST", "/api/notes", { ...scope, ...values });
}

/** Troca tipo e conteúdo. O Topic e a sessão de uma nota não mudam. */
export function updateStudyNote(id: string, values: StudyNoteValues): Promise<SaveResult> {
  return save("PUT", `/api/notes/${id}`, values);
}

/** Exclui a nota; null quando deu certo. Uma nota que já não existe conta como excluída. */
export async function deleteStudyNote(id: string): Promise<StudyNoteError | null> {
  try {
    const response = await send("DELETE", `/api/notes/${id}`);
    if (response.ok) return null;
    const error = await errorCode(response);
    return error === "not_found" ? null : error;
  } catch {
    return "unavailable";
  }
}

async function save(method: "POST" | "PUT", path: string, body: object): Promise<SaveResult> {
  try {
    const response = await send(method, path, body);
    if (response.ok) return { kind: "ok", note: (await response.json()) as StudyNote };
    return { kind: "error", error: await errorCode(response) };
  } catch {
    return { kind: "error", error: "unavailable" };
  }
}

/** Lança se a resposta não for JSON. */
async function errorCode(response: Response): Promise<StudyNoteError> {
  const { error } = (await response.json()) as { error?: string };
  return KNOWN_ERRORS.find((known) => known === error) ?? "unavailable";
}
