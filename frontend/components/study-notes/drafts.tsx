"use client";

import { createContext, useContext, useEffect, type ReactNode } from "react";
import type { StudyNote, StudyNoteScope, StudyNoteValues } from "./study-notes-api";

/** O que foi escrito e ainda não foi salvo. */
export type StudyNoteDraft = StudyNoteValues & {
  /** A nota em edição, como estava ao abrir; ausente em uma nota nova. */
  note?: StudyNote;
};

/**
 * Rascunhos por usuário e, em cada um, por página (há um formulário aberto por vez em cada
 * lista). O Next só guarda o estado das últimas rotas visitadas; aqui o texto sobrevive a
 * qualquer navegação interna. Fica só em memória: nada é gravado no navegador, onde outra pessoa
 * poderia ler.
 */
const draftsByUser = new Map<string, Map<string, StudyNoteDraft>>();

/** O último usuário confirmado. Continua valendo no login, depois que a sessão vence. */
let currentUserId: string | null = null;

const UserContext = createContext<string | null>(null);

/** Liga os rascunhos ao usuário da sessão. Sem usuário confirmado, nenhum é lido nem guardado. */
export function StudyNoteDraftsProvider({
  userId,
  children,
}: {
  userId: string | null;
  children: ReactNode;
}) {
  useEffect(() => {
    if (userId !== null) currentUserId = userId;
  }, [userId]);
  return <UserContext value={userId}>{children}</UserContext>;
}

/** O rascunho da lista de notas em `scope`. */
export function useStudyNoteDraft({ topicSlug, studySessionId }: StudyNoteScope) {
  const userId = useContext(UserContext);
  const page = studySessionId ? `/session/${studySessionId}` : `/topics/${topicSlug}`;

  return {
    read: (): StudyNoteDraft | undefined =>
      userId === null ? undefined : draftsByUser.get(userId)?.get(page),
    /** `null` apaga o rascunho. */
    write(draft: StudyNoteDraft | null) {
      if (userId === null) return;
      const drafts = draftsByUser.get(userId) ?? new Map<string, StudyNoteDraft>();
      if (draft) drafts.set(page, draft);
      else drafts.delete(page);
      if (drafts.size > 0) draftsByUser.set(userId, drafts);
      else draftsByUser.delete(userId);
      watchUnload();
    },
  };
}

/** As páginas em que o usuário tem uma nota não salva. */
export function pagesWithDraft(userId: string): string[] {
  return [...(draftsByUser.get(userId)?.keys() ?? [])];
}

export function discardDrafts(userId: string) {
  draftsByUser.delete(userId);
  watchUnload();
}

/** Recarregar ou fechar a aba descartaria os rascunhos, mesmo os de outra página. */
function watchUnload() {
  if (draftsByUser.size > 0) window.addEventListener("beforeunload", warnBeforeUnload);
  else window.removeEventListener("beforeunload", warnBeforeUnload);
}

function warnBeforeUnload(event: BeforeUnloadEvent) {
  if (currentUserId !== null && draftsByUser.has(currentUserId)) event.preventDefault();
}
