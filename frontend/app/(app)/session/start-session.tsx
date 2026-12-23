"use client";

import { useRouter } from "next/navigation";
import { useId, useState, useTransition, type SubmitEvent } from "react";
import { formatMinutes } from "./[id]/format";
import { START_ERROR_MESSAGES } from "./[id]/messages";
import {
  fetchActiveSession,
  startSession,
  type SessionOrigin,
  type StartError,
} from "./[id]/session-api";
import styles from "./start-session.module.css";

/** O limite do backend: 24 horas. */
const MAX_MINUTES = 1440;

type Props = {
  origin: SessionOrigin;
  /** Nome para leitores de tela, quando há vários botões com o mesmo texto. */
  label?: string;
  /** Duração estimada da Activity, sugerida como duração planejada. */
  estimatedMinutes?: number;
  /** Quem usa controla o que está aberto: numa lista, só um formulário por vez. */
  open: boolean;
  onOpenChange: (open: boolean) => void;
  disabled?: boolean;
  children: string;
};

/**
 * O botão abre o formulário com a duração planejada. Se já houver uma sessão ativa, leva direto a
 * ela, sem pedir um valor que não teria efeito.
 */
export function StartSession({ open, onOpenChange, disabled, label, children, ...form }: Props) {
  const router = useRouter();
  // Fica pendente até a navegação terminar. Um estado próprio continuaria ligado ao voltar para
  // esta página, porque o Next preserva o estado dela.
  const [checking, startTransition] = useTransition();

  function goTo(id: string) {
    // O Next preserva o estado da página: sem fechar, o formulário reapareceria ao voltar.
    onOpenChange(false);
    router.push(`/session/${id}`);
  }

  function handleOpen() {
    startTransition(async () => {
      // Se a busca falhar, o formulário abre: iniciar trata tanto o erro quanto a sessão ativa.
      const active = await fetchActiveSession().catch(() => null);
      // Depois de um await, a atualização só entra na transição se for marcada de novo.
      startTransition(() => {
        if (active) goTo(active.session.id);
        else onOpenChange(true);
      });
    });
  }

  if (open) {
    return (
      <StartForm {...form} name={label ?? children} onGoTo={goTo} onCancel={() => onOpenChange(false)} />
    );
  }
  return (
    <div>
      <button
        type="button"
        className="button"
        aria-label={label}
        disabled={disabled || checking}
        onClick={handleOpen}
      >
        {children}
      </button>
    </div>
  );
}

type FormProps = Pick<Props, "origin" | "estimatedMinutes"> & {
  name: string;
  onGoTo: (id: string) => void;
  onCancel: () => void;
};

type Problem =
  | { kind: "invalid" }
  | { kind: "failed"; error: StartError }
  /** Outra sessão começou com o formulário aberto. */
  | { kind: "active"; id: string };

function StartForm({ origin, estimatedMinutes, name, onGoTo, onCancel }: FormProps) {
  const [starting, startTransition] = useTransition();
  const [problem, setProblem] = useState<Problem | null>(null);
  const id = useId();
  const tooLong = estimatedMinutes !== undefined && estimatedMinutes > MAX_MINUTES;

  function handleSubmit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    const text = String(new FormData(event.currentTarget).get("minutes")).trim();
    const minutes = text === "" ? undefined : Number(text);
    if (minutes !== undefined && !(/^\d+$/.test(text) && minutes >= 1 && minutes <= MAX_MINUTES)) {
      setProblem({ kind: "invalid" });
      return;
    }
    setProblem(null);
    startTransition(async () => {
      const result = await startSession(origin, minutes);
      startTransition(() => {
        if (result.kind === "error") setProblem({ kind: "failed", error: result.error });
        else if (result.kind === "active" && minutes !== undefined)
          setProblem({ kind: "active", id: result.id });
        else onGoTo(result.id);
      });
    });
  }

  return (
    <form className={styles.form} aria-label={name} noValidate onSubmit={handleSubmit}>
      <label htmlFor={`${id}-minutes`}>Duração planejada em minutos (opcional)</label>
      {/* Num campo `number`, um texto inválido chega como vazio e passaria por "sem duração". */}
      <input
        id={`${id}-minutes`}
        name="minutes"
        type="text"
        inputMode="numeric"
        autoComplete="off"
        defaultValue={tooLong ? undefined : estimatedMinutes}
        aria-invalid={problem?.kind === "invalid"}
        aria-describedby={`${id}-hint`}
        autoFocus
      />
      <p id={`${id}-hint`} className={styles.hint}>
        {hint(estimatedMinutes, tooLong)}
      </p>
      {problem?.kind === "active" ? (
        <div role="alert" className={styles.notice}>
          <p>
            Já existe uma Study Session em andamento ou pausada. A duração informada não se aplica
            a ela, e nenhuma sessão nova foi criada.
          </p>
          <button type="button" className="button" onClick={() => onGoTo(problem.id)}>
            Ir para a sessão atual
          </button>
        </div>
      ) : (
        problem && (
          <p role="alert" className="form-error">
            {problem.kind === "invalid"
              ? START_ERROR_MESSAGES.invalid_duration
              : START_ERROR_MESSAGES[problem.error]}
          </p>
        )
      )}
      <div className={styles.actions}>
        <button type="submit" className="button" disabled={starting}>
          Iniciar sessão
        </button>
        <button type="button" className="button" disabled={starting} onClick={onCancel}>
          Cancelar
        </button>
      </div>
    </form>
  );
}

function hint(estimated: number | undefined, tooLong: boolean): string {
  if (estimated === undefined) return "Deixe em branco para iniciar sem duração planejada.";
  if (tooLong) {
    return `A Activity tem duração estimada de ${formatMinutes(estimated)}, mais do que uma sessão aceita (24 h). Informe quanto pretende estudar agora ou deixe em branco.`;
  }
  return "Sugestão: a duração estimada da Activity. Troque o valor ou apague para iniciar sem duração planejada.";
}
