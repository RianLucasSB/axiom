package com.axiom.curriculum;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Content progress of a Topic or of a Learning Resource, never Mastery. Stored by name in
 * {@code user_topic_progress.status} and {@code user_resource_statuses.status}, which have matching check constraints;
 * the API uses the same names in lower case.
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
