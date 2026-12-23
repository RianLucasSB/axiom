package com.axiom.assessment;

/** A valid answer of the Diagnostic to a Skill that exists. */
record SkillAnswer(long skillId, String skill, DiagnosticAnswer answer) {
}
