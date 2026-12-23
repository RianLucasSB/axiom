package com.axiom.execution;

import java.util.Optional;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.axiom.userdata.UserScopedJdbc;

/**
 * The current user's own version of the Activities. Those they created are changed directly; the shared ones never are:
 * the change is kept in {@code user_activity_overrides}, so other users do not see it and the generation does not undo
 * it. Never writes Mastery or Evidence (ADR-0003).
 */
@Repository
class ActivityEditor {

    private final UserScopedJdbc jdbc;
    private final ActivityRepository activities;

    ActivityEditor(UserScopedJdbc jdbc, ActivityRepository activities) {
        this.jdbc = jdbc;
        this.activities = activities;
    }

    /** Adds an Activity that only the current user sees, after the others of the same priority. */
    Activity create(long topicId, ActivityValues values) {
        long id = withValues("""
                        insert into activities
                            (user_id, topic_id, type, title, estimated_duration_minutes, priority, sort_order)
                        values (:currentUserId, :topicId, :type, :title, :minutes, :priority,
                            (select coalesce(max(sort_order), 0) + 1 from activities
                             where topic_id = :topicId and (user_id is null or user_id = :currentUserId)))
                        returning id""", values)
                .param("topicId", topicId).query(Long.class).single();
        return new Activity(id, values.type(), values.title(), values.estimatedDurationMinutes(), values.priority(),
                ActivityStatus.NOT_STARTED);
    }

    /** Empty when the user has no such Activity: it does not exist, they removed it or it belongs to someone else. */
    @Transactional
    Optional<Activity> update(long id, ActivityValues values) {
        if (activities.find(id).isEmpty()) {
            return Optional.empty();
        }
        boolean owned = withValues("""
                        update activities set type = :type, title = :title, estimated_duration_minutes = :minutes,
                            priority = :priority
                        where id = :id and user_id = :currentUserId""", values)
                .param("id", id).update() == 1;
        if (!owned) {
            withValues("""
                            insert into user_activity_overrides
                                (user_id, activity_id, type, title, estimated_duration_minutes, priority)
                            values (:currentUserId, :id, :type, :title, :minutes, :priority)
                            on conflict (user_id, activity_id) do update set
                                type = excluded.type,
                                title = excluded.title,
                                estimated_duration_minutes = excluded.estimated_duration_minutes,
                                priority = excluded.priority""", values)
                    .param("id", id).update();
        }
        return activities.find(id);
    }

    /**
     * Removes the Activity for the current user only. Their Study Sessions and Tasks stay, no longer linked to it, and
     * their status in it goes away.
     *
     * @return false when the user has no such Activity
     */
    @Transactional
    boolean delete(long id) {
        if (activities.find(id).isEmpty()) {
            return false;
        }
        // The lock keeps new references out until the end of the transaction.
        boolean owned = jdbc.sql("select id from activities where id = :id and user_id = :currentUserId for update")
                .param("id", id).query(Long.class).optional().isPresent();
        execute("update study_sessions set activity_id = null where activity_id = :id and user_id = :currentUserId", id);
        execute("update tasks set source_activity_id = null where source_activity_id = :id and user_id = :currentUserId",
                id);
        execute("delete from user_activity_statuses where activity_id = :id and user_id = :currentUserId", id);
        execute(owned ? "delete from activities where id = :id and user_id = :currentUserId" : """
                insert into user_activity_overrides (user_id, activity_id, hidden) values (:currentUserId, :id, true)
                on conflict (user_id, activity_id) do update set hidden = true""", id);
        return true;
    }

    private void execute(String sql, long id) {
        jdbc.sql(sql).param("id", id).update();
    }

    private UserScopedJdbc.Statement withValues(String sql, ActivityValues values) {
        return jdbc.sql(sql).param("type", values.type().name()).param("title", values.title())
                .param("minutes", values.estimatedDurationMinutes()).param("priority", values.priority().name());
    }

    /** What the user can choose, already validated. */
    record ActivityValues(ActivityType type, String title, int estimatedDurationMinutes, ActivityPriority priority) {
    }
}
