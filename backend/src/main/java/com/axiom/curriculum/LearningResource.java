package com.axiom.curriculum;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/**
 * External reference of a Topic. {@code url} and {@code notes} are optional. The consumption status belongs to each
 * user and is not stored here.
 */
@Table("learning_resources")
record LearningResource(
        @Id Long id,
        long topicId,
        ResourceType type,
        String title,
        String url,
        ResourcePriority priority,
        String notes,
        int sortOrder) {
}
