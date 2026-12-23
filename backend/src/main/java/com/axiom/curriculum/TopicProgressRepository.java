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

    /**
     * Progress of the current user by Topic id. Absent Topics are not started.
     *
     * <p>A Topic without a saved row is in progress while the user has started or completed any of its Activities. This
     * is derived on every read and never saved, so it covers whatever changes an Activity, disappears when the Activity
     * is reopened, and never replaces a status the user has chosen. The Activity tables belong to the execution module
     * and are only read here (ADR-0001).
     */
    Map<Long, TopicProgress> findAll() {
        return jdbc.sql("""
                        select topic_id, status, started_at, completed_at
                        from user_topic_progress where user_id = :currentUserId
                        union all
                        select distinct a.topic_id, 'IN_PROGRESS', cast(null as timestamptz), cast(null as timestamptz)
                        from user_activity_statuses s
                        join user_activities a on a.id = s.activity_id and a.user_id = :currentUserId
                        where s.user_id = :currentUserId and s.status <> 'NOT_STARTED'
                          and not exists (select 1 from user_topic_progress p
                                          where p.topic_id = a.topic_id and p.user_id = :currentUserId)""")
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
