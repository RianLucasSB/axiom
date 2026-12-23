package com.axiom.curriculum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.axiom.TestcontainersConfiguration;

/** Importing into a real Postgres. Each test rolls back. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class CurriculumImportIntegrationTest {

    static final Path REAL_CURRICULUM = Path.of("../curriculum");

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    CurriculumImporter importer;

    @TempDir
    Path root;

    CurriculumFixture files;

    @BeforeEach
    void writeSmallCurriculum() throws IOException {
        files = new CurriculumFixture(root);
    }

    @Test
    void realCurriculumIsImportedCompletelyAndOnlyOnce() throws IOException {
        importer.importAll(CurriculumFiles.read(REAL_CURRICULUM));
        List<String> firstImport = snapshot();

        assertThat(count("topics")).isEqualTo(linesMatching("(?m)^- id:"));
        assertThat(count("learning_resources")).isEqualTo(linesMatching("(?m)^    - type:"));
        assertThat(jdbc.queryForList("select slug from learning_tracks where kind = 'ENGLISH'", String.class))
                .containsExactly("english");

        ImportReport second = importer.importAll(CurriculumFiles.read(REAL_CURRICULUM));

        assertThat(snapshot()).isEqualTo(firstImport);
        assertThat(second.lines()).allSatisfy(line -> {
            assertThat(line.created()).isZero();
            assertThat(line.updated()).isZero();
            assertThat(line.missing()).isEmpty();
            assertThat(line.inDatabase()).isEqualTo(line.inYaml());
        });
    }

    @Test
    void prerequisiteOfAnotherTrackIsResolved() {
        importSmallCurriculum();

        assertThat(jdbc.queryForList("""
                select t.slug || ' -> ' || p.slug from topic_prerequisites
                join topics t on t.id = topic_id join topics p on p.id = prerequisite_topic_id""", String.class))
                .containsExactly("second-topic -> first-topic");
    }

    @Test
    void changesAreUpdatedInTheSameRows() throws IOException {
        importSmallCurriculum();
        Map<String, Object> idsBefore = ids();

        files.replace("01-first/topics.yaml", "title: First topic", "title: Renamed topic");
        files.replace("01-first/topics.yaml", "Explain it", "Explain it well");
        files.replace("01-first/topics.yaml", "title: \"Course\"", "title: \"Same link, new title\"");
        files.replace("01-first/topics.yaml", "title: \"Exercise\"", "title: \"Exercise\"\n      notes: \"New\"");
        ImportReport report = importSmallCurriculum();

        assertThat(ids()).isEqualTo(idsBefore);
        assertThat(jdbc.queryForObject("select title from topics where slug = 'first-topic'", String.class))
                .isEqualTo("Renamed topic");
        assertThat(jdbc.queryForList("select description from learning_objectives order by sort_order", String.class))
                .containsExactly("Explain it well", "Apply it");
        assertThat(jdbc.queryForList("select title from learning_resources order by sort_order", String.class))
                .containsExactly("Same link, new title", "Exercise");
        assertThat(report.line("topics").updated()).isEqualTo(1);
        assertThat(report.line("learning_objectives").updated()).isEqualTo(1);
        assertThat(report.line("learning_resources").updated()).isEqualTo(2);
    }

    @Test
    void whatLeftTheYamlIsKeptAndReported() throws IOException {
        importSmallCurriculum();

        files.replace("02-second/topics.yaml", "[first-topic]", "[]");
        files.replace("01-first/topics.yaml", "    - Apply it\n", "");
        // Replaced by an unrelated resource, which must not inherit the row that users may point to.
        files.replace("01-first/topics.yaml", "title: \"Exercise\"", "title: \"Another exercise\"");
        files.replace("01-first/topics.yaml", "id: first-topic", "id: new-topic");
        files.replace("01-first/track.yaml", "[first-topic]", "[new-topic]");
        ImportReport report = importSmallCurriculum();

        assertThat(report.line("topics").missing()).containsExactly("first-topic");
        assertThat(report.line("topic_prerequisites").missing()).containsExactly("second-topic -> first-topic");
        assertThat(report.line("learning_objectives").missing())
                .containsExactly("first-topic: Apply it", "first-topic: Explain it");
        assertThat(report.line("learning_resources").missing())
                .containsExactly("first-topic: Course", "first-topic: Exercise");
        assertThat(report.format()).contains("- topics: first-topic");
        assertThat(count("topics")).isEqualTo(3);
    }

    @Test
    void replacedResourceGetsItsOwnRow() throws IOException {
        importSmallCurriculum();
        Long exercise = jdbc.queryForObject("select id from learning_resources where title = 'Exercise'", Long.class);

        files.replace("01-first/topics.yaml", "title: \"Exercise\"", "title: \"Another exercise\"");
        ImportReport report = importSmallCurriculum();

        assertThat(jdbc.queryForObject("select title from learning_resources where id = ?", String.class, exercise))
                .isEqualTo("Exercise");
        assertThat(report.line("learning_resources").created()).isEqualTo(1);
        assertThat(report.line("learning_resources").missing()).containsExactly("first-topic: Exercise");
    }

    @Test
    void cycleWithAPrerequisiteKeptInTheDatabaseIsRejected() throws IOException {
        importSmallCurriculum();

        files.replace("02-second/topics.yaml", "[first-topic]", "[]");
        files.replace("01-first/topics.yaml", "prerequisites: []", "prerequisites: [second-topic]");

        assertThatThrownBy(this::importSmallCurriculum)
                .isInstanceOf(InvalidCurriculumException.class)
                .hasMessageContaining("Only in the database: second-topic -> first-topic");
    }

    private ImportReport importSmallCurriculum() {
        return importer.importAll(CurriculumFiles.read(root));
    }

    private long count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Long.class);
    }

    /** Every row of every curriculum table, ids included. */
    private List<String> snapshot() {
        return Stream.of("learning_tracks", "skills", "modules", "topics", "topic_prerequisites",
                        "learning_objectives", "learning_resources")
                .flatMap(table -> jdbc.queryForList(
                        "select '" + table + " ' || t::text from " + table + " t order by 1", String.class).stream())
                .toList();
    }

    private Map<String, Object> ids() {
        return jdbc.queryForMap("""
                select (select array_agg(id order by id)::text from topics) as topics,
                       (select array_agg(id order by id)::text from learning_objectives) as objectives,
                       (select array_agg(id order by id)::text from learning_resources) as resources""");
    }

    /** Counts in the text of the topics.yaml files, without the code under test. */
    private static long linesMatching(String regex) throws IOException {
        try (Stream<Path> files = Files.walk(REAL_CURRICULUM)) {
            return files.filter(file -> file.endsWith("topics.yaml"))
                    .mapToLong(file -> {
                        try {
                            return Pattern.compile(regex).matcher(Files.readString(file)).results().count();
                        } catch (IOException e) {
                            throw new java.io.UncheckedIOException(e);
                        }
                    })
                    .sum();
        }
    }
}
