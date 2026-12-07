"use client";

import { useEffect, useState } from "react";
import { fetchHealth, type HealthResult } from "./health";

type State = { kind: "loading" } | HealthResult;

export function BackendStatus() {
  const [state, setState] = useState<State>({ kind: "loading" });

  useEffect(() => {
    const controller = new AbortController();
    fetchHealth(controller.signal).then(setState, () => {});
    return () => controller.abort();
  }, []);

  return (
    <section className="backend-status" data-state={state.kind} aria-live="polite">
      <h2>Status do backend</h2>
      {state.kind === "loading" && <p>Verificando /api/health…</p>}
      {state.kind === "ok" && (
        <p>
          Backend respondeu: <strong data-testid="health-status">{state.status}</strong>
        </p>
      )}
      {state.kind === "error" && (
        <p role="alert">
          <strong>Erro:</strong> {state.message}
        </p>
      )}
    </section>
  );
}
