package com.axiom.curriculum;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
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

import com.axiom.curriculum.CurriculumEditor.Dependent;
import com.axiom.curriculum.CurriculumEditor.Direction;
import com.axiom.curriculum.CurriculumEditor.TopicIsPrerequisiteException;

/** Manual changes to the curriculum, which is shared: in V1 any user with a session can make them. */
@RestController
class CurriculumEditController {

    private static final Pattern SLUG = Pattern.compile("[a-z0-9]+(-[a-z0-9]+)*");
    private static final int MAX_SLUG_LENGTH = 100;
    private static final int MAX_TITLE_LENGTH = 200;
    private static final int MAX_DESCRIPTION_LENGTH = 2000;
    private static final int MAX_ESTIMATED_HOURS = 1000;

    /** By the foreign key that blocked the deletion. Any other one gets {@link #IN_USE}. */
    private static final Map<String, String> IN_USE_BY = Map.of(
            "modules_skill_id_fkey", "A Skill ainda tem Modules. Exclua-os antes.",
            "topics_module_id_fkey", "O Module ainda tem Topics. Exclua-os antes.",
            "evidence_skill_id_fkey", "Há Evidence registrada para esta Skill.",
            "study_notes_topic_id_fkey", "Há Study Notes ligadas a este Topic.",
            "user_topic_progress_topic_id_fkey", "Há progresso registrado neste Topic.",
            "user_resource_statuses_resource_id_fkey", "Há progresso registrado em recursos deste Topic.",
            "user_activity_statuses_activity_id_fkey", "Há progresso registrado em Activities deste Topic.",
            "user_activity_overrides_activity_id_fkey",
            "Algum usuário editou ou removeu Activities deste Topic para si.",
            "tasks_source_activity_id_fkey", "Há Tasks no plano do dia ligadas a Activities deste Topic.",
            "activities_topic_id_fkey", "O Topic tem Activities que não foram geradas dos recursos dele.");
    private static final String IN_USE = "Há outros dados que dependem deste item.";

    private final CurriculumEditor editor;

    CurriculumEditController(CurriculumEditor editor) {
        this.editor = editor;
    }

    @PostMapping("/api/skills")
    ResponseEntity<Object> createSkill(@RequestBody SkillRequest body) {
        return created(editor.createSkill(parent(body.learningTrackSlug(), "invalid_learning_track"),
                slug(body.slug()), title(body.title()), description(body.description())), "invalid_learning_track");
    }

    @PutMapping("/api/skills/{slug}")
    ResponseEntity<Object> updateSkill(@PathVariable String slug, @RequestBody SkillRequest body) {
        return updated(editor.updateSkill(slug, title(body.title()), description(body.description())));
    }

    @DeleteMapping("/api/skills/{slug}")
    ResponseEntity<Object> deleteSkill(@PathVariable String slug) {
        return deleted(editor.deleteSkill(slug));
    }

    @PostMapping("/api/modules")
    ResponseEntity<Object> createModule(@RequestBody ModuleRequest body) {
        return created(editor.createModule(parent(body.skillSlug(), "invalid_skill"), slug(body.slug()),
                title(body.title())), "invalid_skill");
    }

    @PutMapping("/api/modules/{slug}")
    ResponseEntity<Object> updateModule(@PathVariable String slug, @RequestBody ModuleRequest body) {
        return updated(editor.updateModule(slug, title(body.title())));
    }

    @PostMapping("/api/modules/{slug}/move")
    ResponseEntity<Object> moveModule(@PathVariable String slug, @RequestBody MoveRequest body) {
        return updated(editor.moveModule(slug, direction(body.direction())));
    }

    @DeleteMapping("/api/modules/{slug}")
    ResponseEntity<Object> deleteModule(@PathVariable String slug) {
        return deleted(editor.deleteModule(slug));
    }

    @PostMapping("/api/topics")
    ResponseEntity<Object> createTopic(@RequestBody TopicRequest body) {
        return created(editor.createTopic(parent(body.moduleSlug(), "invalid_module"), slug(body.slug()),
                title(body.title()), difficulty(body.difficulty()), hours(body.estimatedHours())), "invalid_module");
    }

    @PutMapping("/api/topics/{slug}")
    ResponseEntity<Object> updateTopic(@PathVariable String slug, @RequestBody TopicRequest body) {
        return updated(editor.updateTopic(slug, title(body.title()), difficulty(body.difficulty()),
                hours(body.estimatedHours())));
    }

    @PostMapping("/api/topics/{slug}/move")
    ResponseEntity<Object> moveTopic(@PathVariable String slug, @RequestBody MoveRequest body) {
        return updated(editor.moveTopic(slug, direction(body.direction())));
    }

    @DeleteMapping("/api/topics/{slug}")
    ResponseEntity<Object> deleteTopic(@PathVariable String slug) {
        return deleted(editor.deleteTopic(slug));
    }

    @ExceptionHandler
    ResponseEntity<Object> invalid(InvalidRequestException e) {
        return error(HttpStatus.BAD_REQUEST, e.code, null, null);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Object> unreadableBody() {
        return error(HttpStatus.BAD_REQUEST, "invalid_request", null, null);
    }

    @ExceptionHandler(DuplicateKeyException.class)
    ResponseEntity<Object> slugTaken() {
        return error(HttpStatus.CONFLICT, "slug_taken", "Já existe um item deste tipo com este slug.", null);
    }

    @ExceptionHandler
    ResponseEntity<Object> isPrerequisite(TopicIsPrerequisiteException e) {
        String titles = e.dependents().stream().map(Dependent::title).collect(Collectors.joining(", "));
        return error(HttpStatus.CONFLICT, "topic_is_prerequisite", "O Topic é pré-requisito de: " + titles + ".",
                e.dependents());
    }

    /** Values are validated and parents locked before writing, so this is a deletion refused by a foreign key. */
    @ExceptionHandler
    ResponseEntity<Object> inUse(DataIntegrityViolationException e) {
        String cause = String.valueOf(e.getMostSpecificCause().getMessage());
        String message = IN_USE_BY.entrySet().stream()
                .filter(entry -> cause.contains('"' + entry.getKey() + '"'))
                .map(Map.Entry::getValue).findFirst().orElse(IN_USE);
        return error(HttpStatus.CONFLICT, "in_use", message, null);
    }

    private static ResponseEntity<Object> created(Optional<?> item, String invalidParent) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(item.orElseThrow(() -> new InvalidRequestException(invalidParent)));
    }

    private static ResponseEntity<Object> updated(Optional<?> item) {
        return item.map(value -> ResponseEntity.ok((Object) value)).orElseGet(CurriculumEditController::notFound);
    }

    private static ResponseEntity<Object> deleted(boolean existed) {
        return existed ? ResponseEntity.noContent().build() : notFound();
    }

    private static ResponseEntity<Object> notFound() {
        return error(HttpStatus.NOT_FOUND, "not_found", null, null);
    }

    private static ResponseEntity<Object> error(HttpStatus status, String code, String message,
            List<Dependent> dependents) {
        return ResponseEntity.status(status).body(new ErrorBody(code, message, dependents));
    }

    private static String parent(String slug, String code) {
        if (slug == null || !SLUG.matcher(slug).matches()) {
            throw new InvalidRequestException(code);
        }
        return slug;
    }

    private static String slug(String slug) {
        if (slug == null || slug.length() > MAX_SLUG_LENGTH || !SLUG.matcher(slug).matches()) {
            throw new InvalidRequestException("invalid_request");
        }
        return slug;
    }

    private static String title(String title) {
        String text = clean(title, MAX_TITLE_LENGTH);
        if (text == null) {
            throw new InvalidRequestException("invalid_request");
        }
        return text;
    }

    private static String description(String description) {
        return clean(description, MAX_DESCRIPTION_LENGTH);
    }

    /** Null when there is no text. The null character is not valid text for Postgres. */
    private static String clean(String text, int maxLength) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String stripped = text.strip();
        if (stripped.length() > maxLength || stripped.indexOf('\0') >= 0) {
            throw new InvalidRequestException("invalid_request");
        }
        return stripped;
    }

    private static Difficulty difficulty(String name) {
        for (Difficulty difficulty : Difficulty.values()) {
            if (difficulty.name().equals(name)) {
                return difficulty;
            }
        }
        throw new InvalidRequestException("invalid_request");
    }

    private static Direction direction(String name) {
        for (Direction direction : Direction.values()) {
            if (direction.name().equals(name)) {
                return direction;
            }
        }
        throw new InvalidRequestException("invalid_request");
    }

    /** Whole hours only. The maximum keeps the duration in minutes of the generated Activities within an integer. */
    private static int hours(BigDecimal hours) {
        if (hours == null || hours.signum() <= 0 || hours.compareTo(BigDecimal.valueOf(MAX_ESTIMATED_HOURS)) > 0
                || hours.stripTrailingZeros().scale() > 0) {
            throw new InvalidRequestException("invalid_request");
        }
        return hours.intValue();
    }

    record SkillRequest(String learningTrackSlug, String slug, String title, String description) {
    }

    record ModuleRequest(String skillSlug, String slug, String title) {
    }

    /**
     * {@code difficulty} is a String because Jackson would also accept an ordinal for an enum, and
     * {@code estimatedHours} a BigDecimal because it would cut the decimals off for an integer.
     */
    record TopicRequest(String moduleSlug, String slug, String title, String difficulty, BigDecimal estimatedHours) {
    }

    /** {@code direction} is a String for the same reason as {@code difficulty} above. */
    record MoveRequest(String direction) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record ErrorBody(String error, String message, List<Dependent> dependents) {
    }

    private static class InvalidRequestException extends RuntimeException {

        private final String code;

        InvalidRequestException(String code) {
            super(code);
            this.code = code;
        }
    }
}
