package com.axiom.execution;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.axiom.userdata.UserScopedJdbc;

@Repository
class TaskRepository {

    private static final String COLUMNS = "id, date, title, source_activity_id, status";

    private final UserScopedJdbc jdbc;
    private final ActivityRepository activities;

    TaskRepository(UserScopedJdbc jdbc, ActivityRepository activities) {
        this.jdbc = jdbc;
        this.activities = activities;
    }

    /** Both dates included. By date and, within a day, in the order they were added. */
    List<Task> findBetween(LocalDate from, LocalDate to) {
        return jdbc.sql("select " + COLUMNS + """
                         from tasks
                        where user_id = :currentUserId and date between :from and :to
                        order by date, created_at, id""")
                .param("from", from).param("to", to).query(Task.class).list();
    }

    /** Empty when the Activity is already in the plan of that day. {@code sourceActivityId} may be null. */
    Optional<Task> create(LocalDate date, String title, Long sourceActivityId) {
        return jdbc.sql("""
                        insert into tasks (user_id, date, title, source_activity_id)
                        values (:currentUserId, :date, :title, cast(:sourceActivityId as bigint))
                        on conflict (user_id, date, source_activity_id) do nothing
                        returning\s""" + COLUMNS)
                .param("date", date).param("title", title).param("sourceActivityId", sourceActivityId)
                .query(Task.class).optional();
    }

    /**
     * Completing a Task also completes its source Activity, in the same transaction. Reopening it leaves the Activity
     * as it is: the reasons are in the module's README.
     *
     * @return empty when the Task does not exist or belongs to someone else
     */
    @Transactional
    Optional<Task> updateStatus(UUID id, TaskStatus status) {
        Optional<Task> updated = jdbc.sql("""
                        update tasks set status = :status where id = :id and user_id = :currentUserId
                        returning\s""" + COLUMNS)
                .param("id", id).param("status", status.name()).query(Task.class).optional();
        updated.filter(task -> task.status() == TaskStatus.DONE && task.sourceActivityId() != null)
                .ifPresent(task -> activities.saveStatus(task.sourceActivityId(), ActivityStatus.DONE));
        return updated;
    }

    /** Never touches the source Activity, even when the Task was done. */
    boolean delete(UUID id) {
        return jdbc.sql("delete from tasks where id = :id and user_id = :currentUserId").param("id", id).update() == 1;
    }
}
