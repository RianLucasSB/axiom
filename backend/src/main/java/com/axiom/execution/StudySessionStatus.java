package com.axiom.execution;

import java.util.Locale;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Stored by name in {@code study_sessions.status}, which has a matching check constraint; the API uses the same names
 * in lower case.
 */
enum StudySessionStatus {
    IN_PROGRESS,
    PAUSED,
    COMPLETED;

    @JsonValue
    String apiName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
