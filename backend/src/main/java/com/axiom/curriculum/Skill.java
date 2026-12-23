package com.axiom.curriculum;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

/** A measurable capability inside a Learning Track. Mastery is never stored here (ADR-0003). */
@Table("skills")
record Skill(@Id Long id, long learningTrackId, String slug, String title, String description, int sortOrder) {
}
