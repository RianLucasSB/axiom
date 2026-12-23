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

@RestController
class TopicProgressController {

    private final TopicRepository topics;
    private final TopicProgressRepository progress;

    TopicProgressController(TopicRepository topics, TopicProgressRepository progress) {
        this.topics = topics;
        this.progress = progress;
    }

    @PutMapping("/api/topics/{slug}/progress")
    ResponseEntity<Object> update(@PathVariable String slug, @RequestBody ProgressRequest body) {
        Optional<ProgressStatus> status = ProgressStatus.fromApiName(body.status());
        if (status.isEmpty()) {
            return error(HttpStatus.BAD_REQUEST, "invalid_request");
        }
        return topics.findBySlug(slug)
                .map(topic -> ResponseEntity.ok((Object) progress.save(topic.id(), status.get())))
                .orElseGet(() -> error(HttpStatus.NOT_FOUND, "not_found"));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Object> unreadableBody() {
        return error(HttpStatus.BAD_REQUEST, "invalid_request");
    }

    private static ResponseEntity<Object> error(HttpStatus status, String code) {
        return ResponseEntity.status(status).body(Map.of("error", code));
    }

    /** A String, not the enum, because Jackson would also accept an ordinal such as {@code 2}. */
    record ProgressRequest(String status) {
    }
}
