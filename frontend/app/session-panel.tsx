"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { fetchCurrentUser, logout, type CurrentUser } from "./auth";

type State =
  | { kind: "loading" }
  | { kind: "anonymous" }
  | { kind: "authenticated"; user: CurrentUser }
  | { kind: "error" };

export function SessionPanel() {
  const [state, setState] = useState<State>({ kind: "loading" });
  const [logoutFailed, setLogoutFailed] = useState(false);

  useEffect(() => {
    const controller = new AbortController();
    fetchCurrentUser(controller.signal).then(
      (user) => setState(user ? { kind: "authenticated", user } : { kind: "anonymous" }),
      () => {
        if (!controller.signal.aborted) setState({ kind: "error" });
      },
    );
    return () => controller.abort();
  }, []);

  async function handleLogout() {
    setLogoutFailed(false);
    try {
      await logout();
      setState({ kind: "anonymous" });
    } catch {
      setLogoutFailed(true);
    }
  }

  return (
    <section className="session-panel" data-state={state.kind} aria-live="polite">
      <h2>Sessão</h2>
      {state.kind === "loading" && <p>Verificando sessão…</p>}
      {state.kind === "anonymous" && (
        <p>
          Você não entrou. <Link href="/login">Entrar</Link>
        </p>
      )}
      {state.kind === "authenticated" && (
        <>
          <p>
            Você entrou como <strong>{state.user.name}</strong> ({state.user.email}).
          </p>
          <button type="button" className="button" onClick={handleLogout}>
            Sair
          </button>
          {logoutFailed && (
            <p role="alert" className="form-error">
              Não foi possível sair. Tente de novo.
            </p>
          )}
        </>
      )}
      {state.kind === "error" && (
        <p role="alert" className="form-error">
          Não foi possível verificar a sessão.
        </p>
      )}
    </section>
  );
}
