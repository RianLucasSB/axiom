package com.axiom.execution;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestController
class ActivityController {

    private final ActivityRepository activities;
    private final ActivityCatalog catalog;

    ActivityController(ActivityRepository activities, ActivityCatalog catalog) {
        this.activities = activities;
        this.catalog = catalog;
    }

    /** A Topic without Activities answers with an empty list; one that does not exist, with 404. */
    @GetMapping("/api/topics/{slug}/activities")
    ResponseEntity<Object> activities(@PathVariable String slug) {
        if (!catalog.topicExists(slug)) {
            return error(HttpStatus.NOT_FOUND, "not_found");
        }
        return ResponseEntity.ok(activities.findByTopicSlug(slug));
    }

    /** Changes only the current user's status. Tasks linked to the Activity stay as they are. */
    @PutMapping("/api/activities/{id}/status")
    ResponseEntity<Object> updateStatus(@PathVariable long id, @RequestBody StatusRequest body) {
        Optional<ActivityStatus> status = Arrays.stream(ActivityStatus.values())
                .filter(value -> value.name().equals(body.status())).findFirst();
        if (status.isEmpty()) {
            return error(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        if (catalog.findTitle(id).isEmpty()) {
            return error(HttpStatus.NOT_FOUND, "not_found");
        }
        activities.saveStatus(id, status.get());
        return ResponseEntity.ok(new StatusResponse(status.get()));
    }

    /** The body cannot be read, or the id is not a number. */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<Object> unreadableRequest() {
        return error(HttpStatus.BAD_REQUEST, "invalid_request");
    }

    private static ResponseEntity<Object> error(HttpStatus status, String code) {
        return ResponseEntity.status(status).body(Map.of("error", code));
    }

    /** A String, not the enum, because Jackson would also accept an ordinal such as {@code 2}. */
    record StatusRequest(String status) {
    }

    record StatusResponse(ActivityStatus status) {
    }
}
