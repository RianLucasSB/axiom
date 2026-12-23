package com.axiom.curriculum;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/** Groups the Topics of a Skill. */
@Table("modules")
record Module(@Id Long id, long skillId, String slug, String title, int sortOrder) {
}
