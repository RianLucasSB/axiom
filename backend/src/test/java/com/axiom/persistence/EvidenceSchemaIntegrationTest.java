package com.axiom.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.axiom.TestcontainersConfiguration;

/**
 * Immutability of Evidence and its link to the Mastery projection (ADR-0003), against a real Postgres. Each test starts
 * from one Evidence of Ana and rolls back.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class EvidenceSchemaIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    UUID ana;
    UUID bia;
    long skill;
    long otherSkill;
    UUID anasEvidence;

    @BeforeEach
    void recordOneEvidence() {
        ana = createUser();
        bia = createUser();
        long track = jdbc.queryForObject("""
                insert into learning_tracks (slug, title, kind, sort_order)
                values ('test-track', 'Track', 'TECHNICAL', 1)
                returning id""", Long.class);
        skill = createSkill(track, "test-skill");
        otherSkill = createSkill(track, "test-other-skill");
        anasEvidence = recordEvidence(ana, skill);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "user_id = gen_random_uuid()", "skill_id = skill_id + 1", "type = 'SELF_EXPLANATION'",
            "source_table = 'x', source_id = '1'", "summary = 'Rewritten'", "diagnostic_answer = 'WELL_MASTERED'", "recorded_at = now()", "summary = summary"
    })
    void updateIsRejected(String change) {
        assertThatThrownBy(() -> jdbc.update("update evidence set " + change + " where id = ?", anasEvidence))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("evidence is immutable: UPDATE is not allowed");
    }

    @Test
    void upsertIsRejected() {
        assertThatThrownBy(() -> jdbc.update("""
                insert into evidence (id, user_id, skill_id, type, diagnostic_answer, summary)
                values (?, ?, ?, 'DIAGNOSTIC', 'NEVER_SEEN', 'New')
                on conflict (id) do update set summary = excluded.summary""", anasEvidence, ana, skill))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("evidence is immutable: UPDATE is not allowed");
    }

    @Test
    void deleteIsRejected() {
        assertThatThrownBy(() -> jdbc.update("delete from evidence where id = ?", anasEvidence))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("evidence is immutable: DELETE is not allowed");
    }

    @ParameterizedTest
    @ValueSource(strings = {"truncate evidence cascade", "truncate users cascade"})
    void truncateIsRejected(String sql) {
        assertThatThrownBy(() -> jdbc.update(sql))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("evidence is immutable: TRUNCATE is not allowed");
    }

    @Test
    void deletingAUserRemovesOnlyTheirEvidenceAndMastery() {
        UUID biasEvidence = recordEvidence(bia, skill);
        saveMastery(ana, skill, anasEvidence);
        saveMastery(bia, skill, biasEvidence);

        assertThat(jdbc.update("delete from users where id = ?", ana)).isEqualTo(1);

        assertThat(jdbc.queryForList("select id from evidence where user_id in (?, ?)", UUID.class, ana, bia))
                .containsExactly(biasEvidence);
        assertThat(jdbc.queryForList(
                "select last_evidence_id from user_skill_mastery where user_id in (?, ?)", UUID.class, ana, bia))
                .containsExactly(biasEvidence);
    }

    @Test
    void deletingASkillWithEvidenceIsRejected() {
        assertThatThrownBy(() -> jdbc.update("delete from skills where id = ?", skill))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("evidence_skill_id_fkey");
    }

    @Test
    void masteryCanMoveToANewerEvidence() {
        saveMastery(ana, skill, anasEvidence);
        UUID newer = recordEvidence(ana, skill);

        assertThat(jdbc.update("""
                update user_skill_mastery set state = 'NEEDS_REINFORCEMENT', last_evidence_id = ?
                where user_id = ? and skill_id = ?""", newer, ana, skill)).isEqualTo(1);
    }

    @Test
    void masteryRequiresAnExistingEvidence() {
        assertMasteryRejected(ana, skill, UUID.randomUUID(), "user_skill_mastery_last_evidence_id_fkey");
    }

    @Test
    void masteryRequiresSomeEvidence() {
        assertMasteryRejected(ana, skill, null, "null value in column \"last_evidence_id\"");
    }

    @Test
    void masteryRejectsAnotherUsersEvidence() {
        assertMasteryRejected(bia, skill, anasEvidence, "user_skill_mastery_last_evidence_id_fkey");
    }

    @Test
    void masteryRejectsEvidenceOfAnotherSkill() {
        assertMasteryRejected(ana, otherSkill, anasEvidence, "user_skill_mastery_last_evidence_id_fkey");
    }

    @ParameterizedTest
    @ValueSource(strings = {"NOT_STARTED", "LEARNING", "NEEDS_REINFORCEMENT", "MASTERED"})
    void everyMasteryStateIsAccepted(String state) {
        saveMastery(ana, skill, anasEvidence);

        assertThat(jdbc.update("update user_skill_mastery set state = ? where user_id = ?", state, ana)).isEqualTo(1);
    }

    @Test
    void unknownMasteryStateIsRejected() {
        saveMastery(ana, skill, anasEvidence);

        assertThatThrownBy(() -> jdbc.update("update user_skill_mastery set state = 'DONE' where user_id = ?", ana))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("user_skill_mastery_state_check");
    }

    @ParameterizedTest
    @ValueSource(strings = {"DIAGNOSTIC", "ASSESSMENT_RESULT", "SELF_EXPLANATION", "PRACTICAL_APPLICATION"})
    void everyEvidenceTypeIsAccepted(String type) {
        assertThat(insertEvidence(type, "topics", "1", "Summary")).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({
            "ACTIVITY_DONE, topics, 1, Summary, evidence_type_check",
            "DIAGNOSTIC, topics, , Summary, evidence_source_ref_check",
            "DIAGNOSTIC, , 1, Summary, evidence_source_ref_check",
            "DIAGNOSTIC, , , '', evidence_summary_not_empty_check"
    })
    void invalidEvidenceIsRejected(String type, String table, String id, String summary, String constraint) {
        assertThatThrownBy(() -> insertEvidence(type, table, id, summary))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(constraint);
    }

    @ParameterizedTest
    @CsvSource({
            "DIAGNOSTIC, , evidence_diagnostic_answer_type_check",
            "SELF_EXPLANATION, NEVER_SEEN, evidence_diagnostic_answer_type_check",
            "DIAGNOSTIC, MASTERED, evidence_diagnostic_answer_check"
    })
    void answerIsRequiredForDiagnosticAndOnlyForIt(String type, String answer, String constraint) {
        assertThatThrownBy(() -> jdbc.update("""
                insert into evidence (user_id, skill_id, type, diagnostic_answer, summary)
                values (?, ?, ?, ?, 'Summary')""", ana, skill, type, answer))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(constraint);
    }

    private int insertEvidence(String type, String sourceTable, String sourceId, String summary) {
        return jdbc.update("""
                insert into evidence (user_id, skill_id, type, diagnostic_answer, source_table, source_id, summary)
                values (?, ?, ?, ?, ?, ?, ?)""", ana, skill, type, "DIAGNOSTIC".equals(type) ? "NEVER_SEEN" : null,
                sourceTable, sourceId, summary);
    }

    private void assertMasteryRejected(UUID user, long skillId, UUID evidence, String message) {
        assertThatThrownBy(() -> saveMastery(user, skillId, evidence))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining(message);
    }

    private void saveMastery(UUID user, long skillId, UUID evidence) {
        jdbc.update("""
                insert into user_skill_mastery (user_id, skill_id, state, last_evidence_id)
                values (?, ?, 'LEARNING', ?)""", user, skillId, evidence);
    }

    private UUID recordEvidence(UUID user, long skillId) {
        return jdbc.queryForObject("""
                insert into evidence (user_id, skill_id, type, diagnostic_answer, summary)
                values (?, ?, 'DIAGNOSTIC', 'NEVER_SEEN', 'Summary')
                returning id""", UUID.class, user, skillId);
    }

    private UUID createUser() {
        return jdbc.queryForObject("insert into users (email, name, timezone) values (?, 'Test', 'UTC') returning id",
                UUID.class, "user-" + UUID.randomUUID() + "@example.com");
    }

    private long createSkill(long track, String slug) {
        return jdbc.queryForObject("""
                insert into skills (learning_track_id, slug, title, sort_order) values (?, ?, 'Skill', 1)
                returning id""", Long.class, track, slug);
    }
}
