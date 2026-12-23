package com.axiom.execution;

import java.time.LocalDate;
import java.util.UUID;

/** An item of the current user's checklist for one day. {@code sourceActivityId} is null when it is standalone. */
record Task(UUID id, LocalDate date, String title, Long sourceActivityId, TaskStatus status) {
}
