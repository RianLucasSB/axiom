package com.axiom.curriculum;

import java.util.List;

/** The curriculum cannot be imported. The message lists every problem found, one per line. */
class InvalidCurriculumException extends RuntimeException {

    private final List<String> problems;

    InvalidCurriculumException(List<String> problems) {
        super("Curriculum not imported, nothing was changed. Problems found: " + problems.size()
                + "\n  - " + String.join("\n  - ", problems));
        this.problems = List.copyOf(problems);
    }

    List<String> problems() {
        return problems;
    }
}
