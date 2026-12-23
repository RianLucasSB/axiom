package com.axiom.execution;

/**
 * Progress of one user on an Activity. It is content progress and never changes a Mastery State (ADR-0003). Stored by
 * name in {@code user_activity_statuses.status}, which has a matching check constraint.
 */
enum ActivityStatus {
    NOT_STARTED,
    IN_PROGRESS,
    DONE
}
