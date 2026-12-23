package com.axiom.execution;

import java.time.LocalDate;

/**
 * Time the current user studied in the week from {@code weekStart} (Monday) to {@code weekEnd} (Sunday), both in their
 * {@code timezone}. The total is also split by kind of track, because English is never counted as part of the technical
 * hours (CONTEXT.md).
 */
record WeeklyStudyTime(
        LocalDate weekStart,
        LocalDate weekEnd,
        String timezone,
        long totalSeconds,
        long technicalSeconds,
        long englishSeconds) {
}
