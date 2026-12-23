package com.axiom.curriculum;

import java.time.Instant;

/**
 * Content progress of the current user on a Topic. {@code completedAt} is set only when done.
 * {@code startedAt} is null when not started, and also when the Topic is in progress only because of its Activities.
 */
record TopicProgress(ProgressStatus status, Instant startedAt, Instant completedAt) {

    /** What a Topic without a saved row or started Activities means. */
    static final TopicProgress NOT_STARTED = new TopicProgress(ProgressStatus.NOT_STARTED, null, null);
}
