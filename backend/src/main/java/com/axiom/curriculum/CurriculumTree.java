package com.axiom.curriculum;

import java.util.List;

/** What {@code GET /api/curriculum/tree} answers. Every list is in curriculum order, and empty when there is nothing. */
record CurriculumTree(List<TrackNode> tracks) {

    /** {@code kind} lets the client keep English apart from the technical workload (CONTEXT.md). */
    record TrackNode(long id, String slug, String title, TrackKind kind, List<SkillNode> skills) {
    }

    record SkillNode(long id, String slug, String title, String description, List<ModuleNode> modules) {
    }

    record ModuleNode(long id, String slug, String title, List<TopicNode> topics) {
    }

    record TopicNode(long id, String slug, String title, Difficulty difficulty, int estimatedHours) {
    }
}
