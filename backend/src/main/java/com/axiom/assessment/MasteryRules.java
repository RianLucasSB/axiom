package com.axiom.assessment;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Derives the Mastery State of a Skill from its Evidence. Pure: it also serves previews that store nothing. */
final class MasteryRules {

    private MasteryRules() {
    }

    /**
     * The latest Diagnostic decides. The other types have no rule until V2 and are skipped, instead of guessing what
     * they would mean.
     *
     * @param newestFirst every Evidence of one user on one Skill
     * @return empty when no Evidence decides the state, i.e. the Skill is still not started
     */
    static Optional<Derived> derive(List<Evidence> newestFirst) {
        return newestFirst.stream()
                .filter(evidence -> evidence.type() == EvidenceType.DIAGNOSTIC)
                .findFirst()
                .map(evidence -> new Derived(fromDiagnostic(evidence.diagnosticAnswer()), evidence.id()));
    }

    /** Self-assessment never results in MASTERED, which requires an Assessment or practical application (V2). */
    static MasteryState fromDiagnostic(DiagnosticAnswer answer) {
        return switch (answer) {
            case NEVER_SEEN -> MasteryState.NOT_STARTED;
            case SEEN_NOT_MASTERED, WELL_MASTERED -> MasteryState.LEARNING;
            case PARTIALLY_MASTERED -> MasteryState.NEEDS_REINFORCEMENT;
        };
    }

    /** A state and the Evidence it came from. */
    record Derived(MasteryState state, UUID evidenceId) {
    }
}
