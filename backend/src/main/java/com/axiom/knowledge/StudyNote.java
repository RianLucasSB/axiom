package com.axiom.knowledge;

import java.time.Instant;
import java.util.UUID;

/**
 * A Study Note of the current user. {@code content} is plain markdown, exactly as written. {@code studySessionId} is
 * null when the note was not taken during a session. {@code topicSlug} is only null for a row written outside the API
 * without a Topic, which the table allows.
 */
record StudyNote(
        UUID id,
        StudyNoteType type,
        String content,
        String topicSlug,
        UUID studySessionId,
        Instant createdAt) {
}
