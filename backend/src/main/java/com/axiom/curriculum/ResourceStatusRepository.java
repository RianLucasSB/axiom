package com.axiom.curriculum;

import static java.util.stream.Collectors.toMap;

import java.util.Map;

import org.springframework.stereotype.Repository;

import com.axiom.userdata.UserScopedJdbc;

/** Writes only {@code user_resource_statuses}: it changes neither the progress of the Topic nor Mastery (ADR-0003). */
@Repository
class ResourceStatusRepository {

    private final UserScopedJdbc jdbc;

    ResourceStatusRepository(UserScopedJdbc jdbc) {
        this.jdbc = jdbc;
    }

    /** Statuses of the current user by resource id. Resources without a saved row are absent: they are not started. */
    Map<Long, ProgressStatus> findByTopicId(long topicId) {
        return jdbc.sql("""
                        select s.resource_id, s.status
                        from user_resource_statuses s join learning_resources r on r.id = s.resource_id
                        where r.topic_id = :topicId and s.user_id = :currentUserId""")
                .param("topicId", topicId)
                .query((rs, row) -> Map.entry(rs.getLong("resource_id"), ProgressStatus.valueOf(rs.getString("status"))))
                .list().stream().collect(toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    /**
     * Any status can follow any other. The conflicting row is always the current user's, because {@code user_id} is
     * part of the key.
     */
    void save(long resourceId, ProgressStatus status) {
        jdbc.sql("""
                        insert into user_resource_statuses (user_id, resource_id, status)
                        values (:currentUserId, :resourceId, :status)
                        on conflict (user_id, resource_id) do update set status = excluded.status""")
                .param("resourceId", resourceId).param("status", status.name()).update();
    }
}
