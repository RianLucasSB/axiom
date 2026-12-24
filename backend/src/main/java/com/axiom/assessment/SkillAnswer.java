package com.axiom.assessment;

/** An answer of the Diagnostic to a Skill that exists. */
record SkillAnswer(long skillId, String skill, DiagnosticAnswer answer) {
}
