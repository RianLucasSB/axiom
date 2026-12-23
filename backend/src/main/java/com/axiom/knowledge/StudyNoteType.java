package com.axiom.knowledge;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Stored by name in {@code study_notes.type}, which has a matching check constraint; the API uses the same names in
 * lower case.
 */
enum StudyNoteType {
    SUMMARY,
    EXPLANATION,
    QUESTION,
    EXAMPLE;

    @JsonValue
    String apiName() {
        return name().toLowerCase(Locale.ROOT);
    }

    static Optional<StudyNoteType> fromApiName(String apiName) {
        return Arrays.stream(values()).filter(type -> type.apiName().equals(apiName)).findFirst();
    }
}
