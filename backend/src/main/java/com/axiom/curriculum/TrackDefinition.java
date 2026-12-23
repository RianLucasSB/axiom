package com.axiom.curriculum;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * One track directory of {@code curriculum/}: {@code file} is its {@code track.yaml}, {@code topics} its
 * {@code topics.yaml}. Only {@link CurriculumFiles} builds it, already validated.
 */
record TrackDefinition(String directory, TrackFile file, List<TopicEntry> topics) {

    record TrackFile(String slug, String title, TrackKind kind, List<SkillEntry> skills) {
        TrackFile {
            title = strip(title);
            skills = orEmpty(skills);
        }
    }

    record SkillEntry(String slug, String title, String description, List<ModuleEntry> modules) {
        SkillEntry {
            title = strip(title);
            description = strip(description);
            modules = orEmpty(modules);
        }
    }

    /** {@code topics} are ids of the {@code topics.yaml} in the same directory, in study order. */
    record ModuleEntry(String slug, String title, List<String> topics) {
        ModuleEntry {
            title = strip(title);
            topics = orEmpty(topics);
        }
    }

    record TopicEntry(
            String id,
            String title,
            List<String> prerequisites,
            Difficulty difficulty,
            Integer estimatedHours,
            List<String> learningObjectives,
            List<ResourceEntry> resources) {
        TopicEntry {
            title = strip(title);
            prerequisites = orEmpty(prerequisites);
            learningObjectives = orEmpty(learningObjectives).stream().map(TrackDefinition::strip).toList();
            resources = orEmpty(resources);
        }
    }

    /** The YAML {@code status} is the state of one user, not curriculum, so it is skipped on purpose. */
    @JsonIgnoreProperties("status")
    record ResourceEntry(ResourceType type, String title, String url, ResourcePriority priority, String notes) {
        ResourceEntry {
            title = strip(title);
            url = strip(url);
            notes = strip(notes);
        }
    }

    /** Blank and absent are the same thing. */
    private static String strip(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private static <T> List<T> orEmpty(List<T> items) {
        return items == null ? List.of() : items;
    }
}
