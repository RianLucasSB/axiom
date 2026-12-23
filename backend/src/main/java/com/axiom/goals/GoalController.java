package com.axiom.goals;

import java.time.LocalDate;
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
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Goals of the current user. Someone else's goal gets the same 404 as one that does not exist. */
@RestController
@RequestMapping("/api/goals")
class GoalController {

    private static final int MAX_TITLE_LENGTH = 200;
    private static final int MAX_DESCRIPTION_LENGTH = 2000;
    private static final int MAX_YEAR = 9999;

    private final GoalRepository goals;
    private final CareerTrackRepository careerTracks;

    GoalController(GoalRepository goals, CareerTrackRepository careerTracks) {
        this.goals = goals;
        this.careerTracks = careerTracks;
    }

    @GetMapping
    List<Goal> list() {
        return goals.findAll();
    }

    @GetMapping("/{id}")
    ResponseEntity<Object> get(@PathVariable UUID id) {
        return goals.findById(id).map(goal -> ResponseEntity.ok((Object) goal)).orElseGet(GoalController::notFound);
    }

    @PostMapping
    ResponseEntity<Object> create(@RequestBody GoalRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(goals.create(validate(body)));
    }

    /** Replaces the whole goal: an optional field left out is cleared. */
    @PutMapping("/{id}")
    ResponseEntity<Object> update(@PathVariable UUID id, @RequestBody GoalRequest body) {
        return goals.update(id, validate(body))
                .map(goal -> ResponseEntity.ok((Object) goal)).orElseGet(GoalController::notFound);
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Object> delete(@PathVariable UUID id) {
        return goals.delete(id) ? ResponseEntity.noContent().build() : notFound();
    }

    @ExceptionHandler
    ResponseEntity<Object> invalid(InvalidGoalException e) {
        return error(HttpStatus.BAD_REQUEST, e.code);
    }

    /** Malformed JSON, unknown priority, invalid date or an id that is not a UUID. */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<Object> unreadable() {
        return error(HttpStatus.BAD_REQUEST, "invalid_request");
    }

    private GoalRepository.Values validate(GoalRequest body) {
        String title = clean(body.title(), MAX_TITLE_LENGTH);
        String description = clean(body.description(), MAX_DESCRIPTION_LENGTH);
        LocalDate targetDate = body.targetDate();
        if (title == null || body.priority() == null
                || targetDate != null && (targetDate.getYear() < 1 || targetDate.getYear() > MAX_YEAR)) {
            throw new InvalidGoalException("invalid_request");
        }
        String careerTrackId = body.careerTrackId();
        // The null character is not valid text for Postgres.
        if (careerTrackId == null || careerTrackId.indexOf('\0') >= 0 || !careerTracks.exists(careerTrackId)) {
            throw new InvalidGoalException("invalid_career_track");
        }
        return new GoalRepository.Values(title, description, body.priority(), targetDate, careerTrackId);
    }

    /** Null when there is no text. */
    private static String clean(String text, int maxLength) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String stripped = text.strip();
        if (stripped.length() > maxLength || stripped.indexOf('\0') >= 0) {
            throw new InvalidGoalException("invalid_request");
        }
        return stripped;
    }

    private static ResponseEntity<Object> notFound() {
        return error(HttpStatus.NOT_FOUND, "not_found");
    }

    private static ResponseEntity<Object> error(HttpStatus status, String code) {
        return ResponseEntity.status(status).body(Map.of("error", code));
    }

    record GoalRequest(String title, String description, GoalPriority priority, LocalDate targetDate,
            String careerTrackId) {
    }

    private static class InvalidGoalException extends RuntimeException {

        private final String code;

        InvalidGoalException(String code) {
            super(code);
            this.code = code;
        }
    }
}
