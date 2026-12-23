package com.axiom.curriculum;

/**
 * Separates the English Track from the technical ones: its hours are never added to the technical workload
 * (CONTEXT.md). Stored by name in {@code learning_tracks.kind}, which has a matching check constraint.
 */
enum TrackKind {
    TECHNICAL,
    ENGLISH
}
