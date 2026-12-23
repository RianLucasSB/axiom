package com.axiom.execution;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import com.axiom.execution.ActivityEditor.ActivityValues;

/** Manual changes to Activities. They are only ever visible to the user who makes them. */
@RestController
class ActivityEditController {

    private static final int MAX_TITLE_LENGTH = 200;
    /** The longest Topic, 1000 hours: a generated Activity can always be saved again with its own duration. */
    private static final int MAX_MINUTES = 1000 * 60;

    private final ActivityEditor editor;
    private final ActivityCatalog catalog;

    ActivityEditController(ActivityEditor editor, ActivityCatalog catalog) {
        this.editor = editor;
        this.catalog = catalog;
    }

    @PostMapping("/api/topics/{slug}/activities")
    ResponseEntity<Object> create(@PathVariable String slug, @RequestBody ActivityRequest body) {
        ActivityValues values = validate(body);
        return catalog.findTopicId(slug)
                .map(topicId -> ResponseEntity.status(HttpStatus.CREATED).body((Object) editor.create(topicId, values)))
                .orElseGet(ActivityEditController::notFound);
    }

    @PutMapping("/api/activities/{id}")
    ResponseEntity<Object> update(@PathVariable long id, @RequestBody ActivityRequest body) {
        return editor.update(id, validate(body))
                .map(activity -> ResponseEntity.ok((Object) activity)).orElseGet(ActivityEditController::notFound);
    }

    @DeleteMapping("/api/activities/{id}")
    ResponseEntity<Object> delete(@PathVariable long id) {
        return editor.delete(id) ? ResponseEntity.noContent().build() : notFound();
    }

    /** An invalid value, a body that cannot be read or an id that is not a number. */
    @ExceptionHandler({InvalidActivityException.class, HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class})
    ResponseEntity<Object> invalid() {
        return error(HttpStatus.BAD_REQUEST, "invalid_request");
    }

    /** Values were validated before, so the Topic or the Activity was deleted by a simultaneous request. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Object> isGone() {
        return notFound();
    }

    private static ActivityValues validate(ActivityRequest body) {
        String title = body.title() == null ? "" : body.title().strip();
        BigDecimal minutes = body.estimatedDurationMinutes();
        // The null character is not valid text for Postgres.
        if (title.isEmpty() || title.length() > MAX_TITLE_LENGTH || title.indexOf('\0') >= 0
                || minutes == null || minutes.signum() <= 0 || minutes.compareTo(BigDecimal.valueOf(MAX_MINUTES)) > 0
                || minutes.stripTrailingZeros().scale() > 0) {
            throw new InvalidActivityException();
        }
        return new ActivityValues(named(ActivityType.values(), body.type()), title, minutes.intValue(),
                named(ActivityPriority.values(), body.priority()));
    }

    private static <E extends Enum<E>> E named(E[] values, String name) {
        return Arrays.stream(values).filter(value -> value.name().equals(name)).findFirst()
                .orElseThrow(InvalidActivityException::new);
    }

    private static ResponseEntity<Object> notFound() {
        return error(HttpStatus.NOT_FOUND, "not_found");
    }

    private static ResponseEntity<Object> error(HttpStatus status, String code) {
        return ResponseEntity.status(status).body(Map.of("error", code));
    }

    /**
     * Strings because Jackson would also accept an ordinal for an enum, and a BigDecimal because it would cut the
     * decimals off for an integer.
     */
    record ActivityRequest(String type, String title, BigDecimal estimatedDurationMinutes, String priority) {
    }

    private static class InvalidActivityException extends RuntimeException {
    }
}
