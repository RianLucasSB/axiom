"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { fetchActiveSession } from "./[id]/session-api";
import styles from "./[id]/session.module.css";

/** Leva à sessão em andamento ou pausada; sem nenhuma, explica como começar. */
export function ActiveSession() {
  const router = useRouter();
  const [state, setState] = useState<"loading" | "none" | "error">("loading");
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    fetchActiveSession(controller.signal).then(
      (reading) => {
        if (controller.signal.aborted) return;
        if (reading) router.replace(`/session/${reading.session.id}`);
        else setState("none");
      },
      () => {
        if (!controller.signal.aborted) setState("error");
      },
    );
    return () => controller.abort();
  }, [attempt, router]);

  if (state === "loading") return <p>Procurando a sessão atual…</p>;
  if (state === "error") {
    return (
      <>
        <p role="alert" className="form-error">
          Não foi possível verificar se há uma Study Session em andamento.
        </p>
        <p>
          <button
            type="button"
            className="button"
            onClick={() => {
              setState("loading");
              setAttempt((current) => current + 1);
            }}
          >
            Tentar de novo
          </button>
        </p>
      </>
    );
  }
  return (
    <section className={styles.empty}>
      <h1>Nenhuma Study Session em andamento</h1>
      <p className={styles.muted}>
        Quando você tiver uma sessão em andamento ou pausada, ela aparece aqui.
      </p>
      <Link href="/roadmap" className="button">
        Ir para o Roadmap
      </Link>
    </section>
  );
}
