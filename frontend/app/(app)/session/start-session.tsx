"use client";

import { useRouter } from "next/navigation";
import { useState, useTransition } from "react";
import { START_ERROR_MESSAGES } from "./[id]/messages";
import { startSession, type SessionOrigin, type StartError } from "./[id]/session-api";

type Props = {
  origin: SessionOrigin;
  /** Nome para leitores de tela, quando há vários botões com o mesmo texto. */
  label?: string;
  children: string;
};

/** Inicia a sessão e abre o cronômetro. Se já houver uma ativa, abre essa, sem criar outra. */
export function StartSession({ origin, label, children }: Props) {
  const router = useRouter();
  // Fica pendente até a navegação terminar. Um estado próprio continuaria ligado ao voltar para
  // esta página, porque o Next preserva o estado dela.
  const [starting, startTransition] = useTransition();
  const [error, setError] = useState<StartError | null>(null);

  function start() {
    setError(null);
    startTransition(async () => {
      const result = await startSession(origin);
      // Depois de um await, a atualização só entra na transição se for marcada de novo.
      startTransition(() => {
        if (result.kind === "ok") router.push(`/session/${result.id}`);
        else setError(result.error);
      });
    });
  }

  return (
    <div>
      <button
        type="button"
        className="button"
        aria-label={label}
        disabled={starting}
        onClick={start}
      >
        {children}
      </button>
      {error && (
        <p role="alert" className="form-error">
          {START_ERROR_MESSAGES[error]}
        </p>
      )}
    </div>
  );
}
