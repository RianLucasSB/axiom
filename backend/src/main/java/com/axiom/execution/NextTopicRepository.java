package com.axiom.execution;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.axiom.userdata.UserScopedJdbc;

/** Reads the curriculum and the Topic progress with its own SQL, not the other module (ADR-0001). */
@Repository
class NextTopicRepository {

    private final UserScopedJdbc jdbc;
    private final ActivityRepository activities;

    NextTopicRepository(UserScopedJdbc jdbc, ActivityRepository activities) {
        this.jdbc = jdbc;
        this.activities = activities;
    }

    /**
     * The first Topic, in curriculum order, that is not done and has every direct prerequisite done. One for the
     * technical tracks and one for English, which is planned on its own (CONTEXT.md): sharing a single suggestion would
     * hide English until the technical curriculum ends.
     *
     * <p>Without a status chosen by the user, a started Activity puts the Topic in progress, as everywhere else (see
     * the module's README).
     */
    List<NextTopic> findAll() {
        return jdbc.sql("""
                        select distinct on (lt.kind)
                               t.id, t.slug, t.title, lt.kind as track_kind, lt.title as track_title,
                               case when p.status is not null then p.status = 'IN_PROGRESS'
                                    else exists (
                                        select 1 from user_activity_statuses us join user_activities a on a.id = us.activity_id
                                        where a.topic_id = t.id and a.user_id = :currentUserId
                                          and us.user_id = :currentUserId
                                          and us.status <> 'NOT_STARTED')
                               end as in_progress
                        from topics t
                        join modules m on m.id = t.module_id
                        join skills s on s.id = m.skill_id
                        join learning_tracks lt on lt.id = s.learning_track_id
                        left join user_topic_progress p on p.topic_id = t.id and p.user_id = :currentUserId
                        where p.status is distinct from 'DONE'
                          and not exists (
                              select 1
                              from topic_prerequisites tp
                              left join user_topic_progress pp
                                  on pp.topic_id = tp.prerequisite_topic_id and pp.user_id = :currentUserId
                              where tp.topic_id = t.id and pp.status is distinct from 'DONE')
                        order by lt.kind desc, lt.sort_order, lt.id, s.sort_order, s.id, m.sort_order, m.id,
                                 t.sort_order, t.id""")
                .query(Row.class).list().stream().map(this::complete).toList();
    }

    private NextTopic complete(Row row) {
        List<String> prerequisites = jdbc.sql("""
                        select t.title
                        from topic_prerequisites tp
                        join topics t on t.id = tp.prerequisite_topic_id
                        join user_topic_progress p on p.topic_id = t.id and p.user_id = :currentUserId
                        where tp.topic_id = :topicId and p.status = 'DONE'
                        order by t.title""")
                .param("topicId", row.id()).query(String.class).list();
        List<Activity> pending = activities.findByTopicSlug(row.slug()).stream()
                .filter(activity -> activity.status() != ActivityStatus.DONE).toList();
        return new NextTopic(row.trackKind(), row.trackTitle(), row.slug(), row.title(), row.inProgress(),
                prerequisites, pending);
    }

    record Row(long id, String slug, String title, String trackKind, String trackTitle, boolean inProgress) {
    }
}
