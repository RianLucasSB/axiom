package com.axiom.execution;

/** An Activity as seen by the current user: the definition may be shared, {@code status} is theirs. */
record Activity(
        long id,
        ActivityType type,
        String title,
        int estimatedDurationMinutes,
        ActivityPriority priority,
        ActivityStatus status) {
}
