package com.axiom.assessment;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * The user's self-assessment of a Skill in the Diagnostic. Stored by name in {@code evidence.diagnostic_answer}, which
 * has a matching check constraint; the API uses the same names in lower case.
 */
enum DiagnosticAnswer {
    NEVER_SEEN("Nunca vi"),
    SEEN_NOT_MASTERED("Já vi, não domino"),
    PARTIALLY_MASTERED("Domino parcialmente"),
    WELL_MASTERED("Domino bem");

    private final String label;

    DiagnosticAnswer(String label) {
        this.label = label;
    }

    /** What the evidence says to a person reading the history. */
    String summary() {
        return "Autoavaliação no Diagnostic: " + label;
    }

    String apiName() {
        return name().toLowerCase(Locale.ROOT);
    }

    static Optional<DiagnosticAnswer> fromApiName(String apiName) {
        return Arrays.stream(values())
                .filter(answer -> answer.apiName().equals(apiName)).findFirst();
    }
}
