package com.axiom.curriculum;

import java.util.Map;
import java.util.Optional;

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

import com.axiom.curriculum.TopicContentEditor.ResourceValues;

/** Learning Objectives and Learning Resources of a Topic. Like the rest of the curriculum, shared by every user. */
@RestController
class TopicContentController {

    private static final int MAX_OBJECTIVE_LENGTH = 500;
    private static final int MAX_TITLE_LENGTH = 200;
    private static final int MAX_NOTES_LENGTH = 2000;

    private final TopicContentEditor editor;

    TopicContentController(TopicContentEditor editor) {
        this.editor = editor;
    }

    @PostMapping("/api/topics/{slug}/objectives")
    ResponseEntity<Object> createObjective(@PathVariable String slug, @RequestBody ObjectiveRequest body) {
        return answer(HttpStatus.CREATED,
                editor.createObjective(slug, required(body.description(), MAX_OBJECTIVE_LENGTH)));
    }

    @PutMapping("/api/objectives/{id}")
    ResponseEntity<Object> updateObjective(@PathVariable long id, @RequestBody ObjectiveRequest body) {
        return answer(HttpStatus.OK, editor.updateObjective(id, required(body.description(), MAX_OBJECTIVE_LENGTH)));
    }

    @DeleteMapping("/api/objectives/{id}")
    ResponseEntity<Object> deleteObjective(@PathVariable long id) {
        return deleted(editor.deleteObjective(id));
    }

    @PostMapping("/api/topics/{slug}/resources")
    ResponseEntity<Object> createResource(@PathVariable String slug, @RequestBody ResourceRequest body) {
        return answer(HttpStatus.CREATED, editor.createResource(slug, values(body)));
    }

    @PutMapping("/api/resources/{id}")
    ResponseEntity<Object> updateResource(@PathVariable long id, @RequestBody ResourceRequest body) {
        return answer(HttpStatus.OK, editor.updateResource(id, values(body)));
    }

    @DeleteMapping("/api/resources/{id}")
    ResponseEntity<Object> deleteResource(@PathVariable long id) {
        return deleted(editor.deleteResource(id));
    }

    @ExceptionHandler
    ResponseEntity<Object> invalid(InvalidContentException e) {
        return error(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    /** The body cannot be read, or the id is not a number. */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<Object> unreadableRequest() {
        return error(HttpStatus.BAD_REQUEST, "invalid_request");
    }

    /** Values are validated before writing, so this is a deletion refused by a foreign key. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Object> inUse() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("error", "in_use", "message", "Há outros dados que dependem deste item."));
    }

    private static ResponseEntity<Object> answer(HttpStatus status, Optional<?> item) {
        return item.map(value -> ResponseEntity.status(status).body((Object) value))
                .orElseGet(() -> error(HttpStatus.NOT_FOUND, "not_found"));
    }

    private static ResponseEntity<Object> deleted(boolean existed) {
        return existed ? ResponseEntity.noContent().build() : error(HttpStatus.NOT_FOUND, "not_found");
    }

    private static ResponseEntity<Object> error(HttpStatus status, String code) {
        return ResponseEntity.status(status).body(Map.of("error", code));
    }

    private static ResourceValues values(ResourceRequest body) {
        return new ResourceValues(oneOf(ResourceType.values(), body.type()), required(body.title(), MAX_TITLE_LENGTH),
                url(body.url()), oneOf(ResourcePriority.values(), body.priority()),
                clean(body.notes(), MAX_NOTES_LENGTH));
    }

    private static String url(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        if (!ResourceUrl.isValid(url.strip())) {
            throw new InvalidContentException("invalid_url");
        }
        return url.strip();
    }

    private static String required(String text, int maxLength) {
        String cleaned = clean(text, maxLength);
        if (cleaned == null) {
            throw new InvalidContentException("invalid_request");
        }
        return cleaned;
    }

    /** Null when there is no text. The null character is not valid text for Postgres. */
    private static String clean(String text, int maxLength) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String stripped = text.strip();
        if (stripped.length() > maxLength || stripped.indexOf('\0') >= 0) {
            throw new InvalidContentException("invalid_request");
        }
        return stripped;
    }

    private static <E extends Enum<E>> E oneOf(E[] values, String name) {
        for (E value : values) {
            if (value.name().equals(name)) {
                return value;
            }
        }
        throw new InvalidContentException("invalid_request");
    }

    record ObjectiveRequest(String description) {
    }

    /** {@code type} and {@code priority} are Strings because Jackson would also accept an ordinal for an enum. */
    record ResourceRequest(String type, String title, String url, String priority, String notes) {
    }

    /** The message is the error code. */
    private static class InvalidContentException extends RuntimeException {

        InvalidContentException(String code) {
            super(code);
        }
    }
}
