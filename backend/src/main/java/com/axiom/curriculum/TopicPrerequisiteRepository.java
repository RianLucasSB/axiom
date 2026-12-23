package com.axiom.curriculum;

import java.util.List;

import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.Repository;

/** Not a CRUD repository: a row is only its key, so it is added or removed, never updated. */
interface TopicPrerequisiteRepository extends Repository<TopicPrerequisite, Long> {

    @Modifying
    @Query("""
            insert into topic_prerequisites (topic_id, prerequisite_topic_id)
            values (:topicId, :prerequisiteTopicId)
            """)
    void add(long topicId, long prerequisiteTopicId);

    @Modifying
    @Query("""
            delete from topic_prerequisites
            where topic_id = :topicId and prerequisite_topic_id = :prerequisiteTopicId
            """)
    void remove(long topicId, long prerequisiteTopicId);

    List<TopicPrerequisite> findByTopicId(long topicId);

    List<TopicPrerequisite> findByPrerequisiteTopicId(long prerequisiteTopicId);
}
