package com.axiom.execution;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class RecentStudySessionController {

    private final RecentStudySessionRepository sessions;

    RecentStudySessionController(RecentStudySessionRepository sessions) {
        this.sessions = sessions;
    }

    @GetMapping("/api/sessions/recent")
    RecentStudySessions recent() {
        return new RecentStudySessions(sessions.findRecent());
    }

    record RecentStudySessions(List<RecentStudySession> sessions) {
    }
}
