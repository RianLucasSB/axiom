package com.axiom.curriculum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.axiom.TestcontainersConfiguration;

/**
 * Prerequisites, objectives and resources of a Topic against a real Postgres. Each test starts from two Topics and
 * rolls back.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class TopicDetailsSchemaIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    LearningTrackRepository learningTracks;

    @Autowired
    SkillRepository skills;

    @Autowired
    ModuleRepository modules;

    @Autowired
    TopicRepository topics;

    @Autowired
    TopicPrerequisiteRepository prerequisites;

    @Autowired
    LearningObjectiveRepository objectives;

    @Autowired
    LearningResourceRepository resources;

    long basics;
    long advanced;

    @BeforeEach
    void saveTwoTopics() {
        long track = learningTracks.save(new LearningTrack(null, "test-track", "Track", TrackKind.TECHNICAL, 1)).id();
        long skill = skills.save(new Skill(null, track, "test-skill", "Skill", null, 1)).id();
        long module = modules.save(new Module(null, skill, "test-module", "Module", 1)).id();
        basics = topics.save(new Topic(null, module, "test-basics", "Basics", Difficulty.FOUNDATIONAL, 4, 1)).id();
        advanced = topics.save(new Topic(null, module, "test-advanced", "Advanced", Difficulty.ADVANCED, 8, 2)).id();
    }

    @Test
    void prerequisiteIsReadFromBothSidesAndRemoved() {
        prerequisites.add(advanced, basics);

        TopicPrerequisite expected = new TopicPrerequisite(advanced, basics);
        assertThat(prerequisites.findByTopicId(advanced)).containsExactly(expected);
        assertThat(prerequisites.findByPrerequisiteTopicId(basics)).containsExactly(expected);
        assertThat(prerequisites.findByTopicId(basics)).isEmpty();

        prerequisites.remove(advanced, basics);
        assertThat(prerequisites.findByTopicId(advanced)).isEmpty();
    }

    @Test
    void topicCannotBeItsOwnPrerequisite() {
        assertThatThrownBy(() -> prerequisites.add(basics, basics))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("topic_prerequisites_not_self_check");
    }

    @Test
    void duplicatePrerequisiteIsRejected() {
        prerequisites.add(advanced, basics);

        assertThatThrownBy(() -> prerequisites.add(advanced, basics))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("topic_prerequisites_pkey");
    }

    @Test
    void unknownPrerequisiteTopicIsRejected() {
        assertThatThrownBy(() -> prerequisites.add(advanced, -1))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("topic_prerequisites_prerequisite_topic_id_fkey");
    }

    @Test
    void deletingATopicUsedAsPrerequisiteIsRejected() {
        prerequisites.add(advanced, basics);

        assertThatThrownBy(() -> jdbc.update("delete from topics where id = ?", basics))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("topic_prerequisites_prerequisite_topic_id_fkey");
    }

    @Test
    void objectivesAreReadInOrder() {
        LearningObjective second = objectives.save(new LearningObjective(null, basics, "Explain", 2));
        LearningObjective first = objectives.save(new LearningObjective(null, basics, "Apply", 1));

        assertThat(objectives.findByTopicIdOrderBySortOrderAscIdAsc(basics)).containsExactly(first, second);
    }

    @Test
    void resourcesAreReadInOrder() {
        LearningResource withoutLink = resources.save(new LearningResource(
                null, basics, ResourceType.PRACTICE, "Exercise", null, ResourcePriority.PRACTICE, null, 2));
        LearningResource course = resources.save(new LearningResource(null, basics, ResourceType.COURSE, "Course",
                "https://example.com", ResourcePriority.PRIMARY, "Notes", 1));

        assertThat(resources.findByTopicIdOrderBySortOrderAscIdAsc(basics)).containsExactly(course, withoutLink);
    }

    @ParameterizedTest
    @EnumSource
    void everyResourceTypeIsAcceptedByTheDatabase(ResourceType type) {
        LearningResource saved = resources.save(
                new LearningResource(null, basics, type, "Resource", null, ResourcePriority.PRIMARY, null, 1));

        assertThat(resources.findById(saved.id())).contains(saved);
    }

    @ParameterizedTest
    @EnumSource
    void everyResourcePriorityIsAcceptedByTheDatabase(ResourcePriority priority) {
        LearningResource saved = resources.save(
                new LearningResource(null, basics, ResourceType.BOOK, "Resource", null, priority, null, 1));

        assertThat(resources.findById(saved.id())).contains(saved);
    }

    @ParameterizedTest
    @CsvSource({
            "type, PODCAST, learning_resources_type_check",
            "type, course, learning_resources_type_check",
            "priority, HIGH, learning_resources_priority_check",
            "priority, primary, learning_resources_priority_check",
            "url, '', learning_resources_url_not_empty_check"
    })
    void invalidResourceValueIsRejected(String column, String value, String constraint) {
        resources.save(new LearningResource(
                null, basics, ResourceType.COURSE, "Course", null, ResourcePriority.PRIMARY, null, 1));

        assertThatThrownBy(() -> jdbc.update(
                "update learning_resources set " + column + " = ? where topic_id = ?", value, basics))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(constraint);
    }

    @ParameterizedTest
    @ValueSource(strings = {"type", "priority"})
    void resourceTypeAndPriorityAreRequired(String column) {
        resources.save(new LearningResource(
                null, basics, ResourceType.COURSE, "Course", null, ResourcePriority.PRIMARY, null, 1));

        assertThatThrownBy(() -> jdbc.update(
                "update learning_resources set " + column + " = null where topic_id = ?", basics))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("null value in column \"" + column + "\"");
    }

    @Test
    void topicDetailsAreNotScopedByUser() {
        assertThat(jdbc.queryForList("""
                select table_name from information_schema.columns
                where table_schema = 'public' and column_name = 'user_id'
                  and table_name in ('topic_prerequisites', 'learning_objectives', 'learning_resources')
                """, String.class)).isEmpty();
    }
}
