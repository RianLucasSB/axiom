package com.axiom.curriculum;

import java.time.Instant;

/**
 * Content progress of the current user on a Topic. {@code startedAt} is null only when not started; {@code completedAt}
 * is set only when done.
 */
record TopicProgress(ProgressStatus status, Instant startedAt, Instant completedAt) {

    /** What a Topic without a saved row means. */
    static final TopicProgress NOT_STARTED = new TopicProgress(ProgressStatus.NOT_STARTED, null, null);
}
