package com.axiom.execution;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Study Sessions of the current user. Someone else's session gets the same 404 as one that does not exist. */
@RestController
@RequestMapping("/api/sessions")
class StudySessionController {

    private static final int MAX_PLANNED_MINUTES = 24 * 60;

    private final StudySessionRepository sessions;
    private final ActivityRepository activities;
    private final ActivityCatalog catalog;

    StudySessionController(StudySessionRepository sessions, ActivityRepository activities, ActivityCatalog catalog) {
        this.sessions = sessions;
        this.activities = activities;
        this.catalog = catalog;
    }

    /** Starts from a Topic or from an Activity, which already determines the Topic: exactly one of the two. */
    @PostMapping
    ResponseEntity<Object> start(@RequestBody StartRequest body) {
        Integer planned = body.plannedDurationMinutes();
        if ((body.topicSlug() == null) == (body.activityId() == null)
                || planned != null && (planned < 1 || planned > MAX_PLANNED_MINUTES)) {
            return error(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        boolean fromActivity = body.activityId() != null;
        Optional<Long> topicId = fromActivity
                ? activities.findTopicId(body.activityId()) : findTopicId(body.topicSlug());
        String invalidOrigin = fromActivity ? "invalid_activity" : "invalid_topic";
        if (topicId.isEmpty()) {
            return error(HttpStatus.BAD_REQUEST, invalidOrigin);
        }
        try {
            return sessions.start(topicId.get(), body.activityId(), planned)
                    .map(session -> ResponseEntity.status(HttpStatus.CREATED).body((Object) session))
                    .orElseGet(() -> error(HttpStatus.CONFLICT, "session_already_in_progress"));
        } catch (DataIntegrityViolationException e) {
            // The origin was deleted after it was read.
            return error(HttpStatus.BAD_REQUEST, invalidOrigin);
        }
    }

    @GetMapping("/{id}")
    ResponseEntity<Object> read(@PathVariable UUID id) {
        return sessions.find(id).map(session -> ResponseEntity.ok((Object) session))
                .orElseGet(() -> error(HttpStatus.NOT_FOUND, "not_found"));
    }

    /** The session that makes a start answer 409. Having none is normal: 204, not an error. */
    @GetMapping("/active")
    ResponseEntity<Object> active() {
        return sessions.findActive().map(session -> ResponseEntity.ok((Object) session))
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/{id}/pause")
    ResponseEntity<Object> pause(@PathVariable UUID id) {
        return changed(id, sessions.pause(id), "session_not_in_progress");
    }

    @PostMapping("/{id}/resume")
    ResponseEntity<Object> resume(@PathVariable UUID id) {
        return changed(id, sessions.resume(id), "session_not_paused");
    }

    /** Accepts a paused session too. */
    @PostMapping("/{id}/finish")
    ResponseEntity<Object> finish(@PathVariable UUID id) {
        return changed(id, sessions.finish(id), "session_not_in_progress");
    }

    /** Malformed JSON or an id that is not a UUID. */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<Object> unreadable() {
        return error(HttpStatus.BAD_REQUEST, "invalid_request");
    }

    private ResponseEntity<Object> changed(UUID id, Optional<StudySession> session, String conflict) {
        return session.map(changed -> ResponseEntity.ok((Object) changed))
                .orElseGet(() -> sessions.exists(id)
                        ? error(HttpStatus.CONFLICT, conflict)
                        : error(HttpStatus.NOT_FOUND, "not_found"));
    }

    private Optional<Long> findTopicId(String slug) {
        // The null character is not valid text for Postgres.
        return slug.indexOf('\0') >= 0 ? Optional.empty() : catalog.findTopicId(slug);
    }

    private static ResponseEntity<Object> error(HttpStatus status, String code) {
        return ResponseEntity.status(status).body(Map.of("error", code));
    }

    record StartRequest(String topicSlug, Long activityId, Integer plannedDurationMinutes) {
    }
}
