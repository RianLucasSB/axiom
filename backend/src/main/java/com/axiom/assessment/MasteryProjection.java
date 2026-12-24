package com.axiom.assessment;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.axiom.userdata.UserScopedJdbc;

/**
 * The only writer of {@code evidence} and {@code user_skill_mastery} (ADR-0003, checked by
 * {@code MasteryWriteArchitectureTest}). A Mastery State cannot be passed in: callers record Evidence, and the state is
 * recomputed in the same transaction.
 */
@Repository
class MasteryProjection {

    private final UserScopedJdbc jdbc;

    MasteryProjection(UserScopedJdbc jdbc) {
        this.jdbc = jdbc;
    }

    /** Always adds an Evidence. Joins the caller's transaction, if any. */
    @Transactional
    void recordDiagnostic(long skillId, DiagnosticAnswer answer) {
        lockMasteryOfCurrentUser();
        // clock_timestamp, not now(): the order of recording must hold even for transactions that overlap.
        jdbc.sql("""
                        insert into evidence (user_id, skill_id, type, diagnostic_answer, summary, recorded_at)
                        values (:currentUserId, :skillId, :type, :answer, :summary, clock_timestamp())""")
                .param("skillId", skillId).param("type", EvidenceType.DIAGNOSTIC.name())
                .param("answer", answer.name()).param("summary", answer.summary())
                .update();
        recompute(skillId);
    }

    /**
     * All or nothing. An answer equal to the latest Diagnostic of its Skill is skipped, which makes repeating the whole
     * confirmation harmless. The lock comes before the read, so simultaneous confirmations see each other's Evidence.
     */
    @Transactional
    void confirmDiagnostic(List<SkillAnswer> answers) {
        lockMasteryOfCurrentUser();
        Map<Long, DiagnosticAnswer> latest = findLatestDiagnosticAnswers().stream()
                .collect(Collectors.toMap(SkillAnswer::skillId, SkillAnswer::answer));
        for (SkillAnswer answer : answers) {
            if (answer.answer() != latest.get(answer.skillId())) {
                recordDiagnostic(answer.skillId(), answer.answer());
            }
        }
    }

    /** Every Skill of the curriculum, in its order. */
    List<Mastery> findAll() {
        return jdbc.sql("""
                        select s.slug, coalesce(m.state, 'NOT_STARTED') as state, m.last_evidence_id, m.updated_at
                        from skills s
                        join learning_tracks t on t.id = s.learning_track_id
                        left join user_skill_mastery m on m.skill_id = s.id and m.user_id = :currentUserId
                        order by t.sort_order, t.id, s.sort_order, s.id""")
                .query(MasteryProjection::map).list();
    }

    Mastery find(long skillId) {
        return jdbc.sql("""
                        select s.slug, coalesce(m.state, 'NOT_STARTED') as state, m.last_evidence_id, m.updated_at
                        from skills s
                        left join user_skill_mastery m on m.skill_id = s.id and m.user_id = :currentUserId
                        where s.id = :skillId""")
                .param("skillId", skillId).query(MasteryProjection::map).single();
    }

    /**
     * Until the end of the transaction. Without it, two simultaneous recordings would not see each other's Evidence and
     * the last to commit could leave the state of the older one. One lock per user, not per Skill, so that recording
     * several Skills cannot deadlock.
     */
    private void lockMasteryOfCurrentUser() {
        jdbc.sql("""
                        select pg_advisory_xact_lock(hashtextextended('user_skill_mastery:' || me.user_id, 0))
                        from (select cast(:currentUserId as uuid) as user_id) me
                        where me.user_id = :currentUserId""")
                .query((rs, row) -> true).single();
    }

    /** The current user's latest answer to each Skill. A Skill never answered is left out. */
    List<SkillAnswer> findLatestDiagnosticAnswers() {
        return jdbc.sql("""
                        select distinct on (e.skill_id) e.skill_id, s.slug, e.diagnostic_answer
                        from evidence e
                        join skills s on s.id = e.skill_id
                        where e.user_id = :currentUserId and e.type = 'DIAGNOSTIC'
                        order by e.skill_id, e.recorded_at desc, e.id desc""")
                .query((rs, row) -> new SkillAnswer(rs.getLong("skill_id"), rs.getString("slug"),
                        DiagnosticAnswer.valueOf(rs.getString("diagnostic_answer")))).list();
    }

    private void recompute(long skillId) {
        List<Evidence> newestFirst = jdbc.sql("""
                        select id, type, diagnostic_answer from evidence
                        where user_id = :currentUserId and skill_id = :skillId
                        order by recorded_at desc, id desc""")
                .param("skillId", skillId).query(Evidence.class).list();
        MasteryRules.derive(newestFirst).ifPresent(derived -> jdbc.sql("""
                        insert into user_skill_mastery (user_id, skill_id, state, last_evidence_id, updated_at)
                        values (:currentUserId, :skillId, :state, :evidenceId, clock_timestamp())
                        on conflict (user_id, skill_id) do update set
                            state = excluded.state,
                            last_evidence_id = excluded.last_evidence_id,
                            updated_at = excluded.updated_at""")
                .param("skillId", skillId).param("state", derived.state().name())
                .param("evidenceId", derived.evidenceId())
                .update());
    }

    private static Mastery map(ResultSet rs, int row) throws SQLException {
        OffsetDateTime updatedAt = rs.getObject("updated_at", OffsetDateTime.class);
        return new Mastery(rs.getString("slug"), MasteryState.valueOf(rs.getString("state")),
                rs.getObject("last_evidence_id", UUID.class), updatedAt == null ? null : updatedAt.toInstant());
    }
}
