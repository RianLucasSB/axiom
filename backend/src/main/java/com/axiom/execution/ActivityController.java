package com.axiom.execution;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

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
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "not_found"));
        }
        return ResponseEntity.ok(activities.findByTopicSlug(slug));
    }
}
