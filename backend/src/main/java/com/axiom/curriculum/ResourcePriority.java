package com.axiom.curriculum;

/**
 * Role of a Learning Resource in its Topic. Stored by name in {@code learning_resources.priority}, which has a
 * matching check constraint.
 */
enum ResourcePriority {
    PRIMARY,
    COMPLEMENTARY,
    PRACTICE
}
