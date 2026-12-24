package com.axiom.curriculum;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;

import com.axiom.curriculum.TopicPrerequisiteEditor.CycleTopic;
import com.axiom.curriculum.TopicPrerequisiteEditor.PrerequisiteCycleException;

/** Manual changes to the prerequisites, which are shared: in V1 any user with a session can make them. */
@RestController
class TopicPrerequisiteController {

    private final TopicPrerequisiteEditor editor;
    private final CurriculumReader reader;

    TopicPrerequisiteController(TopicPrerequisiteEditor editor, CurriculumReader reader) {
        this.editor = editor;
        this.reader = reader;
    }

    /** Answers with all the prerequisites of the Topic, in curriculum order and with the progress of the user. */
    @PutMapping("/api/topics/{slug}/prerequisites/{prerequisiteSlug}")
    ResponseEntity<Object> add(@PathVariable String slug, @PathVariable String prerequisiteSlug) {
        return switch (editor.add(slug, prerequisiteSlug)) {
            case ADDED -> reader.topic(slug)
                    .map(topic -> ResponseEntity.ok((Object) new PrerequisitesView(topic.prerequisites())))
                    .orElseGet(() -> notFound("not_found"));
            case TOPIC_NOT_FOUND -> notFound("not_found");
            case PREREQUISITE_NOT_FOUND -> notFound("prerequisite_not_found");
        };
    }

    @DeleteMapping("/api/topics/{slug}/prerequisites/{prerequisiteSlug}")
    ResponseEntity<Object> remove(@PathVariable String slug, @PathVariable String prerequisiteSlug) {
        return editor.remove(slug, prerequisiteSlug) ? ResponseEntity.noContent().build() : notFound("not_found");
    }

    @ExceptionHandler
    ResponseEntity<Object> cycle(PrerequisiteCycleException e) {
        String path = e.cycle().stream().map(CycleTopic::title).collect(Collectors.joining(" → "));
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new CycleBody("prerequisite_cycle",
                "Os pré-requisitos formariam um ciclo: " + path + ".", e.cycle()));
    }

    private static ResponseEntity<Object> notFound(String code) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", code));
    }

    record PrerequisitesView(List<PrerequisiteRef> prerequisites) {
    }

    record CycleBody(String error, String message, List<CycleTopic> cycle) {
    }
}
