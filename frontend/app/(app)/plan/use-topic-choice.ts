import { useEffect, useState } from "react";
import { fetchNextTopics, type NextTopic } from "../dashboard/next-topics-api";
import { fetchCurriculumTree } from "../roadmap/curriculum-api";

type TopicOption = { slug: string; title: string };

/** Grupo do seletor: os Topics sugeridos ou os de uma Learning Track. */
export type TopicGroup = { label: string; topics: TopicOption[] };

type State = { kind: "loading" } | { kind: "loaded"; groups: TopicGroup[] } | { kind: "error" };

export type TopicChoice = {
  state: State;
  /** Slug do Topic escolhido; começa no primeiro sugerido. null se não há Topics. */
  selected: string | null;
  select: (slug: string) => void;
  retry: () => void;
};

export function useTopicChoice(): TopicChoice {
  const [state, setState] = useState<State>({ kind: "loading" });
  const [choice, setChoice] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    Promise.all([
      // A sugestão é só um atalho: sem ela, ainda dá para escolher qualquer Topic.
      fetchNextTopics(controller.signal).catch((): NextTopic[] => []),
      fetchCurriculumTree(controller.signal),
    ]).then(
      ([suggested, tracks]) => {
        if (controller.signal.aborted) return;
        const groups = [
          { label: "Sugeridos agora", topics: suggested },
          ...tracks.map(({ title, skills }) => ({
            label: title,
            topics: skills.flatMap((skill) => skill.modules.flatMap((module) => module.topics)),
          })),
        ];
        setState({ kind: "loaded", groups: groups.filter(({ topics }) => topics.length > 0) });
      },
      () => {
        if (controller.signal.aborted) return;
        setState((current) => (current.kind === "loaded" ? current : { kind: "error" }));
      },
    );
    return () => controller.abort();
  }, [attempt]);

  return {
    state,
    selected: choice ?? (state.kind === "loaded" ? (state.groups[0]?.topics[0].slug ?? null) : null),
    select: setChoice,
    retry: () => {
      setState({ kind: "loading" });
      setAttempt((current) => current + 1);
    },
  };
}
