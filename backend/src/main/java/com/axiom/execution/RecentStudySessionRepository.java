package com.axiom.execution;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.axiom.userdata.UserScopedJdbc;

/** Reads the curriculum with its own SQL, not the other module (ADR-0001). */
@Repository
class RecentStudySessionRepository {

    static final int LIMIT = 5;

    private final UserScopedJdbc jdbc;
    private final UserTimezone timezone;

    RecentStudySessionRepository(UserScopedJdbc jdbc, UserTimezone timezone) {
        this.jdbc = jdbc;
        this.timezone = timezone;
    }

    /** The last {@value #LIMIT} completed sessions, the most recently finished first. */
    List<RecentStudySession> findRecent() {
        ZoneId zone = timezone.find();
        return jdbc.sql("""
                        select s.id, t.slug as topic_slug, t.title as topic_title, a.title as activity_title,
                               s.ended_at, s.planned_duration_minutes, s.actual_duration_minutes
                        from study_sessions s
                        join topics t on t.id = s.topic_id
                        left join user_activities a on a.id = s.activity_id and a.user_id = :currentUserId
                        where s.user_id = :currentUserId and s.status = 'COMPLETED'
                        order by s.ended_at desc, s.started_at desc, s.id
                        limit :limit""")
                .param("limit", LIMIT)
                .query((rs, row) -> new RecentStudySession(rs.getObject("id", UUID.class), rs.getString("topic_slug"),
                        rs.getString("topic_title"), rs.getString("activity_title"),
                        rs.getObject("ended_at", OffsetDateTime.class).atZoneSameInstant(zone).toLocalDate(),
                        rs.getObject("planned_duration_minutes", Integer.class),
                        rs.getInt("actual_duration_minutes")))
                .list();
    }
}
