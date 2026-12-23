package com.axiom.curriculum;

import java.util.List;

/** What one import did, level by level. */
record ImportReport(List<Line> lines) {

    /** {@code missing} describes the rows that are in the database but no longer in the YAMLs. */
    record Line(String level, int inYaml, int created, int updated, int unchanged, List<String> missing,
            long inDatabase) {
    }

    Line line(String level) {
        return lines.stream().filter(line -> line.level().equals(level)).findFirst().orElseThrow();
    }

    String format() {
        StringBuilder text = new StringBuilder();
        text.append("%-20s %6s %8s %8s %10s %9s %12s%n".formatted(
                "", "yaml", "created", "updated", "unchanged", "missing", "in database"));
        for (Line line : lines) {
            text.append("%-20s %6d %8d %8d %10d %9d %12d%n".formatted(line.level(), line.inYaml(), line.created(),
                    line.updated(), line.unchanged(), line.missing().size(), line.inDatabase()));
        }
        text.append("Invalid references: 0%n".formatted()); // Any invalid reference stops the import before this.
        if (lines.stream().allMatch(line -> line.missing().isEmpty())) {
            text.append("Missing from the YAMLs: none");
        } else {
            text.append("Missing from the YAMLs (kept in the database, never deleted automatically):");
            lines.forEach(line -> line.missing().forEach(row ->
                    text.append("%n  - %s: %s".formatted(line.level(), row))));
        }
        return text.toString();
    }
}
