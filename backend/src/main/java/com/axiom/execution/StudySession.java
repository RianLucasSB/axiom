package com.axiom.execution;

import java.time.Instant;
import java.util.UUID;

/**
 * A Study Session of the current user. {@code activityId} is null when it was started from the Topic itself,
 * {@code plannedDurationMinutes} when the user planned none. {@code actualDurationMinutes} and {@code endedAt} are set
 * only when completed.
 */
record StudySession(
        UUID id,
        StudySessionStatus status,
        String topicSlug,
        Long activityId,
        Integer plannedDurationMinutes,
        Integer actualDurationMinutes,
        Instant startedAt,
        Instant endedAt) {
}
