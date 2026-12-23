package com.axiom.curriculum;

import java.util.List;

/**
 * What {@code GET /api/curriculum/progress} answers: content progress of the current user, never Mastery (ADR-0003).
 * There is no total across tracks, because English is never added to the technical ones (CONTEXT.md).
 */
record TrackProgress(List<Track> tracks) {

    record Track(long id, String slug, String title, TrackKind kind, int doneTopics, int totalTopics) {
    }
}
