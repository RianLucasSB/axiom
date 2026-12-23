package com.axiom.execution;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Repository;

import com.axiom.userdata.UserScopedJdbc;

/**
 * The Activities of the current user, always read from the {@code user_activities} view: the shared ones, with the
 * changes they made, and those they created.
 */
@Repository
class ActivityRepository {

    private static final String SELECT = """
            select a.id, a.type, a.title, a.estimated_duration_minutes, a.priority,
                   coalesce(s.status, 'NOT_STARTED') as status
            from user_activities a
            left join user_activity_statuses s on s.activity_id = a.id and s.user_id = :currentUserId
            """;

    private final UserScopedJdbc jdbc;

    ActivityRepository(UserScopedJdbc jdbc) {
        this.jdbc = jdbc;
    }

    /** Highest priority first; within the same priority, in the order of the curriculum. */
    List<Activity> findByTopicSlug(String slug) {
        return jdbc.sql(SELECT + """
                        join topics t on t.id = a.topic_id
                        where t.slug = :slug and a.user_id = :currentUserId
                        order by case a.priority when 'HIGH' then 1 when 'MEDIUM' then 2 else 3 end,
                                 a.sort_order, a.id""")
                .param("slug", slug).query(Activity.class).list();
    }

    /** Empty when it does not exist, the user removed it or it belongs to someone else. */
    Optional<Activity> find(long id) {
        return jdbc.sql(SELECT + "where a.id = :id and a.user_id = :currentUserId")
                .param("id", id).query(Activity.class).optional();
    }

    /** The Topic of an Activity that {@link #find} would return. */
    Optional<Long> findTopicId(long id) {
        return jdbc.sql("select topic_id from user_activities where id = :id and user_id = :currentUserId")
                .param("id", id).query(Long.class).optional();
    }

    /**
     * The only place that writes the status of an Activity, for whoever changes it: a Task being completed or the user
     * directly. Any status can follow any other. It is content progress and never changes Mastery or Evidence
     * (ADR-0003). The conflicting row is always the current user's, because {@code user_id} is part of the key.
     *
     * @return false when the user has no such Activity
     */
    boolean saveStatus(long activityId, ActivityStatus status) {
        return jdbc.sql("""
                        insert into user_activity_statuses (user_id, activity_id, status)
                        select a.user_id, a.id, cast(:status as text) from user_activities a
                        where a.id = :activityId and a.user_id = :currentUserId
                        on conflict (user_id, activity_id) do update set status = excluded.status""")
                .param("activityId", activityId).param("status", status.name()).update() == 1;
    }
}
