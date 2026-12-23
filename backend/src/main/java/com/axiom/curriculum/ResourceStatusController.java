package com.axiom.curriculum;

import java.util.Map;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestController
class ResourceStatusController {

    private final LearningResourceRepository resources;
    private final ResourceStatusRepository statuses;

    ResourceStatusController(LearningResourceRepository resources, ResourceStatusRepository statuses) {
        this.resources = resources;
        this.statuses = statuses;
    }

    @PutMapping("/api/resources/{id}/status")
    ResponseEntity<Object> update(@PathVariable long id, @RequestBody StatusRequest body) {
        Optional<ProgressStatus> status = ProgressStatus.fromApiName(body.status());
        if (status.isEmpty()) {
            return error(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        if (!resources.existsById(id)) {
            return error(HttpStatus.NOT_FOUND, "not_found");
        }
        statuses.save(id, status.get());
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

    record StatusResponse(ProgressStatus status) {
    }
}
