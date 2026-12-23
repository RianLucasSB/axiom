package com.axiom.curriculum;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Content progress, never Mastery. Stored by name in {@code user_topic_progress.status}, which has a matching check
 * constraint; the API uses the same names in lower case.
 */
enum ProgressStatus {
    NOT_STARTED,
    IN_PROGRESS,
    DONE;

    @JsonValue
    String apiName() {
        return name().toLowerCase(Locale.ROOT);
    }

    static Optional<ProgressStatus> fromApiName(String apiName) {
        return Arrays.stream(values()).filter(status -> status.apiName().equals(apiName)).findFirst();
    }
}
