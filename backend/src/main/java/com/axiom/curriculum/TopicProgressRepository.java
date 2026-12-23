package com.axiom.curriculum;

import static java.util.stream.Collectors.toMap;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Map;

import org.springframework.stereotype.Repository;

import com.axiom.userdata.UserScopedJdbc;

/** Writes only {@code user_topic_progress}: content progress never changes Mastery or Evidence (ADR-0003). */
@Repository
class TopicProgressRepository {

    private final UserScopedJdbc jdbc;

    TopicProgressRepository(UserScopedJdbc jdbc) {
        this.jdbc = jdbc;
    }

    /** Progress of the current user by Topic id. Topics without a saved row are absent: they are not started. */
    Map<Long, TopicProgress> findAll() {
        return jdbc.sql("""
                        select topic_id, status, started_at, completed_at
                        from user_topic_progress where user_id = :currentUserId""")
                .query((rs, row) -> Map.entry(rs.getLong("topic_id"), map(rs, row))).list().stream()
                .collect(toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    /**
     * Any status can follow any other. Repeating the current status keeps its timestamps, reopening a done Topic keeps
     * {@code started_at}, and going back to not started clears both. The conflicting row is always the current user's,
     * because {@code user_id} is part of the key.
     */
    TopicProgress save(long topicId, ProgressStatus status) {
        return jdbc.sql("""
                        insert into user_topic_progress (user_id, topic_id, status, started_at, completed_at)
                        values (:currentUserId, :topicId, :status,
                                case when :status <> 'NOT_STARTED' then now() end,
                                case when :status = 'DONE' then now() end)
                        on conflict (user_id, topic_id) do update set
                            status = excluded.status,
                            started_at = case when excluded.started_at is not null
                                then coalesce(user_topic_progress.started_at, excluded.started_at) end,
                            completed_at = case when excluded.completed_at is not null
                                then coalesce(user_topic_progress.completed_at, excluded.completed_at) end
                        returning status, started_at, completed_at""")
                .param("topicId", topicId).param("status", status.name())
                .query(TopicProgressRepository::map).single();
    }

    private static TopicProgress map(ResultSet rs, int row) throws SQLException {
        return new TopicProgress(ProgressStatus.valueOf(rs.getString("status")), instant(rs, "started_at"),
                instant(rs, "completed_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
