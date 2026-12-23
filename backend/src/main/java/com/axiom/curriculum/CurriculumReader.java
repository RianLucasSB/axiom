package com.axiom.curriculum;

import static java.util.stream.Collectors.groupingBy;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.axiom.curriculum.CurriculumTree.ModuleNode;
import com.axiom.curriculum.CurriculumTree.SkillNode;
import com.axiom.curriculum.CurriculumTree.TopicNode;
import com.axiom.curriculum.CurriculumTree.TrackNode;
import com.axiom.curriculum.TopicDetail.Objective;
import com.axiom.curriculum.TopicDetail.Ref;
import com.axiom.curriculum.TopicDetail.Resource;
import com.axiom.curriculum.TopicDetail.TrackRef;
import com.axiom.userdata.SharedData;

/**
 * Reads the curriculum for display. Each read takes several queries, so it runs in one snapshot ({@code REPEATABLE_READ})
 * and never mixes the state before and after an import. {@code sort_order} is not unique: {@code id} breaks ties.
 *
 * <p>The queries here only touch shared tables. The progress of the current user comes from
 * {@link TopicProgressRepository} and {@link ResourceStatusRepository}, which are scoped by user, and joins the same
 * transaction.
 */
@Repository
@SharedData("the curriculum definitions are the same for every user")
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class CurriculumReader {

    /** Only the direct ones. The table has no order of its own, so they follow the order of the curriculum. */
    private static final String PREREQUISITES = """
            select p.topic_id, t.id, t.slug, t.title
            from topic_prerequisites p
            join topics t on t.id = p.prerequisite_topic_id
            join modules m on m.id = t.module_id
            join skills s on s.id = m.skill_id
            join learning_tracks lt on lt.id = s.learning_track_id
            %s
            order by lt.sort_order, lt.id, s.sort_order, s.id, m.sort_order, m.id, t.sort_order, t.id""";

    private final JdbcClient jdbc;
    private final TopicProgressRepository progress;
    private final ResourceStatusRepository resourceStatuses;

    CurriculumReader(JdbcClient jdbc, TopicProgressRepository progress, ResourceStatusRepository resourceStatuses) {
        this.jdbc = jdbc;
        this.progress = progress;
        this.resourceStatuses = resourceStatuses;
    }

    /** One query per level, plus one for prerequisites and one for progress, whatever the size of the curriculum. */
    CurriculumTree tree() {
        Map<Long, TopicProgress> progressByTopic = progress.findAll();
        Map<Long, List<PrerequisiteRow>> prerequisites = jdbc.sql(PREREQUISITES.formatted(""))
                .query(PrerequisiteRow.class).list().stream().collect(groupingBy(PrerequisiteRow::topicId));
        Map<Long, List<Topic>> topics = jdbc.sql("select * from topics order by sort_order, id")
                .query(Topic.class).list().stream().collect(groupingBy(Topic::moduleId));
        Map<Long, List<Module>> modules = jdbc.sql("select * from modules order by sort_order, id")
                .query(Module.class).list().stream().collect(groupingBy(Module::skillId));
        Map<Long, List<Skill>> skills = jdbc.sql("select * from skills order by sort_order, id")
                .query(Skill.class).list().stream().collect(groupingBy(Skill::learningTrackId));
        List<LearningTrack> tracks = jdbc.sql("select * from learning_tracks order by sort_order, id")
                .query(LearningTrack.class).list();

        return new CurriculumTree(tracks.stream()
                .map(track -> new TrackNode(track.id(), track.slug(), track.title(), track.kind(),
                        children(skills, track.id()).stream()
                                .map(skill -> new SkillNode(skill.id(), skill.slug(), skill.title(), skill.description(),
                                        children(modules, skill.id()).stream()
                                                .map(module -> new ModuleNode(module.id(), module.slug(), module.title(),
                                                        children(topics, module.id()).stream()
                                                                .map(topic -> node(topic,
                                                                        children(prerequisites, topic.id()),
                                                                        progressByTopic))
                                                                .toList()))
                                                .toList()))
                                .toList()))
                .toList());
    }

    Optional<TopicDetail> topic(String slug) {
        Map<Long, TopicProgress> progressByTopic = progress.findAll();
        return jdbc.sql("""
                        select t.id, t.slug, t.title, t.difficulty, t.estimated_hours,
                               m.id as module_id, m.slug as module_slug, m.title as module_title,
                               s.id as skill_id, s.slug as skill_slug, s.title as skill_title,
                               lt.id as track_id, lt.slug as track_slug, lt.title as track_title, lt.kind as track_kind
                        from topics t
                        join modules m on m.id = t.module_id
                        join skills s on s.id = m.skill_id
                        join learning_tracks lt on lt.id = s.learning_track_id
                        where t.slug = :slug""")
                .param("slug", slug).query(TopicRow.class).optional()
                .map(row -> new TopicDetail(row.id(), row.slug(), row.title(), row.difficulty(), row.estimatedHours(),
                        new TrackRef(row.trackId(), row.trackSlug(), row.trackTitle(), row.trackKind()),
                        new Ref(row.skillId(), row.skillSlug(), row.skillTitle()),
                        new Ref(row.moduleId(), row.moduleSlug(), row.moduleTitle()),
                        objectives(row.id()), resources(row.id()),
                        refs(prerequisites(row.id()), progressByTopic), progressOf(row.id(), progressByTopic)));
    }

    private List<Objective> objectives(long topicId) {
        return jdbc.sql("""
                        select id, description from learning_objectives
                        where topic_id = :topicId order by sort_order, id""")
                .param("topicId", topicId).query(Objective.class).list();
    }

    private List<Resource> resources(long topicId) {
        Map<Long, ProgressStatus> statuses = resourceStatuses.findByTopicId(topicId);
        return jdbc.sql("select * from learning_resources where topic_id = :topicId order by sort_order, id")
                .param("topicId", topicId).query(LearningResource.class).list().stream()
                .map(resource -> new Resource(resource.id(), resource.type(), resource.title(), resource.url(),
                        resource.priority(), resource.notes(),
                        statuses.getOrDefault(resource.id(), ProgressStatus.NOT_STARTED)))
                .toList();
    }

    private List<PrerequisiteRow> prerequisites(long topicId) {
        return jdbc.sql(PREREQUISITES.formatted("where p.topic_id = :topicId"))
                .param("topicId", topicId).query(PrerequisiteRow.class).list();
    }

    private static TopicNode node(Topic topic, List<PrerequisiteRow> prerequisites,
            Map<Long, TopicProgress> progressByTopic) {
        return new TopicNode(topic.id(), topic.slug(), topic.title(), topic.difficulty(), topic.estimatedHours(),
                progressOf(topic.id(), progressByTopic).status(), refs(prerequisites, progressByTopic));
    }

    private static List<PrerequisiteRef> refs(List<PrerequisiteRow> rows, Map<Long, TopicProgress> progressByTopic) {
        return rows.stream()
                .map(row -> new PrerequisiteRef(row.id(), row.slug(), row.title(),
                        progressOf(row.id(), progressByTopic).status()))
                .toList();
    }

    private static TopicProgress progressOf(long topicId, Map<Long, TopicProgress> progressByTopic) {
        return progressByTopic.getOrDefault(topicId, TopicProgress.NOT_STARTED);
    }

    private static <T> List<T> children(Map<Long, List<T>> byParent, long parentId) {
        return byParent.getOrDefault(parentId, List.of());
    }

    record PrerequisiteRow(long topicId, long id, String slug, String title) {
    }

    record TopicRow(
            long id, String slug, String title, Difficulty difficulty, int estimatedHours,
            long moduleId, String moduleSlug, String moduleTitle,
            long skillId, String skillSlug, String skillTitle,
            long trackId, String trackSlug, String trackTitle, TrackKind trackKind) {
    }
}
