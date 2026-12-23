package com.axiom;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.tngtech.archunit.base.DescribedPredicate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** ADR-0003: a Mastery State only changes by recording Evidence, in {@code MasteryProjection}. */
class MasteryWriteArchitectureTest {

    /** Evidence is included because writing it elsewhere would skip the recomputation. */
    static final Pattern WRITE = Pattern.compile("""
            \\b(insert\\s+into|update|delete\\s+from|merge\\s+into|truncate(\\s+table)?|copy)\\s+(only\\s+)?\
            ("?public"?\\.)?"?(user_skill_mastery|evidence)\\b""", Pattern.CASE_INSENSITIVE);

    /** The SQL is in strings, which ArchUnit does not see, so this reads the sources. */
    @Test
    void onlyTheProjectionWritesMasteryAndEvidence() throws IOException {
        List<String> writers;
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            writers = files.filter(file -> file.toString().endsWith(".java")).filter(MasteryWriteArchitectureTest::writes)
                    .map(file -> file.getFileName().toString()).toList();
        }
        assertThat(writers).containsExactly("MasteryProjection.java");
    }

    /** So that no controller or service can hand a state to the projection. Private methods stay inside one class. */
    @Test
    void noMethodAcceptsAMasteryState() {
        noMethods().that().areDeclaredInClassesThat().resideInAPackage("com.axiom..").and().areNotPrivate()
                .should().haveRawParameterTypes(DescribedPredicate.describe("including a MasteryState",
                        types -> types.stream().anyMatch(type -> type.getSimpleName().equals("MasteryState"))))
                .check(ModuleBoundariesTest.CLASSES);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "update user_skill_mastery set state = 'MASTERED'",
            "INSERT INTO\n    user_skill_mastery (user_id) values (1)",
            "delete from public.user_skill_mastery",
            "insert into evidence (user_id) values (1)"})
    void patternCatchesAWrite(String sql) {
        assertThat(WRITE.matcher(sql).find()).isTrue();
    }

    @Test
    void patternAcceptsARead() {
        assertThat(WRITE.matcher("select state from user_skill_mastery m join evidence e on true").find()).isFalse();
    }

    private static boolean writes(Path file) {
        try {
            return WRITE.matcher(Files.readString(file)).find();
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
