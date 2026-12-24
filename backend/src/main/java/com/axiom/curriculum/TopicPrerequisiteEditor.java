package com.axiom.curriculum;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.axiom.userdata.SharedData;

/** Manual changes to the prerequisites of a Topic. Never leaves a cycle behind, which the database cannot reject. */
@Repository
@SharedData("the curriculum is the same for every user")
class TopicPrerequisiteEditor {

    private final JdbcClient jdbc;

    TopicPrerequisiteEditor(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Declares {@code prerequisiteSlug} as a prerequisite of {@code topicSlug}. Does nothing if it already is one.
     *
     * @throws PrerequisiteCycleException if the Topic would depend on itself; nothing is saved
     */
    @Transactional
    AddResult add(String topicSlug, String prerequisiteSlug) {
        // Topics before the table, the same order as in CurriculumEditor.deleteTopic: the opposite could deadlock.
        Map<String, TopicRow> topics = jdbc.sql("""
                        select id, slug, title from topics where slug in (:topic, :prerequisite) for key share""")
                .param("topic", topicSlug).param("prerequisite", prerequisiteSlug)
                .query(TopicRow.class).list().stream()
                .collect(Collectors.toMap(TopicRow::slug, topic -> topic));
        TopicRow topic = topics.get(topicSlug);
        TopicRow prerequisite = topics.get(prerequisiteSlug);
        if (topic == null) {
            return AddResult.TOPIC_NOT_FOUND;
        }
        if (prerequisite == null) {
            return AddResult.PREREQUISITE_NOT_FOUND;
        }
        if (topic.id() == prerequisite.id()) {
            throw new PrerequisiteCycleException(List.of(topic.ref(), topic.ref()));
        }
        // Two additions that are fine on their own may form a cycle together. This lets one writer in at a time, the
        // importer included, until the end of the transaction. It does not block reads.
        jdbc.sql("lock table topic_prerequisites in share row exclusive mode").update();
        jdbc.sql("""
                        insert into topic_prerequisites (topic_id, prerequisite_topic_id)
                        values (:topic, :prerequisite) on conflict do nothing""")
                .param("topic", topic.id()).param("prerequisite", prerequisite.id()).update();
        failOnCycle(topicSlug);
        return AddResult.ADDED;
    }

    /** False when there is no such prerequisite. */
    boolean remove(String topicSlug, String prerequisiteSlug) {
        return jdbc.sql("""
                        delete from topic_prerequisites p using topics t, topics r
                        where t.id = p.topic_id and r.id = p.prerequisite_topic_id
                            and t.slug = :topic and r.slug = :prerequisite""")
                .param("topic", topicSlug).param("prerequisite", prerequisiteSlug).update() == 1;
    }

    private void failOnCycle(String topicSlug) {
        Map<String, List<String>> graph = new LinkedHashMap<>();
        // First, so that the cycle is told from the point of view of the Topic being edited.
        graph.put(topicSlug, new ArrayList<>());
        Map<String, String> titles = new LinkedHashMap<>();
        jdbc.sql("""
                        select t.slug, t.title, r.slug as prerequisite_slug, r.title as prerequisite_title
                        from topic_prerequisites p
                        join topics t on t.id = p.topic_id
                        join topics r on r.id = p.prerequisite_topic_id
                        order by t.id, r.id""")
                .query(EdgeRow.class).list().forEach(edge -> {
                    graph.computeIfAbsent(edge.slug(), slug -> new ArrayList<>()).add(edge.prerequisiteSlug());
                    titles.put(edge.slug(), edge.title());
                    titles.put(edge.prerequisiteSlug(), edge.prerequisiteTitle());
                });
        PrerequisiteCycle.findPath(graph).ifPresent(path -> {
            throw new PrerequisiteCycleException(
                    path.stream().map(slug -> new CycleTopic(slug, titles.get(slug))).toList());
        });
    }

    enum AddResult {
        ADDED, TOPIC_NOT_FOUND, PREREQUISITE_NOT_FOUND
    }

    record CycleTopic(String slug, String title) {
    }

    record TopicRow(long id, String slug, String title) {

        CycleTopic ref() {
            return new CycleTopic(slug, title);
        }
    }

    record EdgeRow(String slug, String title, String prerequisiteSlug, String prerequisiteTitle) {
    }

    /** Each Topic of the cycle depends on the next one; the last is the first again. */
    static class PrerequisiteCycleException extends RuntimeException {

        private final transient List<CycleTopic> cycle;

        PrerequisiteCycleException(List<CycleTopic> cycle) {
            super("Prerequisites would form a cycle: " + cycle);
            this.cycle = cycle;
        }

        List<CycleTopic> cycle() {
            return cycle;
        }
    }
}
