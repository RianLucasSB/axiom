"use client";

import { useEffect, useState } from "react";
import { fetchCurrentUser } from "@/app/auth";
import { todayIn } from "./days";

export type TodayState =
  | { kind: "loading" }
  | { kind: "loaded"; timezone: string; today: string }
  | { kind: "error" };

/** Hoje no fuso do usuário, que vem de /api/me. */
export function useToday(): { state: TodayState; retry: () => void } {
  const [state, setState] = useState<TodayState>({ kind: "loading" });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    fetchCurrentUser(controller.signal).then(
      (user) => {
        // Sem sessão, quem redireciona ao login é o app-shell.
        if (controller.signal.aborted || !user) return;
        setState({ kind: "loaded", timezone: user.timezone, today: todayIn(user.timezone) });
      },
      () => {
        if (controller.signal.aborted) return;
        setState((current) => (current.kind === "loaded" ? current : { kind: "error" }));
      },
    );
    return () => controller.abort();
  }, [attempt]);

  // Uma aba aberta de um dia para o outro atualiza o "hoje" quando o usuário volta a ela.
  useEffect(() => {
    function refreshToday() {
      setState((current) =>
        current.kind === "loaded" ? { ...current, today: todayIn(current.timezone) } : current,
      );
    }
    window.addEventListener("focus", refreshToday);
    return () => window.removeEventListener("focus", refreshToday);
  }, []);

  function retry() {
    setState({ kind: "loading" });
    setAttempt((current) => current + 1);
  }

  return { state, retry };
}
