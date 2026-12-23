package com.axiom.execution;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.axiom.userdata.UserScopedJdbc;

/** Writes only {@code study_sessions}: time spent never changes a Mastery State (ADR-0003). */
@Repository
class StudySessionRepository {

    private static final String COLUMNS = """
            id, status, (select slug from topics where topics.id = topic_id) as topic_slug, activity_id,
            planned_duration_minutes, actual_duration_minutes, started_at, ended_at""";

    private final UserScopedJdbc jdbc;

    StudySessionRepository(UserScopedJdbc jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Empty when the user already has a session in progress. The unique index decides, not a previous query, so two
     * simultaneous requests cannot both start one.
     */
    Optional<StudySession> start(long topicId, Long activityId, Integer plannedDurationMinutes) {
        return jdbc.sql("""
                        insert into study_sessions
                            (user_id, topic_id, activity_id, status, planned_duration_minutes, started_at)
                        values (:currentUserId, :topicId, :activityId, 'IN_PROGRESS', :plannedDurationMinutes, now())
                        on conflict (user_id) where status = 'IN_PROGRESS' do nothing
                        returning\s""" + COLUMNS)
                .param("topicId", topicId).param("activityId", activityId)
                .param("plannedDurationMinutes", plannedDurationMinutes)
                .query(StudySessionRepository::map).optional();
    }

    /** Empty when the session is not in progress, does not exist or belongs to someone else. */
    Optional<StudySession> finish(UUID id) {
        return jdbc.sql("""
                        update study_sessions set
                            status = 'COMPLETED',
                            ended_at = now(),
                            actual_duration_minutes = floor(extract(epoch from now() - started_at) / 60)
                        where id = :id and user_id = :currentUserId and status = 'IN_PROGRESS'
                        returning\s""" + COLUMNS)
                .param("id", id).query(StudySessionRepository::map).optional();
    }

    boolean exists(UUID id) {
        return jdbc.sql("select exists (select 1 from study_sessions where id = :id and user_id = :currentUserId)")
                .param("id", id).query(Boolean.class).single();
    }

    private static StudySession map(ResultSet rs, int row) throws SQLException {
        return new StudySession(rs.getObject("id", UUID.class), StudySessionStatus.valueOf(rs.getString("status")),
                rs.getString("topic_slug"), rs.getObject("activity_id", Long.class),
                rs.getObject("planned_duration_minutes", Integer.class),
                rs.getObject("actual_duration_minutes", Integer.class), instant(rs, "started_at"),
                instant(rs, "ended_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
