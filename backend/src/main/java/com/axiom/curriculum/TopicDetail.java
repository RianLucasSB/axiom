package com.axiom.curriculum;

import java.util.List;

/**
 * What {@code GET /api/topics/{slug}} answers: the shared definition of a Topic, where it sits in the curriculum and the
 * content progress of the current user on it, on its resources and on its prerequisites. Has no Mastery.
 */
record TopicDetail(
        long id,
        String slug,
        String title,
        Difficulty difficulty,
        int estimatedHours,
        TrackRef learningTrack,
        Ref skill,
        Ref module,
        List<Objective> learningObjectives,
        List<Resource> learningResources,
        List<PrerequisiteRef> prerequisites,
        TopicProgress progress) {

    record TrackRef(long id, String slug, String title, TrackKind kind) {
    }

    record Ref(long id, String slug, String title) {
    }

    record Objective(long id, String description) {
    }

    /** {@code url} and {@code notes} are null when the resource has none. */
    record Resource(long id, ResourceType type, String title, String url, ResourcePriority priority, String notes,
            ProgressStatus status) {
    }
}
