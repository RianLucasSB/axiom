import type { LearningTrack, Skill } from "../roadmap/curriculum-api";

/** Os valores são os de `answer` em `POST /api/skills/{slug}/diagnostic`. */
export const ANSWER_OPTIONS = [
  { value: "never_seen", label: "Nunca vi" },
  { value: "seen_not_mastered", label: "Já vi, não domino" },
  { value: "partially_mastered", label: "Domino parcialmente" },
  { value: "well_mastered", label: "Domino bem" },
] as const;

export type DiagnosticAnswer = (typeof ANSWER_OPTIONS)[number]["value"];

/** Resposta por slug da Skill. Uma Skill sem resposta não tem chave. */
export type DiagnosticAnswers = { readonly [skillSlug: string]: DiagnosticAnswer | undefined };

export function countAnswered(skills: Skill[], answers: DiagnosticAnswers): number {
  return skills.filter((skill) => answers[skill.slug]).length;
}

/** Learning Tracks com alguma Skill sem resposta, e quantas faltam em cada uma. */
export function findUnanswered(tracks: LearningTrack[], answers: DiagnosticAnswers) {
  return tracks
    .map((track) => ({
      title: track.title,
      missing: track.skills.length - countAnswered(track.skills, answers),
    }))
    .filter(({ missing }) => missing > 0);
}
