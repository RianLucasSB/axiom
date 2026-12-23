package com.axiom.curriculum;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/** Top level of the shared curriculum. {@code id} is null until saved. */
@Table("learning_tracks")
record LearningTrack(@Id Long id, String slug, String title, TrackKind kind, int sortOrder) {
}
