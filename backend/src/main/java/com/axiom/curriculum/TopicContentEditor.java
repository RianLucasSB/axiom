package com.axiom.curriculum;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.axiom.curriculum.TopicDetail.Objective;
import com.axiom.userdata.SharedData;

/**
 * Manual changes to the Learning Objectives and Learning Resources of a Topic, which are the same for every user.
 *
 * <p>{@link #deleteResource} is an exception to the rule of {@link SharedData}: a resource goes away for everyone, so
 * what each user has on it is dealt with here, for all of them. No user data is ever returned. The rules are in the
 * README of this module.
 */
@Repository
@SharedData("objectives and resources are the same for every user; deleting a resource affects all of them")
class TopicContentEditor {

    private static final String RESOURCE = "\sreturning id, type, title, url, priority, notes";

    /** Someone started it, planned it, studied it or made it their own. Not started and hidden are not history. */
    private static final String ACTIVITY_HAS_HISTORY = """
            select exists (select 1 from user_activity_statuses where activity_id = :id and status <> 'NOT_STARTED')
                or exists (select 1 from user_activity_overrides where activity_id = :id and not hidden)
                or exists (select 1 from tasks where source_activity_id = :id)
                or exists (select 1 from study_sessions where activity_id = :id)""";

    private final JdbcClient jdbc;

    TopicContentEditor(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Adds the objective at the end of the Topic. Empty when there is no such Topic. */
    @Transactional
    Optional<Objective> createObjective(String topicSlug, String description) {
        return lockTopic(topicSlug).map(topic -> jdbc.sql("""
                        insert into learning_objectives (topic_id, description, sort_order)
                        values (:topic, :description,
                            (select coalesce(max(sort_order), 0) + 1 from learning_objectives where topic_id = :topic))
                        returning id, description""")
                .param("topic", topic).param("description", description)
                .query(Objective.class).single());
    }

    Optional<Objective> updateObjective(long id, String description) {
        return jdbc.sql("update learning_objectives set description = :description where id = :id"
                        + " returning id, description")
                .param("id", id).param("description", description)
                .query(Objective.class).optional();
    }

    boolean deleteObjective(long id) {
        return execute("delete from learning_objectives where id = :id", id) == 1;
    }

    /** Adds the resource at the end of the Topic. Empty when there is no such Topic. */
    @Transactional
    Optional<ResourceView> createResource(String topicSlug, ResourceValues values) {
        return lockTopic(topicSlug).map(topic -> withValues("""
                        insert into learning_resources (topic_id, type, title, url, priority, notes, sort_order)
                        values (:topic, :type, :title, :url, :priority, :notes,
                            (select coalesce(max(sort_order), 0) + 1 from learning_resources where topic_id = :topic))"""
                        + RESOURCE, values)
                .param("topic", topic).query(ResourceView.class).single());
    }

    /** Keeps the row, and so the consumption status of each user. */
    Optional<ResourceView> updateResource(long id, ResourceValues values) {
        return withValues("""
                        update learning_resources
                        set type = :type, title = :title, url = :url, priority = :priority, notes = :notes
                        where id = :id""" + RESOURCE, values)
                .param("id", id).query(ResourceView.class).optional();
    }

    /**
     * Deletes the resource with the consumption status of every user on it. The Activity generated from it goes along
     * only if nobody has history on it; otherwise it stays as it is, no longer linked to a resource.
     *
     * @return false when there is no such resource
     * @throws org.springframework.dao.DataIntegrityViolationException if a table unknown to this method points to one
     * of the deleted rows; nothing is deleted
     */
    @Transactional
    boolean deleteResource(long id) {
        // Both locks keep new references out until the end of the transaction.
        if (lock("select id from learning_resources where id = :key for update", id).isEmpty()) {
            return false;
        }
        lock("select id from activities where learning_resource_id = :key for update", id)
                .ifPresent(this::releaseActivity);
        execute("delete from user_resource_statuses where resource_id = :id", id);
        execute("delete from learning_resources where id = :id", id);
        return true;
    }

    /** Activities belong to the execution module: own SQL, no import (ADR-0001). */
    private void releaseActivity(long id) {
        if (jdbc.sql(ACTIVITY_HAS_HISTORY).param("id", id).query(Boolean.class).single()) {
            execute("update activities set learning_resource_id = null where id = :id", id);
            return;
        }
        execute("delete from user_activity_statuses where activity_id = :id", id);
        execute("delete from user_activity_overrides where activity_id = :id", id);
        execute("delete from activities where id = :id", id);
    }

    private Optional<Long> lockTopic(String slug) {
        return lock("select id from topics where slug = :key for key share", slug);
    }

    private Optional<Long> lock(String sql, Object key) {
        return jdbc.sql(sql).param("key", key).query(Long.class).optional();
    }

    private int execute(String sql, long id) {
        return jdbc.sql(sql).param("id", id).update();
    }

    private JdbcClient.StatementSpec withValues(String sql, ResourceValues values) {
        return jdbc.sql(sql).param("type", values.type().name()).param("title", values.title())
                .param("url", values.url()).param("priority", values.priority().name())
                .param("notes", values.notes());
    }

    /** What the user can choose, already validated. {@code url} and {@code notes} may be null. */
    record ResourceValues(ResourceType type, String title, String url, ResourcePriority priority, String notes) {
    }

    /** The shared definition only: the consumption status belongs to each user. */
    record ResourceView(long id, ResourceType type, String title, String url, ResourcePriority priority,
            String notes) {
    }
}
