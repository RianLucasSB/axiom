package com.axiom.assessment;

import java.util.Locale;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * How well a user masters a Skill. Always derived from Evidence by {@link MasteryRules}, never set directly (ADR-0003).
 * Stored by name in {@code user_skill_mastery.state}, which has a matching check constraint; the API uses the same names
 * in lower case.
 */
enum MasteryState {
    NOT_STARTED,
    LEARNING,
    NEEDS_REINFORCEMENT,
    MASTERED;

    @JsonValue
    String apiName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
