package com.axiom.assessment;

import java.time.Instant;
import java.util.UUID;

/**
 * Mastery State of the current user on a Skill, identified by its slug. Without any Evidence the state is not started
 * and the other fields are null.
 */
record Mastery(String skill, MasteryState state, UUID lastEvidenceId, Instant updatedAt) {
}
