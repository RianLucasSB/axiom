package com.axiom.execution;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.axiom.userdata.UserScopedJdbc;

/** Writes only {@code study_sessions}: time spent never changes a Mastery State (ADR-0003). */
@Repository
class StudySessionRepository {

    /** Null when no interval is open. Never negative, even if the clock moves backwards. */
    private static final String OPEN_INTERVAL_MS =
            "floor(extract(epoch from greatest(:now, running_since) - running_since) * 1000)::bigint";

    private static final String COLUMNS = """
            id, status, (select slug from topics where topics.id = topic_id) as topic_slug,
            (select title from topics where topics.id = topic_id) as topic_title, activity_id,
            (select a.title from user_activities a
             where a.id = activity_id and a.user_id = :currentUserId) as activity_title,
            planned_duration_minutes, actual_duration_minutes, started_at, ended_at,
            (accumulated_ms + coalesce(""" + OPEN_INTERVAL_MS + """
            , 0)) / 1000 as elapsed_seconds, :now as server_time""";

    private final UserScopedJdbc jdbc;
    private final Clock clock;

    StudySessionRepository(UserScopedJdbc jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Empty when the session does not exist or belongs to someone else. */
    Optional<StudySession> find(UUID id) {
        return sql("select " + COLUMNS + " from study_sessions where id = :id and user_id = :currentUserId")
                .param("id", id).query(StudySessionRepository::map).optional();
    }

    /** The session in progress or paused: the unique index allows at most one. */
    Optional<StudySession> findActive() {
        return sql("select " + COLUMNS + """
                         from study_sessions
                        where user_id = :currentUserId and status in ('IN_PROGRESS', 'PAUSED')""")
                .query(StudySessionRepository::map).optional();
    }

    /**
     * Empty when the user already has an active session, in progress or paused. The unique index decides, not a
     * previous query, so two simultaneous requests cannot both start one.
     */
    Optional<StudySession> start(long topicId, Long activityId, Integer plannedDurationMinutes) {
        return sql("""
                        insert into study_sessions
                            (user_id, topic_id, activity_id, status, planned_duration_minutes, started_at,
                             running_since)
                        values (:currentUserId, :topicId, :activityId, 'IN_PROGRESS', :plannedDurationMinutes, :now,
                            :now)
                        on conflict (user_id) where status in ('IN_PROGRESS', 'PAUSED') do nothing
                        returning\s""" + COLUMNS)
                .param("topicId", topicId).param("activityId", activityId)
                .param("plannedDurationMinutes", plannedDurationMinutes)
                .query(StudySessionRepository::map).optional();
    }

    /** Empty when the session is not in progress, does not exist or belongs to someone else. */
    Optional<StudySession> pause(UUID id) {
        return sql("""
                        update study_sessions set
                            status = 'PAUSED',
                            accumulated_ms = accumulated_ms +\s""" + OPEN_INTERVAL_MS + """
                            , running_since = null
                        where id = :id and user_id = :currentUserId and status = 'IN_PROGRESS'
                        returning\s""" + COLUMNS)
                .param("id", id).query(StudySessionRepository::map).optional();
    }

    /** Empty when the session is not paused, does not exist or belongs to someone else. */
    Optional<StudySession> resume(UUID id) {
        return sql("""
                        update study_sessions set status = 'IN_PROGRESS', running_since = :now
                        where id = :id and user_id = :currentUserId and status = 'PAUSED'
                        returning\s""" + COLUMNS)
                .param("id", id).query(StudySessionRepository::map).optional();
    }

    /**
     * Finishes a session in progress or paused; time since the pause does not count. Empty when it is already
     * completed, does not exist or belongs to someone else.
     */
    Optional<StudySession> finish(UUID id) {
        return sql("""
                        update study_sessions set
                            status = 'COMPLETED',
                            ended_at = greatest(:now, started_at, running_since),
                            accumulated_ms = accumulated_ms + coalesce(""" + OPEN_INTERVAL_MS + """
                            , 0),
                            actual_duration_minutes = (accumulated_ms + coalesce(""" + OPEN_INTERVAL_MS + """
                            , 0)) / 60000,
                            running_since = null
                        where id = :id and user_id = :currentUserId and status in ('IN_PROGRESS', 'PAUSED')
                        returning\s""" + COLUMNS)
                .param("id", id).query(StudySessionRepository::map).optional();
    }

    boolean exists(UUID id) {
        return jdbc.sql("select exists (select 1 from study_sessions where id = :id and user_id = :currentUserId)")
                .param("id", id).query(Boolean.class).single();
    }

    /** One reading of the clock per statement, in the precision that Postgres stores. */
    private UserScopedJdbc.Statement sql(String sql) {
        OffsetDateTime now = clock.instant().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC);
        return jdbc.sql(sql.replace(":now", "cast(:now as timestamptz)")).param("now", now);
    }

    private static StudySession map(ResultSet rs, int row) throws SQLException {
        return new StudySession(rs.getObject("id", UUID.class), StudySessionStatus.valueOf(rs.getString("status")),
                rs.getString("topic_slug"), rs.getString("topic_title"), rs.getObject("activity_id", Long.class),
                rs.getString("activity_title"),
                rs.getObject("planned_duration_minutes", Integer.class),
                rs.getObject("actual_duration_minutes", Integer.class), instant(rs, "started_at"),
                instant(rs, "ended_at"), rs.getLong("elapsed_seconds"), instant(rs, "server_time"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
