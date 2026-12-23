package com.axiom.curriculum;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class TrackProgressController {

    private final TrackProgressRepository progress;

    TrackProgressController(TrackProgressRepository progress) {
        this.progress = progress;
    }

    @GetMapping("/api/curriculum/progress")
    TrackProgress progress() {
        return new TrackProgress(progress.findAll());
    }
}
