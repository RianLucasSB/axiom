package com.axiom.curriculum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Reading and validating the YAMLs, without a database. */
class CurriculumFilesTest {

    @TempDir
    Path root;

    CurriculumFixture files;

    @BeforeEach
    void writeValidCurriculum() throws IOException {
        files = new CurriculumFixture(root);
    }

    @Test
    void readsTracksInDirectoryOrder() {
        List<TrackDefinition> tracks = CurriculumFiles.read(root);

        assertThat(tracks).extracting(track -> track.file().slug()).containsExactly("first-track", "second-track");
        assertThat(tracks).extracting(track -> track.file().kind())
                .containsExactly(TrackKind.TECHNICAL, TrackKind.ENGLISH);
        assertThat(tracks.getFirst().topics().getFirst().resources().getLast().url()).isNull();
    }

    @Test
    void unknownPrerequisiteIsReportedWithFileAndTopic() throws IOException {
        files.replace("02-second/topics.yaml", "[first-topic]", "[first-topic, no-such-topic]");

        assertThat(problems()).containsExactly(
                "02-second/topics.yaml, topic 'second-topic': prerequisite 'no-such-topic' does not exist in any track");
    }

    @Test
    void everyProblemIsReportedAtOnce() throws IOException {
        files.replace("01-first/topics.yaml", "estimated_hours: 4", "estimated_hours: 0");
        files.replace("02-second/topics.yaml", "title: Second topic", "title: ''");

        assertThat(problems()).hasSize(2);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            01-first/track.yaml  | topics: [first-topic]     | topics: [other]               | 'other' does not exist in 01-first/topics.yaml
            01-first/track.yaml  | topics: [first-topic]     | topics: [other]               | 'first-topic' is in no module
            01-first/track.yaml  | topics: [first-topic]     | topics: [first-topic, first-topic] | listed more than once
            01-first/track.yaml  | topics: [first-topic]     | topics: []                    | 'topics' needs at least one item
            01-first/track.yaml  | kind: technical           | kind:                         | 'kind' is required
            01-first/track.yaml  | kind: technical           | kind: other                   | 01-first/track.yaml:3
            01-first/track.yaml  | slug: first-skill         | slug: First Skill             | must be kebab-case
            02-second/track.yaml | slug: second-skill        | slug: first-skill             | already used in 01-first/track.yaml
            01-first/topics.yaml | prerequisites: []         | prerequisites: [second-topic] | form a cycle: first-topic -> second-topic -> first-topic
            01-first/topics.yaml | prerequisites: []         | prerequisites: [first-topic]  | form a cycle: first-topic -> first-topic
            01-first/topics.yaml | prerequisites: []         | prerequisites: [null]         | 'prerequisites' has an empty item
            01-first/topics.yaml | difficulty: foundational  | difficulty: easy              | 01-first/topics.yaml:4
            01-first/topics.yaml | estimated_hours: 4        | estimated_hours: 4.5          | 01-first/topics.yaml:5
            01-first/topics.yaml | estimated_hours: 4        | estimated_hour: 4             | estimated_hour
            01-first/topics.yaml | Apply it                  | Explain it                    | duplicate learning objective
            01-first/topics.yaml | title: "Exercise"         | title: "Course"               | duplicate resource
            """)
    void invalidContentIsReported(String file, String text, String replacement, String message) throws IOException {
        files.replace(file, text, replacement);

        assertThat(problems()).anySatisfy(problem -> assertThat(problem).contains(message));
    }

    @Test
    void missingFileIsReported() throws IOException {
        Files.delete(root.resolve("01-first/track.yaml"));

        assertThat(problems()).containsExactly("01-first/track.yaml: file not found");
    }

    @Test
    void directoryWithoutTracksIsReported(@TempDir Path empty) {
        InvalidCurriculumException error = catchThrowableOfType(
                InvalidCurriculumException.class, () -> CurriculumFiles.read(empty));

        assertThat(error).hasMessageContaining("No track found in " + empty);
    }

    private List<String> problems() {
        return catchThrowableOfType(InvalidCurriculumException.class, () -> CurriculumFiles.read(root)).problems();
    }
}
