package com.axiom.goals;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.axiom.userdata.UserScopedJdbc;

@Repository
class GoalRepository {

    private static final String COLUMNS = "id, title, description, priority, target_date, career_track_id";

    private final UserScopedJdbc jdbc;

    GoalRepository(UserScopedJdbc jdbc) {
        this.jdbc = jdbc;
    }

    /** Most important first, then the closest target date. */
    List<Goal> findAll() {
        return jdbc.sql("select " + COLUMNS + """
                         from goals where user_id = :currentUserId
                        order by array_position(array['HIGH', 'MEDIUM', 'LOW'], priority),
                            target_date nulls last, title, id""")
                .query(Goal.class).list();
    }

    Optional<Goal> findById(UUID id) {
        return jdbc.sql("select " + COLUMNS + " from goals where id = :id and user_id = :currentUserId")
                .param("id", id).query(Goal.class).optional();
    }

    Goal create(Values values) {
        return bind(jdbc.sql("""
                insert into goals (user_id, title, description, priority, target_date, career_track_id)
                values (:currentUserId, :title, :description, :priority, :targetDate, :careerTrackId)
                returning\s""" + COLUMNS), values)
                .query(Goal.class).single();
    }

    /** Replaces every value. Empty when the goal does not exist or belongs to someone else. */
    Optional<Goal> update(UUID id, Values values) {
        return bind(jdbc.sql("""
                update goals set title = :title, description = :description, priority = :priority,
                    target_date = :targetDate, career_track_id = :careerTrackId
                where id = :id and user_id = :currentUserId
                returning\s""" + COLUMNS), values)
                .param("id", id).query(Goal.class).optional();
    }

    boolean delete(UUID id) {
        return jdbc.sql("delete from goals where id = :id and user_id = :currentUserId").param("id", id).update() == 1;
    }

    private static UserScopedJdbc.Statement bind(UserScopedJdbc.Statement statement, Values values) {
        return statement.param("title", values.title())
                .param("description", values.description())
                .param("priority", values.priority().name())
                .param("targetDate", values.targetDate())
                .param("careerTrackId", values.careerTrackId());
    }

    /** What the user can set on a goal. */
    record Values(String title, String description, GoalPriority priority, LocalDate targetDate,
            String careerTrackId) {
    }
}
