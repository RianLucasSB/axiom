package com.axiom.execution;

import java.time.LocalDate;
import java.util.UUID;

/**
 * A completed Study Session of the current user, as listed in the recent history. {@code endedOn} is the day it was
 * finished, in the user's timezone. {@code activityTitle} is null when the session has no Activity, because it was
 * started from the Topic or because the user removed the Activity; {@code plannedDurationMinutes} is null when the user
 * planned none. {@code actualDurationMinutes} does not include pauses.
 */
record RecentStudySession(
        UUID id,
        String topicSlug,
        String topicTitle,
        String activityTitle,
        LocalDate endedOn,
        Integer plannedDurationMinutes,
        int actualDurationMinutes) {
}
