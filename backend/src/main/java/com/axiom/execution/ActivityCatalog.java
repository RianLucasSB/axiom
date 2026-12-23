package com.axiom.execution;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.axiom.userdata.SharedData;

/** The shared side of Activities. Reads the curriculum tables with its own SQL, not the other module (ADR-0001). */
@Repository
@SharedData("activities are generated from the curriculum, which is the same for every user")
class ActivityCatalog {

    private final JdbcClient jdbc;

    ActivityCatalog(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    boolean topicExists(String slug) {
        return jdbc.sql("select exists (select 1 from topics where slug = :slug)")
                .param("slug", slug).query(Boolean.class).single();
    }

    Optional<String> findTitle(long activityId) {
        return jdbc.sql("select title from activities where id = :id")
                .param("id", activityId).query(String.class).optional();
    }

    Optional<Long> findTopicId(String slug) {
        return jdbc.sql("select id from topics where slug = :slug").param("slug", slug).query(Long.class).optional();
    }

    Optional<Long> findTopicIdByActivity(long activityId) {
        return jdbc.sql("select topic_id from activities where id = :id")
                .param("id", activityId).query(Long.class).optional();
    }

    /**
     * Creates one Activity per primary Learning Resource and updates the ones whose resource or Topic changed. The
     * hours of a Topic are split evenly among its primary resources, which have no duration of their own. Never
     * deletes, because users' statuses point to the rows. Safe to repeat.
     *
     * @return how many Activities were created or changed
     */
    int generateFromPrimaryResources() {
        return jdbc.sql("""
                        insert into activities
                            (topic_id, learning_resource_id, type, title, estimated_duration_minutes, priority, sort_order)
                        select r.topic_id, r.id, r.type, r.title,
                               greatest(1, t.estimated_hours * 60 / count(*) over (partition by r.topic_id)),
                               'HIGH', r.sort_order
                        from learning_resources r
                        join topics t on t.id = r.topic_id
                        where r.priority = 'PRIMARY'
                        order by r.topic_id, r.sort_order, r.id
                        on conflict (learning_resource_id) do update set
                            topic_id = excluded.topic_id,
                            type = excluded.type,
                            title = excluded.title,
                            estimated_duration_minutes = excluded.estimated_duration_minutes,
                            sort_order = excluded.sort_order
                        where (activities.topic_id, activities.type, activities.title,
                               activities.estimated_duration_minutes, activities.sort_order)
                            is distinct from (excluded.topic_id, excluded.type, excluded.title,
                               excluded.estimated_duration_minutes, excluded.sort_order)""")
                .update();
    }
}
