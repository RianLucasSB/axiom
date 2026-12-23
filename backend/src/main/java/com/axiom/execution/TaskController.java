package com.axiom.execution;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;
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

/** The current user's plan of the day. Someone else's Task gets the same 404 as one that does not exist. */
@RestController
@RequestMapping("/api/tasks")
class TaskController {

    private static final int MAX_TITLE_LENGTH = 200;
    private static final int MAX_YEAR = 9999;

    private final TaskRepository tasks;
    private final ActivityRepository activities;

    TaskController(TaskRepository tasks, ActivityRepository activities) {
        this.tasks = tasks;
        this.activities = activities;
    }

    /** Takes exactly one of the two: a day, or any day of a week that goes from Monday to Sunday. */
    @GetMapping
    List<Task> list(@RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate date,
            @RequestParam(required = false) @DateTimeFormat(iso = ISO.DATE) LocalDate week) {
        if ((date == null) == (week == null)) {
            throw new InvalidTaskException("invalid_request");
        }
        if (date != null) {
            requireSupported(date);
            return tasks.findBetween(date, date);
        }
        requireSupported(week);
        LocalDate monday = week.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return tasks.findBetween(monday, monday.plusDays(6));
    }

    /** With {@code sourceActivityId}, the title is optional and defaults to the Activity's. */
    @PostMapping
    ResponseEntity<Object> create(@RequestBody TaskRequest body) {
        requireSupported(body.date());
        String title = clean(body.title());
        Long activityId = body.sourceActivityId();
        if (activityId != null) {
            String activityTitle = activities.find(activityId).map(Activity::title)
                    .orElseThrow(() -> new InvalidTaskException("invalid_activity"));
            title = title == null ? activityTitle : title;
        }
        if (title == null) {
            throw new InvalidTaskException("invalid_request");
        }
        return tasks.create(body.date(), title, activityId)
                .map(task -> ResponseEntity.status(HttpStatus.CREATED).body((Object) task))
                .orElseGet(() -> error(HttpStatus.CONFLICT, "activity_already_planned"));
    }

    @PutMapping("/{id}/status")
    ResponseEntity<Object> updateStatus(@PathVariable UUID id, @RequestBody StatusRequest body) {
        TaskStatus status = Arrays.stream(TaskStatus.values())
                .filter(value -> value.name().equals(body.status())).findFirst()
                .orElseThrow(() -> new InvalidTaskException("invalid_request"));
        return tasks.updateStatus(id, status)
                .map(task -> ResponseEntity.ok((Object) task)).orElseGet(TaskController::notFound);
    }

    @DeleteMapping("/{id}")
    ResponseEntity<Object> delete(@PathVariable UUID id) {
        return tasks.delete(id) ? ResponseEntity.noContent().build() : notFound();
    }

    @ExceptionHandler
    ResponseEntity<Object> invalid(InvalidTaskException e) {
        return error(HttpStatus.BAD_REQUEST, e.code);
    }

    /** Malformed JSON, invalid date or an id that is not a UUID. */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<Object> unreadable() {
        return error(HttpStatus.BAD_REQUEST, "invalid_request");
    }

    /** The Activity was deleted after its title was read. Everything else the database checks was validated before. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Object> activityIsGone() {
        return error(HttpStatus.BAD_REQUEST, "invalid_activity");
    }

    private static void requireSupported(LocalDate date) {
        if (date == null || date.getYear() < 1 || date.getYear() > MAX_YEAR) {
            throw new InvalidTaskException("invalid_request");
        }
    }

    /** Null when there is no text. */
    private static String clean(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String stripped = text.strip();
        // The null character is not valid text for Postgres.
        if (stripped.length() > MAX_TITLE_LENGTH || stripped.indexOf('\0') >= 0) {
            throw new InvalidTaskException("invalid_request");
        }
        return stripped;
    }

    private static ResponseEntity<Object> notFound() {
        return error(HttpStatus.NOT_FOUND, "not_found");
    }

    private static ResponseEntity<Object> error(HttpStatus status, String code) {
        return ResponseEntity.status(status).body(Map.of("error", code));
    }

    record TaskRequest(LocalDate date, String title, Long sourceActivityId) {
    }

    /** A String, not the enum, because Jackson would also accept an ordinal such as {@code 1}. */
    record StatusRequest(String status) {
    }

    private static class InvalidTaskException extends RuntimeException {

        private final String code;

        InvalidTaskException(String code) {
            super(code);
            this.code = code;
        }
    }
}
