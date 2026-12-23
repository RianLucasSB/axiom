package com.axiom.curriculum;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
class CurriculumReadController {

    private final CurriculumReader curriculum;

    CurriculumReadController(CurriculumReader curriculum) {
        this.curriculum = curriculum;
    }

    /** Before the first import, answers with an empty list of tracks. */
    @GetMapping("/api/curriculum/tree")
    CurriculumTree tree() {
        return curriculum.tree();
    }

    @GetMapping("/api/topics/{slug}")
    ResponseEntity<Object> topic(@PathVariable String slug) {
        return curriculum.topic(slug)
                .map(topic -> ResponseEntity.ok((Object) topic))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "not_found")));
    }
}
