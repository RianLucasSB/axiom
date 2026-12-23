package com.axiom.execution;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.axiom.userdata.UserScopedJdbc;

@Repository
class ActivityRepository {

    private final UserScopedJdbc jdbc;

    ActivityRepository(UserScopedJdbc jdbc) {
        this.jdbc = jdbc;
    }

    /** Highest priority first; within the same priority, in the order of the curriculum. */
    List<Activity> findByTopicSlug(String slug) {
        return jdbc.sql("""
                        select a.id, a.type, a.title, a.estimated_duration_minutes, a.priority,
                               coalesce(s.status, 'NOT_STARTED') as status
                        from activities a
                        join topics t on t.id = a.topic_id
                        left join user_activity_statuses s on s.activity_id = a.id and s.user_id = :currentUserId
                        where t.slug = :slug
                        order by case a.priority when 'HIGH' then 1 when 'MEDIUM' then 2 else 3 end,
                                 a.sort_order, a.id""")
                .param("slug", slug).query(Activity.class).list();
    }

    /**
     * The only place that writes the status of an Activity, for whoever changes it: a Task being completed or the user
     * directly. Any status can follow any other. It is content progress and never changes Mastery or Evidence
     * (ADR-0003). The conflicting row is always the current user's, because {@code user_id} is part of the key.
     *
     * @param activityId must exist
     */
    void saveStatus(long activityId, ActivityStatus status) {
        jdbc.sql("""
                        insert into user_activity_statuses (user_id, activity_id, status)
                        values (:currentUserId, :activityId, :status)
                        on conflict (user_id, activity_id) do update set status = excluded.status""")
                .param("activityId", activityId).param("status", status.name()).update();
    }
}
