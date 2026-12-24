package com.axiom.curriculum;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Finds Topics that depend on themselves through others, which the database cannot reject. */
final class PrerequisiteCycle {

    private final Map<String, ? extends Collection<String>> prerequisites;
    private final List<String> path = new ArrayList<>();
    private final Set<String> cleared = new HashSet<>();

    private PrerequisiteCycle(Map<String, ? extends Collection<String>> prerequisites) {
        this.prerequisites = prerequisites;
    }

    /** One cycle, as {@code a -> b -> a}, if there is any. */
    static Optional<String> find(Map<String, ? extends Collection<String>> prerequisitesByTopic) {
        return findPath(prerequisitesByTopic).map(path -> String.join(" -> ", path));
    }

    /** The same, as {@code [a, b, a]}. The search follows the order of the map. */
    static Optional<List<String>> findPath(Map<String, ? extends Collection<String>> prerequisitesByTopic) {
        PrerequisiteCycle search = new PrerequisiteCycle(prerequisitesByTopic);
        return prerequisitesByTopic.keySet().stream()
                .filter(search::reachesCycle)
                .findFirst()
                .map(topic -> List.copyOf(search.path));
    }

    /** When true, {@code path} holds exactly the cycle. */
    private boolean reachesCycle(String topic) {
        if (cleared.contains(topic)) {
            return false;
        }
        int start = path.indexOf(topic);
        path.add(topic);
        if (start >= 0) {
            path.subList(0, start).clear();
            return true;
        }
        Collection<String> next = prerequisites.get(topic);
        if (next != null && next.stream().anyMatch(this::reachesCycle)) {
            return true;
        }
        path.removeLast();
        cleared.add(topic);
        return false;
    }
}
