package com.axiom.execution;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class WeeklyStudyTimeController {

    private final WeeklyStudyTimeRepository studyTime;

    WeeklyStudyTimeController(WeeklyStudyTimeRepository studyTime) {
        this.studyTime = studyTime;
    }

    @GetMapping("/api/sessions/current-week")
    WeeklyStudyTime currentWeek() {
        return studyTime.findCurrentWeek();
    }
}
