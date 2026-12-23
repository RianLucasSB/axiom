package com.axiom.goals;

import java.time.LocalDate;
import java.util.UUID;

/** A professional goal of the current user. {@code description} and {@code targetDate} may be null. */
record Goal(UUID id, String title, String description, GoalPriority priority, LocalDate targetDate,
        String careerTrackId) {
}
