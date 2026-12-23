import type { MasteryState } from "./mastery-api";
import styles from "./mastery-badge.module.css";

// Os nomes são os do glossário (CONTEXT.md), em inglês: "Não iniciado" é progresso de
// conteúdo. U+FE0E pede o símbolo como texto, na cor do badge, e não como emoji.
const STATES: Record<MasteryState, { icon: string; label: string }> = {
  not_started: { icon: "○", label: "Not Started" },
  learning: { icon: "◐", label: "Learning" },
  needs_reinforcement: { icon: "↻", label: "Needs Reinforcement" },
  mastered: { icon: "\u2714\uFE0E", label: "Mastered" },
};

/** Só leitura: o estado muda apenas com uma nova Evidence (ADR-0003). */
export function MasteryBadge({ state }: { state: MasteryState }) {
  const { icon, label } = STATES[state];
  return (
    <span className={`${styles.badge} ${styles[state]}`}>
      <span aria-hidden="true">{icon}</span> Mastery: {label}
    </span>
  );
}
