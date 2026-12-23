package com.axiom.curriculum;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.dataformat.yaml.YAMLMapper;

import com.axiom.curriculum.TrackDefinition.ModuleEntry;
import com.axiom.curriculum.TrackDefinition.ResourceEntry;
import com.axiom.curriculum.TrackDefinition.SkillEntry;
import com.axiom.curriculum.TrackDefinition.TopicEntry;
import com.axiom.curriculum.TrackDefinition.TrackFile;

/**
 * Reads and validates the track directories of {@code curriculum/} (format in {@code curriculum/README.md}). It
 * collects every problem before failing, so that one run shows all there is to fix.
 */
final class CurriculumFiles {

    static final String TRACK_FILE = "track.yaml";
    static final String TOPICS_FILE = "topics.yaml";

    private static final Pattern SLUG = Pattern.compile("[a-z0-9]+(-[a-z0-9]+)*");

    private static final YAMLMapper YAML = YAMLMapper.builder()
            .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
            .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_ENUMS)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .build();

    private final List<String> problems = new ArrayList<>();
    private final Map<String, String> placeOfSlug = new HashMap<>();

    private CurriculumFiles() {
    }

    /** Tracks in the alphabetical order of their directories, which is the order of the curriculum. */
    static List<TrackDefinition> read(Path root) {
        return new CurriculumFiles().readAll(root);
    }

    private List<TrackDefinition> readAll(Path root) {
        List<TrackDefinition> tracks = new ArrayList<>();
        for (Path directory : trackDirectories(root)) {
            TrackFile file = parse(directory.resolve(TRACK_FILE), new TypeReference<>() { });
            List<TopicEntry> topics = parse(directory.resolve(TOPICS_FILE), new TypeReference<>() { });
            if (file != null && topics != null) {
                tracks.add(new TrackDefinition(directory.getFileName().toString(), file, topics));
            }
        }
        failIfInvalid(); // Checking references while a file is missing would only add false problems.
        if (tracks.isEmpty()) {
            problems.add("No track found in " + root.toAbsolutePath().normalize());
        }
        tracks.forEach(this::checkTrack);
        failIfInvalid();
        checkPrerequisites(tracks);
        failIfInvalid();
        return tracks;
    }

    private void failIfInvalid() {
        if (!problems.isEmpty()) {
            throw new InvalidCurriculumException(problems);
        }
    }

    private static List<Path> trackDirectories(Path root) {
        try (Stream<Path> children = Files.list(root)) {
            return children
                    .filter(child -> Files.exists(child.resolve(TRACK_FILE)) || Files.exists(child.resolve(TOPICS_FILE)))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the curriculum directory " + root.toAbsolutePath().normalize(), e);
        }
    }

    private <T> T parse(Path file, TypeReference<T> type) {
        String place = file.getParent().getFileName() + "/" + file.getFileName();
        if (!Files.exists(file)) {
            problems.add(place + ": file not found");
            return null;
        }
        try {
            T content = YAML.readValue(file.toFile(), type);
            if (content == null) {
                problems.add(place + ": file is empty");
            }
            return content;
        } catch (JacksonException e) {
            String line = e.getLocation() == null ? "" : ":" + e.getLocation().getLineNr();
            problems.add(place + line + ": " + e.getOriginalMessage());
            return null;
        }
    }

    private void checkTrack(TrackDefinition track) {
        String trackPlace = track.directory() + "/" + TRACK_FILE;
        checkSlugAndTitle("track", track.file().slug(), track.file().title(), trackPlace);
        require(track.file().kind(), "kind", trackPlace);
        requireItems(track.file().skills(), "skills", trackPlace);

        Set<String> placed = new HashSet<>();
        for (SkillEntry skill : present(track.file().skills(), "skills", trackPlace)) {
            String skillPlace = trackPlace + ", skill '" + skill.slug() + "'";
            checkSlugAndTitle("skill", skill.slug(), skill.title(), skillPlace);
            requireItems(skill.modules(), "modules", skillPlace);
            for (ModuleEntry module : present(skill.modules(), "modules", skillPlace)) {
                String modulePlace = trackPlace + ", module '" + module.slug() + "'";
                checkSlugAndTitle("module", module.slug(), module.title(), modulePlace);
                requireItems(module.topics(), "topics", modulePlace);
                for (String topic : present(module.topics(), "topics", modulePlace)) {
                    if (!placed.add(topic)) {
                        problems.add(modulePlace + ": topic '" + topic + "' is listed more than once in this file");
                    }
                }
            }
        }

        String topicsPlace = track.directory() + "/" + TOPICS_FILE;
        Set<String> declared = new HashSet<>();
        for (TopicEntry topic : present(track.topics(), "topics", topicsPlace)) {
            declared.add(topic.id());
            checkTopic(topic, topicsPlace + ", topic '" + topic.id() + "'");
            if (!placed.contains(topic.id())) {
                problems.add(topicsPlace + ": topic '" + topic.id() + "' is in no module of " + TRACK_FILE);
            }
        }
        placed.stream().filter(topic -> !declared.contains(topic)).sorted().forEach(topic ->
                problems.add(trackPlace + ": topic '" + topic + "' does not exist in " + topicsPlace));
    }

    private void checkTopic(TopicEntry topic, String place) {
        checkSlugAndTitle("topic", topic.id(), topic.title(), place);
        require(topic.difficulty(), "difficulty", place);
        if (topic.estimatedHours() == null || topic.estimatedHours() <= 0) {
            problems.add(place + ": 'estimated_hours' must be a whole number greater than zero");
        }
        checkUnique(present(topic.prerequisites(), "prerequisites", place), "prerequisite", place);
        checkUnique(present(topic.learningObjectives(), "learning_objectives", place), "learning objective", place);
        List<ResourceEntry> resources = present(topic.resources(), "resources", place);
        for (ResourceEntry resource : resources) {
            String resourcePlace = place + ", resource '" + resource.title() + "'";
            require(resource.title(), "title", resourcePlace);
            require(resource.type(), "type", resourcePlace);
            require(resource.priority(), "priority", resourcePlace);
        }
        // The title identifies a resource when importing again.
        checkUnique(resources.stream().map(ResourceEntry::title).filter(Objects::nonNull).toList(), "resource", place);
    }

    private void checkPrerequisites(List<TrackDefinition> tracks) {
        Map<String, List<String>> prerequisites = new LinkedHashMap<>();
        tracks.forEach(track -> track.topics().forEach(topic -> prerequisites.put(topic.id(), topic.prerequisites())));
        for (TrackDefinition track : tracks) {
            for (TopicEntry topic : track.topics()) {
                for (String prerequisite : topic.prerequisites()) {
                    if (!prerequisites.containsKey(prerequisite)) {
                        problems.add("%s/%s, topic '%s': prerequisite '%s' does not exist in any track"
                                .formatted(track.directory(), TOPICS_FILE, topic.id(), prerequisite));
                    }
                }
            }
        }
        PrerequisiteCycle.find(prerequisites).ifPresent(cycle -> problems.add("Prerequisites form a cycle: " + cycle));
    }

    /** Slugs are unique per level in the whole curriculum, as in the database. */
    private void checkSlugAndTitle(String level, String slug, String title, String place) {
        require(title, "title", place);
        if (slug == null || !SLUG.matcher(slug).matches()) {
            problems.add(place + ": the " + level + " identifier must be kebab-case (a-z, 0-9 and -)");
            return;
        }
        String other = placeOfSlug.putIfAbsent(level + " " + slug, place);
        if (other != null) {
            problems.add(place + ": the " + level + " identifier is already used in " + other);
        }
    }

    private void checkUnique(List<String> values, String what, String place) {
        Set<String> seen = new HashSet<>();
        values.stream().filter(value -> !seen.add(value)).forEach(value ->
                problems.add(place + ": duplicate " + what + " '" + value + "'"));
    }

    private void require(Object value, String field, String place) {
        if (value == null) {
            problems.add(place + ": '" + field + "' is required");
        }
    }

    private void requireItems(List<?> items, String field, String place) {
        if (items.isEmpty()) {
            problems.add(place + ": '" + field + "' needs at least one item");
        }
    }

    private <T> List<T> present(List<T> items, String field, String place) {
        List<T> present = items.stream().filter(Objects::nonNull).toList();
        if (present.size() < items.size()) {
            problems.add(place + ": '" + field + "' has an empty item");
        }
        return present;
    }
}
