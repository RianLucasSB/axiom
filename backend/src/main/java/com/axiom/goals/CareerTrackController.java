package com.axiom.goals;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** The options for {@code careerTrackId} of a Goal. */
@RestController
class CareerTrackController {

    private final CareerTrackRepository careerTracks;

    CareerTrackController(CareerTrackRepository careerTracks) {
        this.careerTracks = careerTracks;
    }

    @GetMapping("/api/career-tracks")
    List<CareerTrack> careerTracks() {
        return careerTracks.findAll();
    }
}
