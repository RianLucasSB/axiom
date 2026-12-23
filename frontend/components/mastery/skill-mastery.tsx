"use client";

import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from "react";
import { fetchMastery, type MasteryState } from "./mastery-api";
import { MasteryBadge } from "./mastery-badge";
import styles from "./mastery-badge.module.css";

type Masteries =
  | { kind: "loading" }
  | { kind: "loaded"; bySkill: Map<string, MasteryState> }
  | { kind: "error" };

const MasteryContext = createContext<Masteries>({ kind: "loading" });
const ReloadContext = createContext<() => Promise<void>>(async () => {});

/**
 * Busca o Mastery uma vez para todos os `SkillMasteryBadge` abaixo. É uma requisição à parte
 * da do currículo: se ela falhar ou demorar, o resto da página funciona normalmente.
 */
export function MasteryProvider({ children }: { children: ReactNode }) {
  const [masteries, setMasteries] = useState<Masteries>({ kind: "loading" });

  useEffect(() => {
    const controller = new AbortController();
    fetchMastery(controller.signal).then(
      (bySkill) => {
        if (!controller.signal.aborted) setMasteries({ kind: "loaded", bySkill });
      },
      () => {
        if (controller.signal.aborted) return;
        // O efeito roda de novo ao voltar para a página: uma falha nessa hora
        // não tira da tela o Mastery já carregado.
        setMasteries((current) => (current.kind === "loaded" ? current : { kind: "error" }));
      },
    );
    return () => controller.abort();
  }, []);

  const reload = useCallback(async () => {
    try {
      setMasteries({ kind: "loaded", bySkill: await fetchMastery() });
    } catch {
      // Continua valendo o Mastery já carregado.
    }
  }, []);

  return (
    <MasteryContext value={masteries}>
      <ReloadContext value={reload}>{children}</ReloadContext>
    </MasteryContext>
  );
}

/** Busca o Mastery de novo, para quando surge uma Skill. A promessa nunca falha. */
export function useReloadMastery(): () => Promise<void> {
  return useContext(ReloadContext);
}

/** Badge da Skill com esse slug, a partir do `MasteryProvider` acima dele. */
export function SkillMasteryBadge({ skill }: { skill: string }) {
  const masteries = useContext(MasteryContext);
  if (masteries.kind === "loading") return null;
  const state = masteries.kind === "loaded" ? masteries.bySkill.get(skill) : undefined;
  // Sem resposta, o estado é desconhecido. Mostrar Not Started seria afirmar que não há Evidence.
  if (!state) return <span className={styles.unavailable}>Mastery indisponível</span>;
  return <MasteryBadge state={state} />;
}
