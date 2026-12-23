package com.axiom.curriculum;

import org.springframework.data.relational.core.mapping.Table;

/** Declares that {@code prerequisiteTopicId} should be satisfied before {@code topicId}. The pair is the key. */
@Table("topic_prerequisites")
record TopicPrerequisite(long topicId, long prerequisiteTopicId) {
}
