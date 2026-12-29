"use client";

import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useEffect, useState, type ReactNode } from "react";
import {
  DiscardDraftsConfirmation,
  discardDrafts,
  pagesWithDraft,
  StudyNoteDraftsProvider,
} from "@/components/study-notes";
import { fetchCurrentUser, logout, type CurrentUser } from "../auth";
import styles from "./app-shell.module.css";

// Topic Detail depende de um item, e o menu aponta para um exemplo. /session leva à
// sessão em andamento ou pausada, se houver.
const MENU = [
  { label: "Dashboard", section: "/dashboard", href: "/dashboard" },
  { label: "Plano do dia", section: "/plan", href: "/plan" },
  { label: "Semana", section: "/week", href: "/week" },
  { label: "Roadmap", section: "/roadmap", href: "/roadmap" },
  { label: "Topic Detail", section: "/topics", href: "/topics/neural-networks-foundations" },
  { label: "Study Session", section: "/session", href: "/session" },
  { label: "Goals", section: "/goals", href: "/goals" },
] as const;

const ONBOARDING = "/onboarding";

/**
 * Quem ainda precisa do onboarding só vê as rotas dele. Quem já passou por ele continua
 * podendo abri-lo, porque o Diagnostic pode ser refeito.
 */
function isGated(user: CurrentUser, pathname: string) {
  const inOnboarding = pathname === ONBOARDING || pathname.startsWith(`${ONBOARDING}/`);
  return user.onboardingRequired && !inOnboarding;
}

type State =
  | { kind: "loading" }
  | { kind: "authenticated"; user: CurrentUser }
  | { kind: "error" };

export function AppShell({ children }: { children: ReactNode }) {
  const pathname = usePathname();
  const router = useRouter();
  const [state, setState] = useState<State>({ kind: "loading" });
  const [attempt, setAttempt] = useState(0);
  const [logoutFailed, setLogoutFailed] = useState(false);
  /**
   * Páginas com nota não salva, enquanto se pergunta se é para sair mesmo assim. Com o dono,
   * porque a sessão pode passar a ser de outra pessoa com a pergunta aberta.
   */
  const [unsaved, setUnsaved] = useState<{ userId: string; pages: string[] } | null>(null);

  // O proxy só vê se o cookie existe; quem sabe se a sessão vale é o backend.
  // O layout persiste entre navegações, então a checagem se repete a cada rota.
  useEffect(() => {
    const controller = new AbortController();
    fetchCurrentUser(controller.signal).then(
      (user) => {
        if (controller.signal.aborted) return;
        if (user) {
          setState({ kind: "authenticated", user });
          // Só a resposta recém-lida redireciona. Com o estado guardado, quem acabou de
          // concluir o onboarding voltaria para ele.
          if (isGated(user, pathname)) router.replace(ONBOARDING);
        } else {
          setState({ kind: "loading" });
          router.replace("/login");
        }
      },
      () => {
        if (controller.signal.aborted) return;
        // Uma falha passageira não tira da tela quem já foi verificado.
        setState((current) =>
          current.kind === "authenticated" && !isGated(current.user, pathname)
            ? current
            : { kind: "error" },
        );
      },
    );
    return () => controller.abort();
  }, [pathname, attempt, router]);

  function retry() {
    setState({ kind: "loading" });
    setAttempt((current) => current + 1);
  }

  async function handleLogout(userId: string) {
    setUnsaved(null);
    setLogoutFailed(false);
    try {
      await logout();
    } catch {
      setLogoutFailed(true);
      return;
    }
    discardDrafts(userId);
    setState({ kind: "loading" });
    router.replace("/login");
  }

  function requestLogout(userId: string) {
    const pages = pagesWithDraft(userId);
    if (pages.length > 0) setUnsaved({ userId, pages });
    else handleLogout(userId);
  }

  const gated = state.kind === "authenticated" && isGated(state.user, pathname);
  const visible = state.kind === "authenticated" && !gated;
  // No onboarding obrigatório, todo link do menu voltaria para a mesma página.
  const showMenu =
    state.kind === "authenticated" ? !state.user.onboardingRequired : !pathname.startsWith(ONBOARDING);

  return (
    <div className={styles.shell}>
      <header className={styles.sidebar}>
        <span className={styles.brand}>Axiom</span>
        {showMenu && (
          <nav aria-label="Principal">
            <ul className={styles.menu}>
              {MENU.map(({ label, section, href }) => {
                const active = pathname === section || pathname.startsWith(`${section}/`);
                return (
                  <li key={section}>
                    <Link href={href} aria-current={active ? "page" : undefined}>
                      {label}
                    </Link>
                  </li>
                );
              })}
            </ul>
          </nav>
        )}
        {state.kind === "authenticated" && (
          <div className={styles.user}>
            <span>{state.user.name}</span>
            {unsaved?.userId === state.user.id ? (
              <DiscardDraftsConfirmation
                pages={unsaved.pages}
                onDiscard={() => handleLogout(state.user.id)}
                onCancel={() => setUnsaved(null)}
              />
            ) : (
              <button
                type="button"
                className="button"
                onClick={() => requestLogout(state.user.id)}
              >
                Sair
              </button>
            )}
            {logoutFailed && (
              <p role="alert" className="form-error">
                Não foi possível sair. Tente de novo.
              </p>
            )}
          </div>
        )}
      </header>
      <main className={styles.content}>
        {(state.kind === "loading" || gated) && <p>Verificando sessão…</p>}
        {state.kind === "error" && (
          <>
            <p role="alert" className="form-error">
              Não foi possível verificar a sessão.
            </p>
            <p>
              <button type="button" className="button" onClick={retry}>
                Tentar de novo
              </button>
            </p>
          </>
        )}
        {/* Sem sessão confirmada ou antes do onboarding, a página fica oculta, mas continua
            na árvore: o Next valida o prerender dela. A key descarta o estado de outro usuário. */}
        <div
          key={state.kind === "authenticated" ? state.user.id : "anonymous"}
          hidden={!visible}
        >
          <StudyNoteDraftsProvider userId={state.kind === "authenticated" ? state.user.id : null}>
            {children}
          </StudyNoteDraftsProvider>
        </div>
      </main>
    </div>
  );
}
