package com.axiom.knowledge;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.axiom.userdata.UserScopedJdbc;

/** Writes only {@code study_notes}: a note is not Evidence and never changes a Mastery State (ADR-0003). */
@Repository
class StudyNoteRepository {

    private static final String COLUMNS = """
            id, type, content, (select slug from topics where topics.id = topic_id) as topic_slug,
            study_session_id, created_at""";

    private final UserScopedJdbc jdbc;

    StudyNoteRepository(UserScopedJdbc jdbc) {
        this.jdbc = jdbc;
    }

    /** Newest first. A null filter does not filter. */
    List<StudyNote> findAll(String topicSlug, UUID studySessionId) {
        return jdbc.sql("select " + COLUMNS + """
                         from study_notes
                        where user_id = :currentUserId
                            and (cast(:topicSlug as text) is null
                                or topic_id = (select t.id from topics t where t.slug = :topicSlug))
                            and (cast(:studySessionId as uuid) is null or study_session_id = :studySessionId)
                        order by created_at desc, id""")
                .param("topicSlug", topicSlug).param("studySessionId", studySessionId)
                .query(StudyNoteRepository::map).list();
    }

    Optional<StudyNote> findById(UUID id) {
        return jdbc.sql("select " + COLUMNS + " from study_notes where id = :id and user_id = :currentUserId")
                .param("id", id).query(StudyNoteRepository::map).optional();
    }

    StudyNote create(long topicId, UUID studySessionId, StudyNoteType type, String content) {
        return jdbc.sql("""
                        insert into study_notes (user_id, topic_id, study_session_id, type, content)
                        values (:currentUserId, :topicId, :studySessionId, :type, :content)
                        returning\s""" + COLUMNS)
                .param("topicId", topicId).param("studySessionId", studySessionId)
                .param("type", type.name()).param("content", content)
                .query(StudyNoteRepository::map).single();
    }

    /** Empty when the note does not exist or belongs to someone else. */
    Optional<StudyNote> update(UUID id, StudyNoteType type, String content) {
        return jdbc.sql("""
                        update study_notes set type = :type, content = :content
                        where id = :id and user_id = :currentUserId
                        returning\s""" + COLUMNS)
                .param("id", id).param("type", type.name()).param("content", content)
                .query(StudyNoteRepository::map).optional();
    }

    boolean delete(UUID id) {
        return jdbc.sql("delete from study_notes where id = :id and user_id = :currentUserId")
                .param("id", id).update() == 1;
    }

    /**
     * The Topic of a session of the current user; empty when it does not exist or belongs to someone else. Sessions
     * belong to the execution module: own SQL, no import (ADR-0001).
     */
    Optional<Long> findTopicIdBySession(UUID studySessionId) {
        return jdbc.sql("select topic_id from study_sessions where id = :id and user_id = :currentUserId")
                .param("id", studySessionId).query(Long.class).optional();
    }

    private static StudyNote map(ResultSet rs, int row) throws SQLException {
        return new StudyNote(rs.getObject("id", UUID.class), StudyNoteType.valueOf(rs.getString("type")),
                rs.getString("content"), rs.getString("topic_slug"), rs.getObject("study_session_id", UUID.class),
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}
