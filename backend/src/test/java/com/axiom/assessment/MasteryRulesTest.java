package com.axiom.assessment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.EnumSource.Mode;

/** The decision table of the projection. */
class MasteryRulesTest {

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
            "NEVER_SEEN,         NOT_STARTED",
            "SEEN_NOT_MASTERED,  LEARNING",
            "PARTIALLY_MASTERED, NEEDS_REINFORCEMENT",
            "WELL_MASTERED,      LEARNING"
    })
    void diagnosticAnswerDecidesTheState(DiagnosticAnswer answer, MasteryState state) {
        Evidence evidence = diagnostic(answer);

        assertThat(MasteryRules.derive(List.of(evidence))).contains(new MasteryRules.Derived(state, evidence.id()));
    }

    @Test
    void withoutEvidenceNothingIsDerived() {
        assertThat(MasteryRules.derive(List.of())).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(DiagnosticAnswer.class)
    void diagnosticAloneNeverResultsInMastered(DiagnosticAnswer answer) {
        assertThat(MasteryRules.derive(List.of(diagnostic(answer), diagnostic(DiagnosticAnswer.WELL_MASTERED),
                diagnostic(DiagnosticAnswer.WELL_MASTERED))).orElseThrow().state())
                .isNotEqualTo(MasteryState.MASTERED);
    }

    @Test
    void latestDiagnosticWins() {
        Evidence latest = diagnostic(DiagnosticAnswer.PARTIALLY_MASTERED);

        assertThat(MasteryRules.derive(List.of(latest, diagnostic(DiagnosticAnswer.NEVER_SEEN))))
                .contains(new MasteryRules.Derived(MasteryState.NEEDS_REINFORCEMENT, latest.id()));
    }

    @ParameterizedTest
    @EnumSource(value = EvidenceType.class, names = "DIAGNOSTIC", mode = Mode.EXCLUDE)
    void typesWithoutARuleDoNotChangeTheState(EvidenceType type) {
        Evidence other = new Evidence(UUID.randomUUID(), type, null);
        Evidence diagnostic = diagnostic(DiagnosticAnswer.PARTIALLY_MASTERED);

        assertThat(MasteryRules.derive(List.of(other))).isEmpty();
        assertThat(MasteryRules.derive(List.of(other, diagnostic)))
                .contains(new MasteryRules.Derived(MasteryState.NEEDS_REINFORCEMENT, diagnostic.id()));
    }

    private static Evidence diagnostic(DiagnosticAnswer answer) {
        return new Evidence(UUID.randomUUID(), EvidenceType.DIAGNOSTIC, answer);
    }
}
