package com.axiom.curriculum;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/** The smallest unit of curriculum that is actually studied. */
@Table("topics")
record Topic(
        @Id Long id,
        long moduleId,
        String slug,
        String title,
        Difficulty difficulty,
        int estimatedHours,
        int sortOrder) {
}
