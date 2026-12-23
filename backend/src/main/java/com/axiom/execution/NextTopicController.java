package com.axiom.execution;

import java.util.List;
import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class NextTopicController {

    private final NextTopicRepository nextTopics;

    NextTopicController(NextTopicRepository nextTopics) {
        this.nextTopics = nextTopics;
    }

    @GetMapping("/api/activities/next")
    Map<String, List<NextTopic>> next() {
        return Map.of("topics", nextTopics.findAll());
    }
}
