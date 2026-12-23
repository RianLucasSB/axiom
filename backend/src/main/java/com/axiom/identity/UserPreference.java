package com.axiom.identity;

import java.math.BigDecimal;
import java.time.LocalTime;

/** Study preferences of a {@link User}. Every value is null until the user sets it. */
record UserPreference(LocalTime studyWindowStart, LocalTime studyWindowEnd, BigDecimal weeklyHoursTarget) {
}
