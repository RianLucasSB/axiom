package com.axiom.curriculum;

/** Kind of a Learning Resource. Stored by name in {@code learning_resources.type}, which has a matching check constraint. */
enum ResourceType {
    COURSE,
    BOOK,
    VIDEO,
    ARTICLE,
    DOCS,
    PRACTICE
}
