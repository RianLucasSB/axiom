package com.axiom.execution;

/** Kind of work of an Activity. Stored by name in {@code activities.type}, which has a matching check constraint. */
enum ActivityType {
    COURSE,
    BOOK,
    VIDEO,
    ARTICLE,
    DOCS,
    PRACTICE
}
