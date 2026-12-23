"use client";

import { useEffect, useState } from "react";
import { formatClock } from "./format";
import type { Reading } from "./session-api";
import styles from "./session.module.css";

/**
 * Tempo medido pelo servidor mais o que passou desde a resposta, só se a sessão estiver em
 * andamento. O intervalo apenas redesenha: atrasado ou suspenso em segundo plano, não perde tempo.
 */
export function SessionTimer({ reading: { session, receivedAt } }: { reading: Reading }) {
  const [now, setNow] = useState(receivedAt);
  const running = session.status === "in_progress";

  useEffect(() => {
    if (!running) return;
    const interval = setInterval(() => setNow(performance.now()), 250);
    return () => clearInterval(interval);
  }, [running]);

  // Logo após uma nova leitura, `now` ainda pode ser anterior a ela.
  const sinceReading = running ? Math.max(0, Math.floor((now - receivedAt) / 1000)) : 0;
  return (
    <p role="timer" aria-label="Tempo estudado" className={styles.timer}>
      {formatClock(session.elapsedSeconds + sinceReading)}
    </p>
  );
}
