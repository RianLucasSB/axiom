package com.axiom.curriculum;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.axiom.userdata.UserScopedJdbc;

@Repository
class TrackProgressRepository {

    private final UserScopedJdbc jdbc;

    TrackProgressRepository(UserScopedJdbc jdbc) {
        this.jdbc = jdbc;
    }

    /** Every track in curriculum order, including those without Topics or without progress. */
    List<TrackProgress.Track> findAll() {
        return jdbc.sql("""
                        select lt.id, lt.slug, lt.title, lt.kind,
                               count(p.topic_id) as done_topics, count(t.id) as total_topics
                        from learning_tracks lt
                        left join skills s on s.learning_track_id = lt.id
                        left join modules m on m.skill_id = s.id
                        left join topics t on t.module_id = m.id
                        left join user_topic_progress p
                            on p.topic_id = t.id and p.status = 'DONE' and p.user_id = :currentUserId
                        group by lt.id
                        order by lt.sort_order, lt.id""")
                .query(TrackProgress.Track.class).list();
    }
}
