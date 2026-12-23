package com.axiom.curriculum;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/** What the user must be able to do or explain at the end of a Topic. */
@Table("learning_objectives")
record LearningObjective(@Id Long id, long topicId, String description, int sortOrder) {
}
