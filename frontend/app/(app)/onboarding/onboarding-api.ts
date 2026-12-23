import type { MasteryState } from "@/components/mastery";
import { send } from "../../api";
import type { DiagnosticAnswers } from "../diagnostic/answers";

/**
 * Mastery State que cada resposta daria, pelo slug da Skill. A regra fica só no backend
 * (`MasteryRules`), que não grava nada aqui. Lança em qualquer falha.
 */
export async function previewMastery(
  answers: DiagnosticAnswers,
): Promise<Map<string, MasteryState>> {
  const path = "/api/diagnostic/preview";
  const response = await send("POST", path, { answers });
  if (!response.ok) throw new Error(`${path} respondeu HTTP ${response.status}`);
  const previews = (await response.json()) as { skill: string; state: MasteryState }[];
  return new Map(previews.map(({ skill, state }) => [skill, state]));
}

/**
 * Grava uma Evidence por Skill, todas ou nenhuma. Lança em qualquer falha. Repetir é seguro: o
 * backend ignora a resposta igual à última já gravada.
 */
export async function confirmDiagnostic(answers: DiagnosticAnswers): Promise<void> {
  const path = "/api/diagnostic";
  const response = await send("POST", path, { answers });
  if (!response.ok) throw new Error(`${path} respondeu HTTP ${response.status}`);
}
