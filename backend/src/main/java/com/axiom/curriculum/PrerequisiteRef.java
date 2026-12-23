package com.axiom.curriculum;

/** A direct prerequisite of a Topic. {@code status} is the content progress of the current user on it, never Mastery. */
record PrerequisiteRef(long id, String slug, String title, ProgressStatus status) {
}
