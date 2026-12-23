"use client";

import { useEffect, useId, useRef, useState } from "react";
import type { Prerequisite, TopicStatus } from "./curriculum-api";
import styles from "./roadmap.module.css";

const PENDING_LABELS: Record<Exclude<TopicStatus, "done">, string> = {
  not_started: "não iniciado",
  in_progress: "em andamento",
};

/**
 * Aviso de pré-requisitos pendentes, com a lista deles em um tooltip. Só informa: o Topic
 * continua acessível. O tooltip abre por mouse, foco de teclado e toque; fecha com Esc,
 * ao sair do aviso ou ao tocar fora.
 */
export function PendingPrerequisites({ prerequisites }: { prerequisites: Prerequisite[] }) {
  const tooltipId = useId();
  const container = useRef<HTMLSpanElement>(null);
  const [open, setOpen] = useState(false);

  useEffect(() => {
    if (!open) return;
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") setOpen(false);
    };
    // Nem todo navegador móvel dá foco ao botão tocado, então o blur não basta.
    // `pointerup`, e não `pointerdown`: rolar a página com o dedo não pode fechar o tooltip.
    const onPointerUp = (event: PointerEvent) => {
      if (!container.current?.contains(event.target as Node)) setOpen(false);
    };
    document.addEventListener("keydown", onKeyDown);
    document.addEventListener("pointerup", onPointerUp);
    return () => {
      document.removeEventListener("keydown", onKeyDown);
      document.removeEventListener("pointerup", onPointerUp);
    };
  }, [open]);

  const pending = prerequisites.flatMap(({ id, title, status }) =>
    status === "done" ? [] : [{ id, title, label: PENDING_LABELS[status] }],
  );
  if (pending.length === 0) return null;

  return (
    <div className={styles.warning}>
      <span
        ref={container}
        onPointerEnter={() => setOpen(true)}
        onPointerLeave={() => {
          if (!container.current?.contains(document.activeElement)) setOpen(false);
        }}
      >
        <button
          type="button"
          aria-describedby={tooltipId}
          onFocus={() => setOpen(true)}
          onBlur={() => setOpen(false)}
          onClick={() => setOpen(true)}
        >
          {/* U+FE0E pede o símbolo como texto, na cor do aviso, e não como emoji. */}
          <span aria-hidden="true">{"\u26A0\uFE0E"}</span>{" "}
          {pending.length === 1
            ? "1 pré-requisito pendente"
            : `${pending.length} pré-requisitos pendentes`}
        </button>
        <span role="tooltip" id={tooltipId} hidden={!open} className={styles.tooltip}>
          Conclua antes, de preferência:
          {pending.map(({ id, title, label }) => (
            <span key={id}>
              {title} ({label})
            </span>
          ))}
        </span>
      </span>
    </div>
  );
}
