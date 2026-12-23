package com.axiom.execution;

import java.time.Instant;
import java.util.UUID;

/**
 * A Study Session of the current user. {@code activityId} and {@code activityTitle} are null when it was started from
 * the Topic itself, {@code plannedDurationMinutes} when the user planned none. {@code actualDurationMinutes} and
 * {@code endedAt} are set only when completed.
 *
 * <p>{@code elapsedSeconds} is the studied time, without pauses, at {@code serverTime}. While in progress, a timer shows
 * it plus the time since {@code serverTime}; otherwise it does not change.
 */
record StudySession(
        UUID id,
        StudySessionStatus status,
        String topicSlug,
        String topicTitle,
        Long activityId,
        String activityTitle,
        Integer plannedDurationMinutes,
        Integer actualDurationMinutes,
        Instant startedAt,
        Instant endedAt,
        long elapsedSeconds,
        Instant serverTime) {
}
