package com.axiom.curriculum;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.axiom.userdata.SharedData;

/**
 * Manual changes to the shared curriculum. Whether a row is in use is left to the foreign keys: they also cover user
 * data, which this class must not read, and tables that do not exist yet. A violation reaches the caller as a
 * {@link org.springframework.dao.DataIntegrityViolationException} and undoes the whole operation.
 */
@Repository
@SharedData("the curriculum is the same for every user")
class CurriculumEditor {

    private static final String SKILL = """
            \sreturning slug, (select t.slug from learning_tracks t where t.id = skills.learning_track_id)
                 as learning_track_slug, title, description, sort_order""";
    private static final String MODULE = """
            \sreturning slug, (select s.slug from skills s where s.id = modules.skill_id) as skill_slug,
                 title, sort_order""";
    private static final String TOPIC = """
            \sreturning slug, (select m.slug from modules m where m.id = topics.module_id) as module_slug,
                 title, difficulty, estimated_hours, sort_order""";

    private final JdbcClient jdbc;

    CurriculumEditor(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Adds the Skill at the end of the Learning Track. Empty when there is no such track. */
    @Transactional
    Optional<SkillView> createSkill(String learningTrackSlug, String slug, String title, String description) {
        return lock("select id from learning_tracks where slug = :slug for key share", learningTrackSlug)
                .map(parent -> jdbc.sql("""
                                insert into skills (learning_track_id, slug, title, description, sort_order)
                                values (:parent, :slug, :title, :description,
                                    (select coalesce(max(sort_order), 0) + 1 from skills
                                     where learning_track_id = :parent))""" + SKILL)
                        .param("parent", parent).param("slug", slug).param("title", title)
                        .param("description", description)
                        .query(SkillView.class).single());
    }

    /** Adds the Module at the end of the Skill. Empty when there is no such Skill. */
    @Transactional
    Optional<ModuleView> createModule(String skillSlug, String slug, String title) {
        return lock("select id from skills where slug = :slug for key share", skillSlug)
                .map(parent -> jdbc.sql("""
                                insert into modules (skill_id, slug, title, sort_order)
                                values (:parent, :slug, :title,
                                    (select coalesce(max(sort_order), 0) + 1 from modules
                                     where skill_id = :parent))""" + MODULE)
                        .param("parent", parent).param("slug", slug).param("title", title)
                        .query(ModuleView.class).single());
    }

    /** Adds the Topic at the end of the Module. Empty when there is no such Module. */
    @Transactional
    Optional<TopicView> createTopic(String moduleSlug, String slug, String title, Difficulty difficulty,
            int estimatedHours) {
        return lock("select id from modules where slug = :slug for key share", moduleSlug)
                .map(parent -> jdbc.sql("""
                                insert into topics (module_id, slug, title, difficulty, estimated_hours, sort_order)
                                values (:parent, :slug, :title, :difficulty, :estimatedHours,
                                    (select coalesce(max(sort_order), 0) + 1 from topics
                                     where module_id = :parent))""" + TOPIC)
                        .param("parent", parent).param("slug", slug).param("title", title)
                        .param("difficulty", difficulty.name()).param("estimatedHours", estimatedHours)
                        .query(TopicView.class).single());
    }

    Optional<SkillView> updateSkill(String slug, String title, String description) {
        return jdbc.sql("update skills set title = :title, description = :description where slug = :slug" + SKILL)
                .param("slug", slug).param("title", title).param("description", description)
                .query(SkillView.class).optional();
    }

    Optional<ModuleView> updateModule(String slug, String title) {
        return jdbc.sql("update modules set title = :title where slug = :slug" + MODULE)
                .param("slug", slug).param("title", title)
                .query(ModuleView.class).optional();
    }

    Optional<TopicView> updateTopic(String slug, String title, Difficulty difficulty, int estimatedHours) {
        return jdbc.sql("""
                        update topics set title = :title, difficulty = :difficulty, estimated_hours = :estimatedHours
                        where slug = :slug""" + TOPIC)
                .param("slug", slug).param("title", title)
                .param("difficulty", difficulty.name()).param("estimatedHours", estimatedHours)
                .query(TopicView.class).optional();
    }

    /** Swaps the Module with its neighbour in the Skill. At the edge, nothing changes. Empty when there is no such one. */
    @Transactional
    Optional<ModuleView> moveModule(String slug, Direction direction) {
        return move("modules", "skills", "skill_id", slug, direction)
                .map(id -> jdbc.sql("""
                                select m.slug, s.slug as skill_slug, m.title, m.sort_order
                                from modules m join skills s on s.id = m.skill_id where m.id = :id""")
                        .param("id", id).query(ModuleView.class).single());
    }

    /** Swaps the Topic with its neighbour in the Module. At the edge, nothing changes. Empty when there is no such one. */
    @Transactional
    Optional<TopicView> moveTopic(String slug, Direction direction) {
        return move("topics", "modules", "module_id", slug, direction)
                .map(id -> jdbc.sql("""
                                select t.slug, m.slug as module_slug, t.title, t.difficulty, t.estimated_hours,
                                    t.sort_order
                                from topics t join modules m on m.id = t.module_id where t.id = :id""")
                        .param("id", id).query(TopicView.class).single());
    }

    boolean deleteSkill(String slug) {
        return jdbc.sql("delete from skills where slug = :slug").param("slug", slug).update() == 1;
    }

    boolean deleteModule(String slug) {
        return jdbc.sql("delete from modules where slug = :slug").param("slug", slug).update() == 1;
    }

    /**
     * Deletes the Topic with its definition: objectives, resources, its own prerequisites and the Activities generated
     * from its resources. Any other row that points to one of these makes it fail, and nothing is deleted.
     *
     * @return false when there is no such Topic
     * @throws TopicIsPrerequisiteException if other Topics depend on it
     */
    @Transactional
    boolean deleteTopic(String slug) {
        // The lock keeps new references out until the end of the transaction.
        Optional<Long> topic = lock("select id from topics where slug = :slug for update", slug);
        if (topic.isEmpty()) {
            return false;
        }
        long id = topic.get();
        List<Dependent> dependents = jdbc.sql("""
                        select t.slug, t.title from topic_prerequisites p join topics t on t.id = p.topic_id
                        where p.prerequisite_topic_id = :id order by t.title, t.slug""")
                .param("id", id).query(Dependent.class).list();
        if (!dependents.isEmpty()) {
            throw new TopicIsPrerequisiteException(dependents);
        }
        // Activities belong to the execution module: own SQL, no import (ADR-0001). Those not generated from a
        // resource are left alone, and so block the deletion.
        for (String sql : List.of("""
                        delete from activities where learning_resource_id in
                            (select id from learning_resources where topic_id = :id)""",
                "delete from learning_resources where topic_id = :id",
                "delete from learning_objectives where topic_id = :id",
                "delete from topic_prerequisites where topic_id = :id",
                "delete from topics where id = :id")) {
            jdbc.sql(sql).param("id", id).update();
        }
        return true;
    }

    /**
     * The move is relative to the order in the database, not to the one the client saw, so moves made at the same time
     * add up. The lock on the parent makes them take turns, and also holds back new siblings. Siblings are renumbered
     * from 1, because {@code sort_order} may have ties and gaps; only those whose number changes are written.
     *
     * @return the id of the item
     */
    private Optional<Long> move(String table, String parentTable, String parentColumn, String slug,
            Direction direction) {
        Optional<Long> parent = lock("select p.id from %s p join %s c on c.%s = p.id where c.slug = :slug for update of p"
                .formatted(parentTable, table, parentColumn), slug);
        if (parent.isEmpty()) {
            return Optional.empty();
        }
        // Read after the lock, so it includes what the previous move committed.
        List<Sibling> siblings = jdbc.sql("select id, slug, sort_order from %s where %s = :parent order by sort_order, id"
                .formatted(table, parentColumn)).param("parent", parent.get()).query(Sibling.class).list();
        int from = siblings.stream().map(Sibling::slug).toList().indexOf(slug);
        if (from < 0) {
            return Optional.empty(); // Deleted while waiting for the lock.
        }
        long id = siblings.get(from).id();
        int to = direction == Direction.UP ? from - 1 : from + 1;
        if (to < 0 || to >= siblings.size()) {
            return Optional.of(id);
        }
        List<Sibling> reordered = new ArrayList<>(siblings);
        Collections.swap(reordered, from, to);
        for (int i = 0; i < reordered.size(); i++) {
            if (reordered.get(i).sortOrder() != i + 1) {
                jdbc.sql("update %s set sort_order = :sortOrder where id = :id".formatted(table))
                        .param("sortOrder", i + 1).param("id", reordered.get(i).id()).update();
            }
        }
        return Optional.of(id);
    }

    private Optional<Long> lock(String sql, String slug) {
        return jdbc.sql(sql).param("slug", slug).query(Long.class).optional();
    }

    record SkillView(String slug, String learningTrackSlug, String title, String description, int sortOrder) {
    }

    record ModuleView(String slug, String skillSlug, String title, int sortOrder) {
    }

    record TopicView(String slug, String moduleSlug, String title, Difficulty difficulty, int estimatedHours,
            int sortOrder) {
    }

    /** Towards the start or the end of the parent. */
    enum Direction {
        UP, DOWN
    }

    private record Sibling(long id, String slug, int sortOrder) {
    }

    /** A Topic that has the one being deleted as a prerequisite. */
    record Dependent(String slug, String title) {
    }

    static class TopicIsPrerequisiteException extends RuntimeException {

        private final transient List<Dependent> dependents;

        TopicIsPrerequisiteException(List<Dependent> dependents) {
            super("Prerequisite of " + dependents);
            this.dependents = dependents;
        }

        List<Dependent> dependents() {
            return dependents;
        }
    }
}
