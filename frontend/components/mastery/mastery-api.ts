/** Estado de domínio de uma Skill, derivado de Evidence (ADR-0003). Não é progresso de conteúdo. */
export type MasteryState = "not_started" | "learning" | "needs_reinforcement" | "mastered";

/** `skill` é o slug. */
type Mastery = { skill: string; state: MasteryState };

/** Mastery State de cada Skill do currículo, pelo slug. Lança em qualquer falha. */
export async function fetchMastery(signal?: AbortSignal): Promise<Map<string, MasteryState>> {
  const path = "/api/skills/mastery";
  const response = await fetch(path, { cache: "no-store", signal });
  if (!response.ok) {
    // Sem ler o corpo, o navegador mantém a requisição aberta mesmo depois da resposta.
    await response.text();
    throw new Error(`${path} respondeu HTTP ${response.status}`);
  }
  const masteries = (await response.json()) as Mastery[];
  return new Map(masteries.map(({ skill, state }) => [skill, state]));
}
