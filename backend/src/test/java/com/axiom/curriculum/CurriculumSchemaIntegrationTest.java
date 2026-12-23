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
 * Curriculum tables and entities against a real Postgres. Constraints are exercised with plain SQL, so it is the
 * database that rejects the data. Each test starts from one row per level and rolls back.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class CurriculumSchemaIntegrationTest {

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

    LearningTrack track;
    Skill skill;
    Module module;
    Topic topic;

    @BeforeEach
    void saveOneRowPerLevel() {
        track = learningTracks.save(new LearningTrack(null, "test-track", "Track", TrackKind.TECHNICAL, 1));
        skill = skills.save(new Skill(null, track.id(), "test-skill", "Skill", "Description", 2));
        module = modules.save(new Module(null, skill.id(), "test-module", "Module", 3));
        topic = topics.save(new Topic(null, module.id(), "test-topic", "Topic", Difficulty.INTERMEDIATE, 6, 4));
    }

    @Test
    void entitiesRoundTrip() {
        assertThat(learningTracks.findById(track.id())).contains(track);
        assertThat(skills.findById(skill.id())).contains(skill);
        assertThat(modules.findById(module.id())).contains(module);
        assertThat(topics.findById(topic.id())).contains(topic);
    }

    @ParameterizedTest
    @CsvSource({
            "learning_tracks, 'slug, title, kind, sort_order'",
            "skills, 'learning_track_id, slug, title, sort_order'",
            "modules, 'skill_id, slug, title, sort_order'",
            "topics, 'module_id, slug, title, difficulty, estimated_hours, sort_order'"
    })
    void duplicateSlugIsRejected(String table, String columns) {
        assertThatThrownBy(() -> jdbc.update(
                "insert into " + table + " (" + columns + ") select " + columns + " from " + table
                        + " where slug like 'test-%'"))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining(table + "_slug_key");
    }

    @ParameterizedTest
    @CsvSource({
            "skills, learning_track_id",
            "modules, skill_id",
            "topics, module_id"
    })
    void missingParentIsRejected(String table, String parentColumn) {
        assertThatThrownBy(() -> jdbc.update(
                "update " + table + " set " + parentColumn + " = -1 where slug like 'test-%'"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(table + "_" + parentColumn + "_fkey");
    }

    @ParameterizedTest
    @CsvSource({
            "learning_tracks, skills_learning_track_id_fkey",
            "skills, modules_skill_id_fkey",
            "modules, topics_module_id_fkey"
    })
    void deletingAParentWithChildrenIsRejected(String table, String foreignKey) {
        assertThatThrownBy(() -> jdbc.update("delete from " + table + " where slug like 'test-%'"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(foreignKey);
    }

    @ParameterizedTest
    @ValueSource(strings = {"learning_tracks", "skills", "modules", "topics"})
    void slugMustBeKebabCase(String table) {
        assertThatThrownBy(() -> jdbc.update("update " + table + " set slug = 'Not A Slug' where slug like 'test-%'"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(table + "_slug_format");
    }

    @Test
    void unknownDifficultyIsRejected() {
        assertThatThrownBy(() -> jdbc.update("update topics set difficulty = 'EASY' where id = ?", topic.id()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("topics_difficulty_check");
    }

    @ParameterizedTest
    @EnumSource
    void everyTrackKindIsAcceptedByTheDatabase(TrackKind kind) {
        LearningTrack saved = learningTracks.save(new LearningTrack(null, "test-kind", "Track", kind, 1));

        assertThat(learningTracks.findById(saved.id())).contains(saved);
    }

    @Test
    void unknownTrackKindIsRejected() {
        assertThatThrownBy(() -> jdbc.update("update learning_tracks set kind = 'OTHER' where id = ?", track.id()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("learning_tracks_kind_check");
    }

    @Test
    void nonPositiveEstimatedHoursIsRejected() {
        assertThatThrownBy(() -> jdbc.update("update topics set estimated_hours = 0 where id = ?", topic.id()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("topics_estimated_hours_check");
    }

    @Test
    void curriculumIsNotScopedByUser() {
        assertThat(jdbc.queryForList("""
                select table_name from information_schema.columns
                where table_schema = 'public' and column_name = 'user_id'
                  and table_name in ('learning_tracks', 'skills', 'modules', 'topics')
                """, String.class)).isEmpty();
    }
}
