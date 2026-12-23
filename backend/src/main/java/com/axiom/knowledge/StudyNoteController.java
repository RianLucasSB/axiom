package com.axiom.knowledge;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Study Notes of the current user. Someone else's note gets the same 404 as one that does not exist. */
@RestController
@RequestMapping("/api/notes")
class StudyNoteController {

    /** Keeps a note a note, instead of a pasted book; storage is not the concern (docs/data-model-v1.md). */
    static final int MAX_CONTENT_LENGTH = 20_000;

    private final StudyNoteRepository notes;
    private final TopicCatalog topics;

    StudyNoteController(StudyNoteRepository notes, TopicCatalog topics) {
        this.notes = notes;
        this.topics = topics;
    }

    /** Both filters are optional and add up. A Topic or session that does not exist simply has no notes. */
    @GetMapping
    List<StudyNote> list(@RequestParam(required = false) String topicSlug,
            @RequestParam(required = false) UUID studySessionId) {
        if (topicSlug != null && topicSlug.indexOf('\0') >= 0) {
            return List.of();
        }
        return notes.findAll(topicSlug, studySessionId);
    }

    @GetMapping("/{id}")
    ResponseEntity<Object> get(@PathVariable UUID id) {
        return notes.findById(id).map(note -> ResponseEntity.ok((Object) note))
                .orElseGet(StudyNoteController::notFound);
    }

    @PostMapping
    ResponseEntity<Object> create(@RequestBody CreateRequest body) {
        StudyNoteType type = type(body.type());
        String content = content(body.content());
        long topicId = topicId(body);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(notes.create(topicId, body.studySessionId(), type, content));
    }

    /** Replaces type and content. The Topic and the session of a note do not change. */
    @PutMapping("/{id}")
    ResponseEntity<Object> update(@PathVariable UUID id, @RequestBody UpdateRequest body) {
        return notes.update(id, type(body.type()), content(body.content()))
                .map(note -> ResponseEntity.ok((Object) note)).orElseGet(StudyNoteController::notFound);
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Object> delete(@PathVariable UUID id) {
        return notes.delete(id) ? ResponseEntity.noContent().build() : notFound();
    }

    @ExceptionHandler
    ResponseEntity<Object> invalid(InvalidNoteException e) {
        return error(HttpStatus.BAD_REQUEST, e.code);
    }

    /** Malformed JSON or an id that is not a UUID. */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<Object> unreadable() {
        return error(HttpStatus.BAD_REQUEST, "invalid_request");
    }

    /** The session already determines the Topic, so a note taken in it also shows up in the notes of the Topic. */
    private long topicId(CreateRequest body) {
        if (body.topicSlug() == null && body.studySessionId() == null) {
            throw new InvalidNoteException("topic_or_session_required");
        }
        Long ofSlug = body.topicSlug() == null ? null : findTopicId(body.topicSlug());
        if (body.studySessionId() == null) {
            return ofSlug;
        }
        Long ofSession = notes.findTopicIdBySession(body.studySessionId())
                .orElseThrow(() -> new InvalidNoteException("invalid_study_session"));
        if (ofSlug != null && !ofSlug.equals(ofSession)) {
            throw new InvalidNoteException("invalid_topic");
        }
        return ofSession;
    }

    private Long findTopicId(String slug) {
        // The null character is not valid text for Postgres.
        if (slug.indexOf('\0') >= 0) {
            throw new InvalidNoteException("invalid_topic");
        }
        return topics.findIdBySlug(slug).orElseThrow(() -> new InvalidNoteException("invalid_topic"));
    }

    private static StudyNoteType type(String apiName) {
        return StudyNoteType.fromApiName(apiName).orElseThrow(() -> new InvalidNoteException("invalid_request"));
    }

    /** Not trimmed: leading spaces are meaningful in markdown. */
    private static String content(String content) {
        if (content == null || content.isBlank() || content.indexOf('\0') >= 0) {
            throw new InvalidNoteException("invalid_request");
        }
        if (content.length() > MAX_CONTENT_LENGTH) {
            throw new InvalidNoteException("content_too_long");
        }
        return content;
    }

    private static ResponseEntity<Object> notFound() {
        return error(HttpStatus.NOT_FOUND, "not_found");
    }

    private static ResponseEntity<Object> error(HttpStatus status, String code) {
        return ResponseEntity.status(status).body(Map.of("error", code));
    }

    /** {@code type} is a String, not the enum, because Jackson would also accept an ordinal such as {@code 2}. */
    record CreateRequest(String topicSlug, UUID studySessionId, String type, String content) {
    }

    record UpdateRequest(String type, String content) {
    }

    private static class InvalidNoteException extends RuntimeException {

        private final String code;

        InvalidNoteException(String code) {
            super(code);
            this.code = code;
        }
    }
}
